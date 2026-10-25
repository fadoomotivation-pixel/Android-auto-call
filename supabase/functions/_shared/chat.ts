// One place to ask a model for JSON, with five providers behind each other
// and support for several keys per provider.
//
// Seventeen edge functions share a SINGLE free Groq quota — 100,000 tokens a
// day across voice notes, call coaching, the nightly manager digest, win
// harvesting, x-ray, pulse, focus-five and the rest. With six companies and
// five active reps it is spent by lunchtime, and everything after that fails.
// The reps see it as "AI summary failed"; the manager sees a digest that never
// arrived. Growing the customer base without changing this makes it worse every
// week.
//
// The fix is resilience, not a migration. The default order:
//
//   1. Mistral   — mistral-large, the primary for this work
//   2. Groq      — openai/gpt-oss-120b, fast and proven. The model NAME is
//                  not a constant of nature: on 20 Sep 2026 Groq had retired
//                  every Llama chat model on this account, and because every
//                  caller in this repo swallowed the 404 into a null, the
//                  whole product's AI had simply stopped answering — coach
//                  briefs ended 12 Sep and nobody was told. GROQ_MODEL
//                  overrides this without a deploy; set it the day this one
//                  goes too.
//   3. Gemini    — a different model family
//   4. Cerebras  — late, because it currently answers 402 on every model, and
//                  a dead provider high in the chain costs a wasted round-trip
//                  on every single call that reaches it
//   5. OpenRouter — LAST, the spare: its free models (ids ending ":free") are
//                  capped per day, and which ones exist changes week to week,
//                  so the list is read from OpenRouter itself, not hard-coded
//
// Every attempt has a deadline (CHAT_TIMEOUT_MS, 45s). On 24 Oct a Gemini
// probe got no answer at all and sat there for 150 seconds until the edge
// runtime killed the whole function — so the error never reached the caller,
// and Cerebras, one step further down, was never asked. A provider that does
// not answer is now a provider that failed, and the chain moves on.
//
// Mistral leads for a quota reason, not a quality one. Groq's 100k tokens/day
// is shared by SEVENTEEN functions and is the thing that actually runs out;
// voice notes are its single biggest consumer. Moving them to Mistral leaves
// that scarce budget for the other sixteen. The work itself — turn a ~31
// character Hinglish transcript into a fixed 18-field JSON — is structured
// extraction, where these models barely differ, and it runs in the background
// off a DB trigger, so nobody is waiting on latency either.
//
// INTERACTIVE functions (rep-assistant, assistant-chat) should pass
// prefer:["groq",...] when they adopt this, because there speed IS the feature.
//
// Every fallback is verified against the real key before being trusted, not
// assumed — and doing that has already caught two wrong defaults:
//   • Cerebras does NOT serve llama on this account. Its list is gpt-oss-120b,
//     zai-glm-4.7 and gemma-4-31b — and at the time of writing ALL of them
//     answer 402 "payment required", so this link is dormant until that account
//     is on a paid plan. The code path costs nothing while it sits idle.
//   • Gemini rejected gemini-2.0-flash (429) and gemini-2.5-flash /
//     gemini-2.5-flash-lite (404) on this key. gemini-flash-latest answers, so
//     that is the default — the full flash rather than the lite one, since it
//     is the closer match to the llama 70b it stands in for.
//   • Mistral was the one that just worked: large, medium, small, nemo and
//     ministral all answered. mistral-large-latest is the default because when
//     every option is available there is no reason to take a weaker one for
//     work that has to read dates and callbacks out of Hinglish correctly.
//
// This is exactly why model names are env-overridable and why chat-shim-check
// can list and fire at them: a default that has quietly gone stale looks
// identical to a dead key from a single failed call.
//
// Any key may hold SEVERAL keys separated by commas; each carries its own daily
// allowance. Note that stacking free accounts to raise a quota is against most
// providers' terms and keys can be suspended for it — that is a business call,
// not a technical one, and the code takes no view. A paid tier is the durable
// version.
//
// Every provider is optional. With only GROQ_API_KEY set the behaviour is
// exactly what it always was, so keys can be added one at a time and take
// effect immediately with no redeploy.

/** "a, b ,c" → ["a","b","c"], reading the first env name that has anything. */
function keys(...names: string[]): string[] {
  for (const n of names) {
    const list = (Deno.env.get(n) ?? "")
      .split(/[,\s]+/)
      .map((k) => k.trim())
      .filter(Boolean);
    if (list.length) return list;
  }
  return [];
}

const GROQ_KEYS = keys("GROQ_API_KEY");
// Accepts the lowercase `cerebras` / `mistral` names too, because that is what
// the secrets were actually created as — a silently ignored key is worse than a
// tolerant read.
const CEREBRAS_KEYS = keys("CEREBRAS_API_KEY", "cerebras", "CEREBRAS");
const MISTRAL_KEYS = keys("MISTRAL_API_KEY", "mistral", "MISTRAL");
const GEMINI_KEYS = keys("GEMINI_API_KEY");
const OPENROUTER_KEYS = keys("OPENROUTER_API_KEY");

const GROQ_MODEL = Deno.env.get("GROQ_MODEL") ?? "openai/gpt-oss-120b";
const CEREBRAS_MODEL = Deno.env.get("CEREBRAS_MODEL") ?? "gpt-oss-120b";
const MISTRAL_MODEL = Deno.env.get("MISTRAL_MODEL") ?? "mistral-large-latest";
const GEMINI_MODEL = Deno.env.get("GEMINI_MODEL") ?? "gemini-flash-latest";
const OPENROUTER_MODELS = (Deno.env.get("OPENROUTER_MODEL") ?? "")
  .split(",").map((m) => m.trim()).filter(Boolean);

/** How long one attempt may take before it counts as failed. */
const TIMEOUT_MS = Number(Deno.env.get("CHAT_TIMEOUT_MS")) || 45_000;

export const hasGemini = () => GEMINI_KEYS.length > 0;
export const keyCounts = () => ({
  groq: GROQ_KEYS.length,
  cerebras: CEREBRAS_KEYS.length,
  mistral: MISTRAL_KEYS.length,
  gemini: GEMINI_KEYS.length,
  openrouter: OPENROUTER_KEYS.length,
});

/** True for the failures worth trying another key or provider on. */
function worthFailingOver(status: number, body: string): boolean {
  if (status === 429 || status >= 500) return true;
  const b = body.toLowerCase();
  return b.includes("rate limit") || b.includes("quota") || b.includes("tokens per day") ||
    b.includes("resource_exhausted") || b.includes("exhausted");
}

interface Attempt { ok: boolean; status: number; text: string; raw: string }
type Ask = (key: string, system: string, user: string, temperature: number, timeoutMs: number) => Promise<Attempt>;

/** Groq, Cerebras, Mistral and OpenRouter all speak the OpenAI chat-completions dialect. */
function openAiCompatible(url: string, model: string) {
  return async (key: string, system: string, user: string, temperature: number, timeoutMs: number): Promise<Attempt> => {
    const r = await fetch(url, {
      method: "POST",
      signal: AbortSignal.timeout(timeoutMs),
      headers: { Authorization: `Bearer ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model,
        temperature,
        response_format: { type: "json_object" },
        messages: [
          { role: "system", content: system },
          { role: "user", content: user },
        ],
      }),
    });
    const raw = await r.text();
    let text = "";
    try { text = JSON.parse(raw)?.choices?.[0]?.message?.content ?? ""; } catch { /* keep raw for the error */ }
    return { ok: r.ok && !!text.trim(), status: r.status, text, raw };
  };
}

/**
 * One provider, several of its models, the first that answers.
 *
 * A provider refusing ONE model is not the provider being down. On 24 Oct
 * Mistral answered every call with 403 "This model is not available in your
 * subscription tier" for mistral-large — so the whole chain had silently been
 * running on Groq alone — and Groq's gpt-oss-120b had spent its 100k tokens for
 * the day while its sibling models each still had their own. Whichever model
 * answers is remembered, so the refusals cost one round-trip per cold start,
 * not one per call.
 */
function withModels(url: string, models: string[], nextModel: (status: number, raw: string) => boolean): Ask {
  const list = [...new Set(models.filter(Boolean))];
  let live: string | null = null;
  return async (key: string, system: string, user: string, temperature: number, timeoutMs: number): Promise<Attempt> => {
    const order = live ? [live, ...list.filter((m) => m !== live)] : list;
    let last: Attempt = { ok: false, status: 0, text: "", raw: "no model" };
    for (const model of order) {
      last = await openAiCompatible(url, model)(key, system, user, temperature, timeoutMs);
      if (last.ok) { live = model; return last; }
      if (!nextModel(last.status, last.raw)) return last;
    }
    return last;
  };
}

const askGroq = withModels(
  "https://api.groq.com/openai/v1/chat/completions",
  [GROQ_MODEL, "openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b"],
  // Gone, or THIS model's allowance spent — per day or per minute. Groq meters
  // every model on its own ("Rate limit reached for model `openai/gpt-oss-20b`
  // … tokens per minute (TPM): Limit 8000"), so its sibling still has a full
  // minute. On 25 Oct two of seven voice-coach answers sent together failed
  // on that one model's minute, while every other Groq model sat idle and the
  // rest of the chain was down (Mistral 429, Cerebras 402, Gemini 503).
  //
  // Or this model wrote JSON Groq could not parse ("json_validate_failed").
  // That is the model, not the request: on 24 Oct gpt-oss-120b returned an
  // empty generation for one voice-coach answer, the chain gave up on Groq,
  // and the rep would have waited on Gemini's 45-second silence instead.
  (status, raw) => status === 404 || status === 429 || /decommissioned|does not exist/i.test(raw) ||
    (status === 400 && /json_validate_failed/i.test(raw)),
);
const askCerebras = withModels(
  "https://api.cerebras.ai/v1/chat/completions",
  [CEREBRAS_MODEL, "gpt-oss-120b", "zai-glm-4.7", "gemma-4-31b"],
  // Only "no such model". A 402 is the whole account, not one model.
  (status) => status === 404,
);
const askMistral = withModels(
  "https://api.mistral.ai/v1/chat/completions",
  [MISTRAL_MODEL, "mistral-large-latest", "mistral-medium-latest", "mistral-small-latest"],
  (status, raw) => status === 404 || (status === 403 && /tier|not available/i.test(raw)),
);

/** Families that read Hinglish and keep to a JSON shape, best first. Anything
 *  else free comes after them. */
const OPENROUTER_PREFER = [/gpt-oss-120b/, /llama-3\.3-70b/, /deepseek/, /qwen3/, /gemma/, /gpt-oss/];

/** OpenRouter's free models, asked of OpenRouter itself (a public list, no
 *  key needed) — OPENROUTER_MODEL pins them instead. */
async function openRouterModels(): Promise<string[]> {
  if (OPENROUTER_MODELS.length) return OPENROUTER_MODELS;
  try {
    const r = await fetch("https://openrouter.ai/api/v1/models", { signal: AbortSignal.timeout(10_000) });
    const j = await r.json() as { data?: { id?: string; context_length?: number }[] };
    const rank = (id: string) => {
      const i = OPENROUTER_PREFER.findIndex((re) => re.test(id));
      return i < 0 ? OPENROUTER_PREFER.length : i;
    };
    return (j.data ?? [])
      .filter((m) => String(m.id ?? "").endsWith(":free") && (m.context_length ?? 0) >= 32_000)
      .map((m) => String(m.id))
      .sort((a, b) => rank(a) - rank(b))
      .slice(0, 4);
  } catch {
    return [];
  }
}

let openRouterAsk: Ask | null = null;
async function askOpenRouter(key: string, system: string, user: string, temperature: number, timeoutMs: number): Promise<Attempt> {
  if (!openRouterAsk) {
    const models = await openRouterModels();
    if (!models.length) return { ok: false, status: 0, text: "", raw: "OpenRouter listed no free model" };
    openRouterAsk = withModels(
      "https://openrouter.ai/api/v1/chat/completions",
      models,
      // This model is gone or cannot do JSON. The per-day cap on free models
      // is the whole account, so a 429 is not a reason to try the next one.
      (status, raw) => status === 404 || (status === 400 && /model|endpoint/i.test(raw)),
    );
  }
  return openRouterAsk(key, system, user, temperature, timeoutMs);
}

async function askGemini(key: string, system: string, user: string, temperature: number, timeoutMs: number): Promise<Attempt> {
  const url =
    `https://generativelanguage.googleapis.com/v1beta/models/${GEMINI_MODEL}:generateContent?key=${key}`;
  const r = await fetch(url, {
    method: "POST",
    signal: AbortSignal.timeout(timeoutMs),
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: system }] },
      contents: [{ role: "user", parts: [{ text: user }] }],
      generationConfig: { temperature, responseMimeType: "application/json" },
    }),
  });
  const raw = await r.text();
  let text = "";
  try {
    const j = JSON.parse(raw);
    text = (j?.candidates?.[0]?.content?.parts ?? [])
      .map((p: { text?: string }) => p?.text ?? "").join("").trim();
  } catch { /* keep raw for the error */ }
  return { ok: r.ok && !!text.trim(), status: r.status, text, raw };
}

/**
 * Walk a provider's keys until one answers.
 *
 * The starting point rotates, so with several keys the load spreads instead of
 * hammering the first one until it dies and then paying a wasted 429 on it for
 * every request after that. A 429 costs no tokens, only time — but with three
 * exhausted keys that is three wasted round-trips on every call.
 */
async function tryKeys(
  ks: string[],
  ask: Ask,
  label: string,
  system: string,
  user: string,
  temperature: number,
  timeoutMs: number,
): Promise<{ hit?: Attempt; errors: string[] }> {
  const errors: string[] = [];
  if (ks.length === 0) return { errors };
  const start = Math.floor(Math.random() * ks.length);
  for (let i = 0; i < ks.length; i++) {
    const idx = (start + i) % ks.length;
    const a = await ask(ks[idx], system, user, temperature, timeoutMs).catch((e) => ({
      ok: false, status: 0, text: "", raw: String(e),
    } as Attempt));
    if (a.ok) return { hit: a, errors };
    errors.push(`${label}#${idx + 1} ${a.status}: ${a.raw.slice(0, 200)}`);
    // A hard rejection (bad key, bad request) will fail the same way on every
    // other key, so don't burn the rest of the list on it.
    if (a.status !== 200 && !worthFailingOver(a.status, a.raw)) break;
  }
  return { errors };
}

export type Provider = "groq" | "cerebras" | "mistral" | "gemini" | "openrouter";

/** Overridable without a deploy: CHAT_ORDER="groq,gemini" etc. */
const DEFAULT_ORDER: Provider[] = ((Deno.env.get("CHAT_ORDER") ?? "")
  .split(/[,\s]+/).map((s) => s.trim()).filter(Boolean) as Provider[])
  .filter((p) => ["groq", "cerebras", "mistral", "gemini", "openrouter"].includes(p));
if (DEFAULT_ORDER.length === 0) DEFAULT_ORDER.push("mistral", "groq", "gemini", "cerebras", "openrouter");

/**
 * Ask for a JSON reply. Returns the raw JSON string the model produced.
 *
 * `only` restricts the attempt to one provider — used by the health check to
 * prove each link of the chain works on its own, which a plain call can never
 * show while the first provider is still healthy.
 *
 * `prefer` overrides the order for one call, so a latency-sensitive caller can
 * put Groq first without changing it for everyone.
 *
 * `timeoutMs` caps each attempt for one call. The 45-second default suits a
 * summary nobody is waiting on; someone holding a phone needs an answer or a
 * failure in seconds.
 *
 * Throws with every provider/key error when none could answer, so whatever
 * stores the failure records something a human can act on.
 */
export async function chatJson(
  system: string,
  user: string,
  opts: { temperature?: number; only?: Provider; prefer?: Provider[]; timeoutMs?: number } = {},
): Promise<{ text: string; provider: Provider }> {
  const temperature = opts.temperature ?? 0.2;
  const timeoutMs = opts.timeoutMs ?? TIMEOUT_MS;
  const byName: Record<Provider, [string[], Ask]> = {
    mistral: [MISTRAL_KEYS, askMistral],
    groq: [GROQ_KEYS, askGroq],
    gemini: [GEMINI_KEYS, askGemini],
    cerebras: [CEREBRAS_KEYS, askCerebras],
    openrouter: [OPENROUTER_KEYS, askOpenRouter],
  };
  const order = opts.prefer?.length ? opts.prefer : DEFAULT_ORDER;
  const chain = order
    .filter((n) => byName[n])
    .map((n) => [n, ...byName[n]] as [Provider, string[], Ask]);
  const use = opts.only ? chain.filter(([name]) => name === opts.only) : chain;

  if (use.every(([, ks]) => ks.length === 0)) {
    throw new Error(`No key configured for ${opts.only ?? "any provider"}.`);
  }

  const errors: string[] = [];
  for (const [name, ks, ask] of use) {
    const r = await tryKeys(ks, ask, name, system, user, temperature, timeoutMs);
    if (r.hit) return { text: r.hit.text, provider: name };
    errors.push(...r.errors);
  }
  throw new Error(errors.join(" | ") || "no provider answered");
}

/**
 * chatJson, parsed, and never throwing — the same { data, error, model } shape
 * groqJson returns, so a caller moves off the single Groq quota by changing one
 * word. Mistral first by default: the weekly report card, the nightly persona
 * and the after-call WhatsApp each send several thousand tokens, and on Groq
 * alone they were spending the 100k/day that call summaries need (24 Oct: the
 * first after-call draft died on "429 … tokens per day").
 */
export async function askJson<T = Record<string, unknown>>(
  system: string,
  user: string,
  temperature = 0.2,
): Promise<{ data: T | null; error: string | null; model: string | null }> {
  try {
    const { text, provider } = await chatJson(system, user, { temperature });
    try {
      return { data: JSON.parse(text) as T, error: null, model: provider };
    } catch {
      return { data: null, error: `unparseable JSON from ${provider}: ${text.slice(0, 120)}`, model: provider };
    }
  } catch (e) {
    return { data: null, error: String((e as Error)?.message ?? e).slice(0, 400), model: null };
  }
}
