// What a telecaller SAID about a site visit, turned into the update.
//
// The founder: "ek aisa ai coach ... bolne wala, interactive baat kre, baat
// karke puche site visit hui ya nahi or update kr de" — a coach that talks,
// asks whether the visit happened, and updates the CRM.
//
// The phone does the talking and the listening (Android's own text-to-speech
// and speech recognition — free, and already on every phone). This function
// does the one thing the phone cannot: it reads what she said — Hindi,
// Hinglish or English, through speech-to-text and its mistakes — and turns it
// into exactly the answer the buttons give: did they come, how did it go, what
// happens next and when.
//
// IT NEVER SAVES ANYTHING. It returns what it understood and one line for the
// phone to read back ("Amit came and is still thinking. I will book the next
// call tomorrow at 11 AM. Shall I save it?"). The app saves only after she
// says yes, through the same code the buttons use — so a spoken answer and a
// tapped answer can never mean two different things.
//
// The line it reads back is built here from the fields, not written by the
// model. A model asked to "confirm" will sometimes confirm something she never
// said, and she is listening, not reading.
//
//   POST (rep JWT) { contact_id, said, previous?, asked?, name? }
//     → { ok, understood: { came, outcome, next_at, token_amount, note, clear }, say, needs }
//
// `previous` is what the last turn understood and `asked` is the line the
// phone just spoke, so a follow-up answer or a correction ("nahi, Tuesday ko")
// is read against both.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";
import { chatJson } from "../_shared/chat.ts";
import { istParts, normalize, sayBack, SYSTEM } from "../_shared/coachvoice.ts";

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

/** Her words → what she meant, and the line to read back. */
async function understand(
  name: string, visit: string, project: string | null, said: string, previous: unknown, asked: string,
): Promise<Record<string, unknown>> {
  const now = Date.now();
  const p = istParts(now);
  const today = new Date(now).toLocaleString("en-IN", {
    timeZone: "Asia/Kolkata", weekday: "long", day: "numeric", month: "short", year: "numeric",
    hour: "numeric", minute: "2-digit", hour12: true,
  });
  const user = [
    `TODAY: ${today} (India). Weekday number ${p.dow} (0 = Sunday).`,
    `CUSTOMER: ${name} · site visit was booked for ${visit}${project ? ` · project ${project}` : ""}`,
    `QUESTION: Did ${name} come for the site visit, and what happens next?`,
    // "Nahi, Tuesday" only means something next to the line it answers.
    previous && asked ? `COACH SAID: "${asked}"` : "",
    `SHE SAID: "${said}"`,
    previous ? `PREVIOUS: ${JSON.stringify(previous)}` : "",
  ].filter(Boolean).join("\n");

  try {
    // Speed is the feature: she is holding the phone and waiting. Twelve
    // seconds a try, and Gemini last — its key has been answering with
    // silence, and silence is the one thing a voice cannot sit through.
    const r = await chatJson(SYSTEM, user, {
      temperature: 0,
      prefer: ["groq", "mistral", "cerebras", "openrouter", "gemini"],
      timeoutMs: 12_000,
    });
    const understood = normalize(JSON.parse(r.text) as Record<string, unknown>, now, previous as Record<string, unknown> | null);
    const { say, needs } = sayBack(name, understood, now);
    return { ok: true, understood, say, needs, provider: r.provider };
  } catch (e) {
    // Every provider's refusal, whole, for the log. The phone needs only the
    // line to read out.
    const error = String((e as Error)?.message ?? e);
    console.error("coach-voice: no model answered —", error);
    return { ok: false, error, say: "I cannot understand voice right now. Please use the buttons." };
  }
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  const body = await req.json().catch(() => ({} as Record<string, unknown>));
  const bearer = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "").trim();
  const said = String(body.said ?? "").trim().slice(0, 600);
  const previous = body.previous && typeof body.previous === "object" ? body.previous : null;
  const asked = String(body.asked ?? "").trim().slice(0, 300);

  // A dry run for whoever holds the service key: no lead, nothing read or
  // written — how a sentence is understood, so the reading can be checked
  // against real answers before a rep ever hears it.
  if (bearer === SERVICE && body.test === true) {
    if (!said) return json({ ok: false, error: "said is required" }, 400);
    return json(await understand(String(body.name ?? "the customer"), String(body.visit ?? "yesterday"), null, said, previous, asked));
  }

  const u = createClient(SUPABASE_URL, ANON, { global: { headers: { Authorization: `Bearer ${bearer}` } } });
  const { data: ud } = await u.auth.getUser();
  if (!ud?.user) return json({ ok: false, error: "Unauthorized" }, 401);

  const contactId = String(body.contact_id ?? "");
  if (!said || !contactId) return json({ ok: false, error: "contact_id and said are required" }, 400);

  // Her own lead, read as her: RLS decides, so a lead she cannot see is a
  // lead this cannot talk about.
  const { data: lead } = await u.from("contacts")
    .select("id, name, salesperson_id, site_visit_at, site_visit_project")
    .eq("id", contactId).maybeSingle();
  if (!lead) return json({ ok: false, error: "Lead not found." }, 404);
  const admin = createClient(SUPABASE_URL, SERVICE);
  const [{ data: me }, { data: pa }] = await Promise.all([
    admin.from("profiles").select("role").eq("id", ud.user.id).maybeSingle(),
    admin.from("platform_admins").select("user_id").eq("user_id", ud.user.id).maybeSingle(),
  ]);
  if (lead.salesperson_id !== ud.user.id && me?.role !== "admin" && !pa) {
    return json({ ok: false, error: "Not your lead." }, 403);
  }

  // The name as her app shows it, so the coach says what she reads. A lead
  // saved under a phone number would otherwise be read out digit by digit.
  const name = String(body.name ?? "").trim().slice(0, 60) || String(lead.name ?? "").trim() || "the customer";
  const visit = lead.site_visit_at
    ? new Date(lead.site_visit_at).toLocaleString("en-IN", {
      timeZone: "Asia/Kolkata", weekday: "short", day: "numeric", month: "short", hour: "numeric", minute: "2-digit", hour12: true,
    })
    : "a day that has gone by";
  const r = await understand(name, visit, lead.site_visit_project ?? null, said, previous, asked);
  if (!r.ok) r.error = "no model answered";
  return json(r);
});
