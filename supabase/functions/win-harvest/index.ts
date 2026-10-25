// Win harvest — the shared winning brain.
//
// When a lead is driven forward to a site visit / booking, this reads that
// lead's whole journey (call transcripts + summaries, voice notes, the rep's
// notes) and distills "kya kaam aaya" — the concrete moves that worked — into a
// short lesson, then stores it in the COMPANY's knowledge brain
// (knowledge_chunks, source_kind = 'win'). match_knowledge then surfaces it to
// EVERY rep in that company, so one rep's win teaches the whole team. Company
// isolation holds: wins stay inside the company that earned them.
//
// Modes:
//   POST { contact_id }            (rep/admin JWT)  → harvest that one lead.
//   POST { mode:"scan", limit }    (service key)    → batch: newly-won leads
//                                                     that don't have a win yet.
//   POST { mode:"book", limit, company_id? } (service key, nightly)
//        → the buyer book: what buyers keep saying on the company's calls, and
//          what moved them forward (_shared/buyerbook.ts). Rebuilt whole each
//          night from the last 30 days, so it is always about today's buyers.
//
// Linked, not duplicated: it embeds with the SAME gte-small model and writes to
// the SAME knowledge_chunks table that knowledge-ingest / rep-coach / rag-ask
// use — no parallel store. (buyer_book only lets a manager read the book; the
// coach retrieves it from knowledge_chunks like everything else.)
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { loadStages, isWon, labelOf } from "../_shared/stage.ts";
import { askJson } from "../_shared/chat.ts";
import {
  BOOK_DAYS, BOOK_SYSTEM, type BookCall, bookChunk, bookNotes, pickCalls, validateBook,
} from "../_shared/buyerbook.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const GROQ = Deno.env.get("GROQ_API_KEY") ?? "";

// This list used to be called WON and contained site_visit. It was not a list
// of wins: on the day it was fixed, all 28 'win' chunks in the shared brain came
// from leads that had reached a site visit and stopped, and no lead had EVER
// been booked or token-paid. Every rep in every company was being taught the
// tactics of getting a site visit under the heading "what closes deals".
//
// Advancement is still worth learning from — it is most of what a telecaller
// controls. It just has to be LABELLED as advancement. So the harvest now
// stores two kinds of lesson and says which is which:
//
//   source_kind 'win'      — outcome = 'won'. A real booking.
//   source_kind 'progress' — advanced and not lost. What moved it forward.
//
// Both feed the same match_knowledge brain (there is only ever one), but the
// coach can now tell a rep "this closed a deal" apart from "this got a visit".
const LEARNABLE = ["interested", "site_visit", "negotiation", "proposal", "token_paid", "booked"];

// deno-lint-ignore no-explicit-any
const embedModel = new (Supabase as any).ai.Session("gte-small");

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });

async function groqJson(system: string, user: string, temperature = 0.4): Promise<Record<string, unknown> | null> {
  if (!GROQ) return null;
  try {
    const r = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { Authorization: `Bearer ${GROQ}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: (Deno.env.get("GROQ_MODEL") ?? "openai/gpt-oss-120b"), temperature, response_format: { type: "json_object" },
        messages: [{ role: "system", content: system }, { role: "user", content: user }],
      }),
    });
    const raw = (await r.json()).choices?.[0]?.message?.content ?? "";
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

/**
 * The prompt must not overclaim either. Telling the model it is studying "a WON
 * lead" when the lead only reached a site visit invites it to write closing
 * advice it has no evidence for — the model will happily narrate a booking that
 * never happened. It is told exactly how far the lead actually got.
 */
function lessonSystem(won: boolean, stageLabel: string): string {
  return (
    won
      ? "You are a real-estate sales trainer studying a lead that was WON — the customer actually booked. "
      : `You are a real-estate sales trainer studying a lead that was ADVANCED to "${stageLabel}" and has NOT ` +
        "been booked. Do not claim or imply the deal closed. Extract only what moved it to this stage. "
  ) +
  "The material may be in Hindi, English or Hinglish — understand all three. From the calls, voice notes and " +
  "notes, extract the concrete moves that ACTUALLY worked — the lines said, the objection handled, the offer " +
  "used, the timing. " +
  'Reply ONLY as JSON {"lesson": string}. lesson = a short reusable playbook note (max ~80 words) in easy Roman ' +
  "simple Indian English that ANOTHER telecaller could copy on a similar lead. Be specific (quote the actual line " +
  'or offer that worked). If nothing clearly worked, reply {"lesson": ""}. NEVER invent details that are not in ' +
  "the material, and never state an outcome that did not happen.";
}

/** Harvest one contact into a company 'win' knowledge chunk. Idempotent by
 *  source_id. Returns true when a lesson was stored. */
async function harvestOne(admin: SupabaseClient, contactId: string): Promise<boolean> {
  const { data: c } = await admin.from("contacts")
    .select("id, company_id, name, status, budget, territory, site_visit_project, notes")
    .eq("id", contactId).maybeSingle();
  if (!c?.company_id || !LEARNABLE.includes(String(c.status))) return false;

  // What this lead ACTUALLY reached, from the canonical table — never a guess
  // and never a local list.
  const stages = await loadStages(admin);
  const won = isWon(stages, c.status);
  const stageLabel = labelOf(stages, c.status);

  const [{ data: calls }, { data: notes }] = await Promise.all([
    admin.from("call_logs")
      .select("summary, transcript, outcome, duration_seconds, started_at")
      .eq("contact_id", contactId)
      .order("started_at", { ascending: true }).limit(40),
    admin.from("lead_voice_notes")
      .select("summary, transcript, created_at")
      .eq("contact_id", contactId)
      .order("created_at", { ascending: true }).limit(20),
  ]);

  const callBlock = (calls ?? [])
    .map((x) => x.summary || (x.transcript ? String(x.transcript).slice(0, 600) : null))
    .filter(Boolean).slice(0, 16).map((s) => `- ${s}`).join("\n");
  const noteBlock = (notes ?? [])
    .map((x) => x.summary || (x.transcript ? String(x.transcript).slice(0, 400) : null))
    .filter(Boolean).slice(0, 12).map((s) => `- ${s}`).join("\n");

  // Nothing meaningful to learn from → skip (don't pollute the brain).
  if (!callBlock && !noteBlock && !c.notes) return false;

  const ctx =
    `Lead reached stage: ${stageLabel}${won ? " (BOOKED)" : " (not booked)"}.\n` +
    (c.budget ? `Budget: ${c.budget}. ` : "") +
    (c.site_visit_project ? `Project: ${c.site_visit_project}. ` : "") +
    (c.territory ? `Area: ${c.territory}.` : "") + "\n" +
    (c.notes ? `Rep notes: ${String(c.notes).slice(0, 500)}\n` : "") +
    `\nCall summaries:\n${callBlock || "(none)"}\n\nVoice-note summaries:\n${noteBlock || "(none)"}`;

  const out = await groqJson(lessonSystem(won, stageLabel), ctx, 0.4);
  const lesson = typeof out?.lesson === "string" ? out.lesson.trim() : "";
  if (!lesson || lesson.length < 15) return false;

  // The title is what a rep sees quoted back at them, so it says which of the
  // two this is. "Won:" is reserved for an actual booking.
  const title = won
    ? `Won: ${c.name ?? "lead"} → ${stageLabel}`
    : `Progress: ${c.name ?? "lead"} → ${stageLabel}`;
  // source_id keeps its historic `win:` prefix. It is only an idempotency key,
  // and rewriting it would orphan the 28 chunks already harvested under it —
  // every one of them would be re-harvested as a duplicate.
  const sourceId = `win:${contactId}`;
  // Idempotent: replace any earlier harvest for this lead.
  await admin.from("knowledge_chunks").delete()
    .eq("source_id", sourceId).eq("company_id", c.company_id);

  try {
    const embedding = await embedModel.run(lesson.slice(0, 1200), { mean_pool: true, normalize: true });
    const { error } = await admin.from("knowledge_chunks").insert({
      company_id: c.company_id, source_kind: won ? "win" : "progress", source_id: sourceId,
      title, content: lesson, embedding,
    });
    return !error;
  } catch {
    return false;
  }
}

/** Fewer summarised calls than this in the window, and there is no pattern to find. */
const BOOK_MIN_CALLS = 20;

/**
 * One company's buyer book, rebuilt from its last 30 days of calls. The old
 * book is replaced only once the new one is fully embedded: a model that is
 * down tonight leaves yesterday's book standing, never an empty one.
 */
async function buildBook(admin: SupabaseClient, companyId: string): Promise<{ ok: boolean; entries?: number; error?: string }> {
  const since = new Date(Date.now() - BOOK_DAYS * 86400_000).toISOString();
  const { data: rows } = await admin.from("call_logs")
    .select("id, started_at, duration_seconds, summary, suggested_disposition, ai_actions")
    .eq("company_id", companyId).gte("started_at", since).gte("duration_seconds", 45)
    .not("summary", "is", null)
    .order("started_at", { ascending: false }).limit(500);
  const calls = pickCalls((rows ?? []) as BookCall[]);
  if (calls.length < BOOK_MIN_CALLS) return { ok: false, error: `Only ${calls.length} calls to learn from.` };

  const out = await askJson(BOOK_SYSTEM, `CALL NOTES (newest first):\n${bookNotes(calls)}`, 0.2);
  if (!out.data) return { ok: false, error: out.error ?? "no model answered" };
  const book = validateBook(out.data, calls);
  if (!book.length) return { ok: false, error: "No worry came up in 3 or more calls." };

  const chunks: Array<{ slug: string; title: string; content: string; embedding: unknown }> = [];
  for (const e of book) {
    const { title, content } = bookChunk(e);
    const embedding = await embedModel.run(content.slice(0, 1200), { mean_pool: true, normalize: true });
    chunks.push({ slug: e.slug, title, content, embedding });
  }

  await admin.from("knowledge_chunks").delete().eq("company_id", companyId).eq("source_kind", "objection");
  const { data: stored, error } = await admin.from("knowledge_chunks").insert(chunks.map((c) => ({
    company_id: companyId, source_kind: "objection", source_id: `objection:${c.slug}`,
    title: c.title, content: c.content, embedding: c.embedding,
  }))).select("id, source_id");
  if (error) return { ok: false, error: error.message };
  const idOf = new Map(((stored ?? []) as { id: string; source_id: string }[]).map((r) => [r.source_id, r.id]));

  const builtAt = new Date().toISOString();
  await admin.from("buyer_book").delete().eq("company_id", companyId);
  const { error: rowsErr } = await admin.from("buyer_book").insert(book.map((e) => ({
    company_id: companyId, slug: e.slug, buyer_says: e.buyer_says, calls: e.calls,
    reply: e.reply, reply_calls: e.reply_calls, chunk_id: idOf.get(`objection:${e.slug}`) ?? null,
    built_from: calls.length, built_at: builtAt,
  })));
  // The brain has the book either way; this only says the manager's copy failed.
  if (rowsErr) return { ok: false, entries: book.length, error: `stored in the brain, not in buyer_book: ${rowsErr.message}` };
  return { ok: true, entries: book.length };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });

  const auth = req.headers.get("Authorization") ?? "";
  const bearer = auth.replace(/^Bearer\s+/i, "").trim();
  const admin = createClient(SUPABASE_URL, SERVICE);
  const body = await req.json().catch(() => ({} as Record<string, unknown>));

  // ---- Nightly: the buyer book, a company or two a run. ----
  if (bearer === SERVICE && body.mode === "book") {
    if (typeof body.company_id === "string") {
      return json({ ...(await buildBook(admin, body.company_id)), company_id: body.company_id });
    }
    const limit = Math.min(Math.max(Number(body.limit) || 2, 1), 3);
    const since = new Date(Date.now() - BOOK_DAYS * 86400_000).toISOString();
    const { data: recent } = await admin.from("call_logs").select("company_id")
      .gte("started_at", since).gte("duration_seconds", 45).not("summary", "is", null)
      .not("company_id", "is", null).limit(5000);
    const n = new Map<string, number>();
    for (const r of (recent ?? []) as { company_id: string }[]) n.set(r.company_id, (n.get(r.company_id) ?? 0) + 1);
    const ids = [...n.entries()].filter(([, k]) => k >= BOOK_MIN_CALLS).map(([id]) => id);
    if (!ids.length) return json({ ok: true, built: 0 });
    const { data: books } = await admin.from("buyer_book").select("company_id, built_at").in("company_id", ids);
    const last = new Map<string, string>();
    for (const b of (books ?? []) as { company_id: string; built_at: string }[]) {
      if (!last.has(b.company_id) || b.built_at > last.get(b.company_id)!) last.set(b.company_id, b.built_at);
    }
    // Once a night: a book built in the last 20 hours is tonight's.
    const fresh = Date.now() - 20 * 3600_000;
    const due = ids.filter((id) => !last.has(id) || Date.parse(last.get(id)!) < fresh).slice(0, limit);
    const results = [];
    for (const id of due) results.push({ company_id: id, ...(await buildBook(admin, id).catch((e) => ({ ok: false, error: String(e) }))) });
    return json({ ok: true, built: results.filter((r) => r.ok).length, results });
  }

  // ---- Service scan: harvest recently-won leads that have no win yet. ----
  if (bearer === SERVICE) {
    if (body.mode !== "scan") return json({ ok: false, error: "unknown service mode" }, 400);
    const limit = Math.min(Math.max(Number(body.limit) || 20, 1), 60);
    // Leads in a won stage whose win hasn't been harvested (left-join is awkward
    // over a text source_id, so fetch candidates then filter by existing wins).
    const { data: cands } = await admin.from("contacts")
      .select("id")
      .in("status", LEARNABLE)
      .order("last_contacted_at", { ascending: false, nullsFirst: false })
      .limit(limit * 4);
    const ids = (cands ?? []).map((r) => r.id as string);
    if (ids.length === 0) return json({ ok: true, harvested: 0, remaining: 0 });

    const { data: existing } = await admin.from("knowledge_chunks")
      // Both kinds — a lead already harvested as 'progress' must not be
      // harvested again just because it is no longer filed under 'win'.
      .select("source_id").in("source_kind", ["win", "progress"])
      .in("source_id", ids.map((id) => `win:${id}`));
    const have = new Set((existing ?? []).map((r) => String(r.source_id)));
    const todo = ids.filter((id) => !have.has(`win:${id}`)).slice(0, limit);

    let harvested = 0;
    for (const id of todo) {
      const ok = await harvestOne(admin, id).catch(() => false);
      if (ok) harvested++;
    }
    return json({ ok: true, harvested, scanned: todo.length });
  }

  // ---- Rep / admin: harvest one lead right now (e.g. just marked booked). ----
  const u = createClient(SUPABASE_URL, ANON, { global: { headers: { Authorization: auth } } });
  const { data: ud } = await u.auth.getUser();
  if (!ud?.user) return json({ ok: false, error: "Unauthorized" }, 401);

  const contactId = String(body.contact_id ?? "").trim();
  if (!contactId) return json({ ok: false, error: "contact_id required" }, 400);
  // RLS check: the caller must be able to see this lead (their company).
  const { data: seen } = await u.from("contacts").select("id").eq("id", contactId).maybeSingle();
  if (!seen) return json({ ok: false, error: "Not found" }, 404);

  const ok = await harvestOne(admin, contactId).catch(() => false);
  return json({ ok: true, harvested: ok ? 1 : 0 });
});
