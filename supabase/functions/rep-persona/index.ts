// Who each telecaller is, as her own calls and chats show it.
//
// The founder's words: "har telecallers k call recording sun k ek persona banta
// rahe". The drafter already copied a rep's voice from her last few WhatsApp
// messages; it did not know how she SELLS — what she leads with, what she is
// good at, where calls slip away. This reads her recent recorded calls (each
// already summarised, some rated by the coach) and her own outgoing messages,
// and writes that down once a night. follow-up-draft writes in that voice, and
// the founder can read it on the AI Coach page.
//
// Her phrases are kept only if she really wrote them: every one is checked
// against her own messages, so a persona can never put words in her mouth.
//
// It is also how the coach knows her. Each persona carries ONE focus: the habit
// that would win her the most deals, with the words to say. A focus is kept
// for a week, because a goal that changes every night is noise. When the week
// is up, the coach reads her newest calls for whether she got better at it,
// keeps that answer in focus_history, and sets the next focus, so the coach
// that rings her in the morning remembers what it asked of her last week.
//
//   cron (service key)  { mode: "build", limit }    reps with new calls since the last build
//   admin (JWT)         { mode: "get" | "rebuild", salesperson_id }
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";
import { askJson } from "../_shared/chat.ts";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (o: unknown, s = 200) =>
  new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });

/** Fewer than this and it is a guess about a person, not a description of one. */
const MIN_CALLS = 5;
const DAYS = 21;
/** How long a focus stands before the coach checks it and sets the next. */
const FOCUS_DAYS = 7;

type Focus = { habit: string; say: string; set_at: string };
type FocusResult = { habit: string; set_at: string; result: "better" | "same" | "not_seen"; evidence: string; checked_at: string };

const FOCUS_ASK =
  ' Also include "focus": {"habit": string, "say": string}. focus.habit: the ONE habit that would win her the ' +
  "most deals this week, seen in her calls (often her biggest watch_out), max 14 words, said kindly, starting " +
  "with a verb, e.g. \"Fix the visit day before you end the call\". focus.say: the exact words for her to say on " +
  "a call to do it, max 25 words, simple Indian English. If a line under WHAT HAS WORKED IN YOUR COMPANY fits, " +
  "use it.";

const LAST_FOCUS_ASK =
  ' Her focus for the past week is given under LAST WEEK\'S FOCUS. Also include "last_focus": {"result": ' +
  '"better"|"same"|"not_seen", "evidence": string}. result "better" only if her newest calls clearly show she ' +
  'now does it; "same" if they show she still misses it; "not_seen" if the notes cannot tell. evidence: max 20 ' +
  "words, from the notes.";

const SYSTEM =
  "You describe ONE Indian real-estate telecaller from short notes on her own recorded calls and her own " +
  "WhatsApp messages. The founder reads this, and an assistant uses it to write messages in her voice. " +
  'Reply ONLY as JSON: {"summary": string, "how_she_sounds": string, "how_she_sells": string, ' +
  '"strengths": string[], "watch_out": string[], "her_phrases": string[]}. ' +
  "summary: one line, max 20 words, who she is on the phone. " +
  "how_she_sounds: max 25 words — her tone and language mix (Hindi, English, Hinglish), formal or friendly, " +
  "how she greets and signs off, taken from her messages. " +
  "how_she_sells: max 30 words — what she leads with, which projects or offers she talks about, how she " +
  "tries to get a site visit. " +
  "strengths: 2 or 3 things she does well, max 12 words each, each one seen in the notes. " +
  "watch_out: 1 or 2 things that cost her deals, max 14 words each, said kindly. " +
  "her_phrases: 3 to 6 short phrases COPIED EXACTLY from her own WhatsApp messages, as she wrote them. " +
  "Simple everyday English for everything except her_phrases. Only what the notes show. Never invent.";

type Rep = { id: string; company_id: string; full_name: string | null };

/**
 * The focus she carries out of tonight's build. Inside its week it stands as
 * it is. After it, last week's goes into the history with what her calls
 * showed, and the new one starts its week. A night the model gives no habit
 * changes nothing: she keeps the one she has, and it is checked next time.
 */
function nextFocus(
  old: { focus?: Focus; focus_history?: FocusResult[] },
  needFocus: boolean,
  data: Record<string, unknown>,
): { focus?: Focus; focus_history: FocusResult[] } {
  const history = Array.isArray(old.focus_history) ? old.focus_history.slice(0, 4) : [];
  const kept = { ...(old.focus?.habit ? { focus: old.focus } : {}), focus_history: history };
  if (!needFocus) return kept;
  const f = data.focus as { habit?: unknown; say?: unknown } | undefined;
  const habit = typeof f?.habit === "string" ? f.habit.trim().slice(0, 120) : "";
  if (!habit) return kept;
  const now = new Date().toISOString();
  if (old.focus?.habit) {
    const l = data.last_focus as { result?: unknown; evidence?: unknown } | undefined;
    const result = l?.result === "better" || l?.result === "same" ? l.result : "not_seen";
    const evidence = typeof l?.evidence === "string" ? l.evidence.trim().slice(0, 160) : "";
    history.unshift({ habit: old.focus.habit, set_at: old.focus.set_at, result, evidence, checked_at: now });
  }
  const say = typeof f?.say === "string" ? f.say.trim().slice(0, 200) : "";
  return { focus: { habit, say, set_at: now }, focus_history: history.slice(0, 4) };
}

async function build(admin: SupabaseClient, rep: Rep): Promise<{ ok: boolean; error?: string; persona?: unknown }> {
  const since = new Date(Date.now() - DAYS * 86400_000).toISOString();
  const [{ data: calls }, { data: msgs }, { data: prev }, { data: book }] = await Promise.all([
    admin.from("call_logs")
      .select("started_at, duration_seconds, summary, suggested_disposition, coach_feedback(rating, good, improve)")
      .eq("salesperson_id", rep.id).gte("started_at", since).gte("duration_seconds", 45)
      .not("summary", "is", null).order("duration_seconds", { ascending: false }).limit(25),
    admin.from("wa_observed_messages")
      .select("body").eq("salesperson_id", rep.id).eq("direction", "out").is("archived_at", null)
      .not("body", "is", null).order("sent_at", { ascending: false }).limit(120),
    admin.from("rep_personas").select("persona").eq("salesperson_id", rep.id).maybeSingle(),
    // What has moved buyers forward on her company's calls (win-harvest mode book).
    admin.from("buyer_book").select("buyer_says, reply").eq("company_id", rep.company_id)
      .not("reply", "is", null).order("calls", { ascending: false }).limit(6),
  ]);
  const old = (prev?.persona ?? {}) as { focus?: Focus; focus_history?: FocusResult[] };
  const focusAge = old.focus?.set_at ? Date.now() - Date.parse(old.focus.set_at) : Infinity;
  const needFocus = !old.focus?.habit || focusAge >= FOCUS_DAYS * 86400_000;
  const checkLast = needFocus && !!old.focus?.habit;
  const callRows = (calls ?? []) as Array<{
    started_at: string; duration_seconds: number; summary: string; suggested_disposition: string | null;
    coach_feedback: { rating: number | null; good: string | null; improve: string | null }
      | { rating: number | null; good: string | null; improve: string | null }[] | null;
  }>;
  if (callRows.length < MIN_CALLS) return { ok: false, error: `Only ${callRows.length} recorded calls in ${DAYS} days.` };

  const mine = [...new Set(((msgs ?? []) as { body: string }[])
    .map((m) => String(m.body ?? "").trim()).filter((t) => t.length >= 20 && t.length <= 400))].slice(0, 30);

  const callLines = callRows.map((c, i) => {
    const fb = Array.isArray(c.coach_feedback) ? c.coach_feedback[0] : c.coach_feedback;
    // The date lets "is she better at it now" be read off her newest calls.
    const day = new Date(c.started_at).toLocaleDateString("en-IN", { timeZone: "Asia/Kolkata", day: "numeric", month: "short" });
    return [
      `Call ${i + 1} · ${day} · ${Math.max(1, Math.round(c.duration_seconds / 60))} min`,
      c.suggested_disposition ? `result: ${c.suggested_disposition}` : "",
      String(c.summary).replace(/\s+/g, " ").slice(0, 280),
      fb?.rating ? `coach ${fb.rating}/5` : "",
      fb?.good ? `coach liked: ${String(fb.good).slice(0, 120)}` : "",
      fb?.improve ? `coach said improve: ${String(fb.improve).slice(0, 120)}` : "",
    ].filter(Boolean).join(" · ");
  });

  const worked = ((book ?? []) as { buyer_says: string; reply: string }[])
    .map((b) => `- When buyers say "${b.buyer_says}": ${b.reply}`);
  const out = await askJson<Record<string, unknown>>(
    SYSTEM + (needFocus ? FOCUS_ASK : "") + (checkLast ? LAST_FOCUS_ASK : ""),
    `Telecaller: ${rep.full_name ?? "telecaller"}\n\nHER RECORDED CALLS:\n${callLines.join("\n")}\n\n` +
    (mine.length ? `HER OWN WHATSAPP MESSAGES:\n${mine.map((m) => `- ${m}`).join("\n")}` : "HER OWN WHATSAPP MESSAGES: none captured.") +
    (needFocus && worked.length ? `\n\nWHAT HAS WORKED IN YOUR COMPANY:\n${worked.join("\n")}` : "") +
    (checkLast ? `\n\nLAST WEEK'S FOCUS: ${old.focus!.habit}` : ""),
    0.3);
  if (!out.data) return { ok: false, error: out.error ?? "The coach did not answer." };

  const str = (v: unknown, n: number) => typeof v === "string" ? v.trim().slice(0, n) : "";
  const list = (v: unknown, k: number, n: number) =>
    (Array.isArray(v) ? v : []).map((x) => str(x, n)).filter(Boolean).slice(0, k);
  // Only words she really wrote. Matched loosely on spacing and case, never on content.
  const norm = (t: string) => t.toLowerCase().replace(/\s+/g, " ");
  const corpus = norm(mine.join("\n"));
  const persona = {
    summary: str(out.data.summary, 200),
    how_she_sounds: str(out.data.how_she_sounds, 260),
    how_she_sells: str(out.data.how_she_sells, 300),
    strengths: list(out.data.strengths, 3, 120),
    watch_out: list(out.data.watch_out, 2, 140),
    her_phrases: list(out.data.her_phrases, 6, 80).filter((p) => corpus.includes(norm(p))),
    ...nextFocus(old, needFocus, out.data),
  };
  if (!persona.summary) return { ok: false, error: "The answer was empty." };

  await admin.from("rep_personas").upsert({
    salesperson_id: rep.id,
    company_id: rep.company_id,
    persona,
    built_from: { calls: callRows.length, messages: mine.length },
    model: out.model,
    built_at: new Date().toISOString(),
  });
  return { ok: true, persona };
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  const body = await req.json().catch(() => ({} as Record<string, unknown>));
  const bearer = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "").trim();
  const admin = createClient(SUPABASE_URL, SERVICE);

  // ---- nightly: the reps who made new recorded calls since their last build ----
  if (bearer === SERVICE) {
    if (body.mode !== "build") return json({ ok: false, error: "unknown service mode" }, 400);
    const limit = Math.min(Math.max(Number(body.limit) || 3, 1), 6);
    const since = new Date(Date.now() - DAYS * 86400_000).toISOString();
    const { data: recent } = await admin.from("call_logs")
      .select("salesperson_id, started_at")
      .gte("started_at", since).gte("duration_seconds", 45).not("summary", "is", null)
      .not("salesperson_id", "is", null).order("started_at", { ascending: false }).limit(1000);
    const latest = new Map<string, { n: number; last: string }>();
    for (const r of (recent ?? []) as { salesperson_id: string; started_at: string }[]) {
      const e = latest.get(r.salesperson_id) ?? { n: 0, last: r.started_at };
      e.n++;
      latest.set(r.salesperson_id, e);
    }
    const ids = [...latest.entries()].filter(([, e]) => e.n >= MIN_CALLS).map(([id]) => id);
    if (!ids.length) return json({ ok: true, built: 0 });
    const [{ data: built }, { data: reps }] = await Promise.all([
      admin.from("rep_personas").select("salesperson_id, built_at").in("salesperson_id", ids),
      admin.from("profiles").select("id, company_id, full_name").in("id", ids).eq("role", "salesperson"),
    ]);
    const builtAt = new Map(((built ?? []) as { salesperson_id: string; built_at: string }[])
      .map((b) => [b.salesperson_id, b.built_at]));
    // New calls since the last build, or never built. Everyone else is unchanged.
    const due = ((reps ?? []) as Rep[])
      .filter((r) => !builtAt.has(r.id) || latest.get(r.id)!.last > builtAt.get(r.id)!)
      .slice(0, limit);
    let ok = 0, failed = 0;
    for (const r of due) {
      const b = await build(admin, r).catch((e) => ({ ok: false, error: String(e) }));
      if (b.ok) ok++; else failed++;
    }
    return json({ ok: true, built: ok, failed });
  }

  // ---- admin: read or rebuild one telecaller's persona ----
  const u = createClient(SUPABASE_URL, ANON, { global: { headers: { Authorization: `Bearer ${bearer}` } } });
  const { data: ud } = await u.auth.getUser();
  if (!ud?.user) return json({ ok: false, error: "Unauthorized" }, 401);
  const [{ data: me }, { data: pa }] = await Promise.all([
    admin.from("profiles").select("role, company_id").eq("id", ud.user.id).maybeSingle(),
    admin.from("platform_admins").select("user_id").eq("user_id", ud.user.id).maybeSingle(),
  ]);
  if (me?.role !== "admin" && !pa) return json({ ok: false, error: "Admins only" }, 403);

  const { data: rep } = await admin.from("profiles").select("id, company_id, full_name")
    .eq("id", String(body.salesperson_id ?? "")).maybeSingle();
  if (!rep) return json({ ok: false, error: "No such telecaller." }, 404);
  if (!pa && rep.company_id !== me?.company_id) return json({ ok: false, error: "Not your company." }, 403);

  if (body.mode === "rebuild") {
    const b = await build(admin, rep as Rep);
    if (!b.ok) return json({ ok: false, error: b.error });
  } else if (body.mode !== "get") {
    return json({ ok: false, error: "unknown mode" }, 400);
  }
  const { data: row } = await admin.from("rep_personas")
    .select("persona, built_from, built_at").eq("salesperson_id", rep.id).maybeSingle();
  return json({ ok: true, persona: row?.persona ?? null, built_from: row?.built_from ?? null, built_at: row?.built_at ?? null });
});
