// What buyers say, and what moved them forward: the pure half of the book.
//
// The founder wants the coach's brain to grow on its own from the team's
// calls. The win harvest already learns from a lead that reached a visit;
// this learns from the CALLS: the worries buyers keep raising ("loan is not
// approved yet", "the location is far"), and, for each, what the telecaller
// said on the calls where the buyer moved forward anyway.
//
// The model reads numbered call notes and proposes the book. Everything it is
// trusted with is checked here, so the brain only ever holds what the calls
// show:
//   - a worry counts only when 3 or more real notes cite it, and its count is
//     the notes it cites, counted in code, never a number the model wrote;
//   - a reply is kept only when it cites notes that MOVED FORWARD and raised
//     that same worry. Otherwise the book says plainly that nothing has worked
//     yet, which is something a manager can act on.
//
// Kept apart from win-harvest so it can be tested without a server.

export const BOOK_DAYS = 30;
/** A worry raised on fewer calls than this is one buyer, not a pattern. */
export const MIN_CALLS = 3;
export const MAX_ENTRIES = 8;

export type BookCall = {
  id: string;
  started_at: string;
  duration_seconds: number | null;
  summary: string | null;
  suggested_disposition: string | null;
  ai_actions: { objections?: unknown; promise_at?: unknown } | null;
};

export type BookEntry = {
  slug: string;
  buyer_says: string;
  /** Notes that raised it, counted here. */
  calls: number;
  /** What moved buyers forward, or null when no call has yet. */
  reply: string | null;
  /** Moved-forward notes the reply is taken from. */
  reply_calls: number;
};

/** The buyer took a step: a visit fixed, real interest, or a next call agreed. */
export function movedForward(c: BookCall): string | null {
  const d = String(c.suggested_disposition ?? "");
  if (d === "site_visit") return "site visit fixed";
  if (d === "interested") return "interested";
  if (c.ai_actions?.promise_at) return "next call agreed";
  return null;
}

function objections(c: BookCall): string[] {
  const o = c.ai_actions?.objections;
  return Array.isArray(o) ? o.map((x) => String(x).trim()).filter(Boolean).slice(0, 4) : [];
}

/**
 * Which calls the model reads: the newest that moved forward (where a reply
 * can come from) and the newest that did not but carry a worry (where the
 * worry is counted). About eighty short notes, one prompt.
 */
export function pickCalls(rows: BookCall[], forward = 45, stuck = 35): BookCall[] {
  const usable = rows.filter((r) => String(r.summary ?? "").trim().length >= 40);
  const fwd = usable.filter((r) => movedForward(r)).slice(0, forward);
  const rest = usable.filter((r) => !movedForward(r));
  const worried = rest.filter((r) => objections(r).length > 0);
  const others = rest.filter((r) => objections(r).length === 0);
  const notFwd = [...worried, ...others].slice(0, stuck);
  return [...fwd, ...notFwd].sort((a, b) => b.started_at.localeCompare(a.started_at));
}

/** The numbered notes, C1 first. The numbers are what the model cites. */
export function bookNotes(calls: BookCall[]): string {
  return calls.map((c, i) => {
    const fwd = movedForward(c);
    const mins = Math.max(1, Math.round((c.duration_seconds ?? 0) / 60));
    const worries = objections(c);
    return [
      `C${i + 1}`,
      fwd ? `MOVED FORWARD: ${fwd}` : `did not move${c.suggested_disposition ? `: ${c.suggested_disposition.replace(/_/g, " ")}` : ""}`,
      `${mins} min`,
      String(c.summary).replace(/\s+/g, " ").trim().slice(0, 260),
      worries.length ? `buyer worries: ${worries.join("; ")}` : "",
    ].filter(Boolean).join(" · ");
  }).join("\n");
}

export const BOOK_SYSTEM =
  "You study short notes on one Indian real-estate company's recent sales calls. Each note is numbered (C1, C2 …), " +
  "says whether the buyer MOVED FORWARD (a site visit fixed, real interest, or a next call agreed) or did not, and " +
  "summarises the call.\n" +
  "Find what BUYERS say again and again that holds a sale back: a worry, a question or a push-back (price, " +
  "location, loan, payment plan, family, timing, 'not interested', 'send details' …).\n" +
  'Reply ONLY as JSON: {"book": [{"buyer_says": string, "calls": number[], "reply": string, "reply_from": number[]}]}.\n' +
  'buyer_says: the worry in the buyer\'s own simple words, max 8 words, e.g. "price is too high", ' +
  '"loan is not approved yet".\n' +
  "calls: the numbers of EVERY note where a buyer said this. Only list a worry that comes up in 3 or more notes.\n" +
  "reply: what the telecaller said or did on the notes that MOVED FORWARD despite this worry, as one short line " +
  "another telecaller can say, max 30 words, simple Indian English. Use only what those notes show: the price, " +
  "offer, plan or next step that worked. If no MOVED FORWARD note shows how this worry was handled, reply \"\".\n" +
  "reply_from: the numbers of the MOVED FORWARD notes the reply is taken from.\n" +
  "Up to 8 worries, most common first. Never invent prices, offers or numbers that are not in the notes.";

export function slugOf(text: string): string {
  return text.toLowerCase().normalize("NFKD").replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 48);
}

function citations(v: unknown, n: number): number[] {
  if (!Array.isArray(v)) return [];
  const out = new Set<number>();
  for (const x of v) {
    const k = typeof x === "number" ? x : Number(String(x).replace(/^C/i, ""));
    if (Number.isInteger(k) && k >= 1 && k <= n) out.add(k);
  }
  return [...out];
}

/** The model's book, kept only where the notes back it. */
export function validateBook(raw: unknown, calls: BookCall[]): BookEntry[] {
  const list = (raw as { book?: unknown } | null)?.book;
  if (!Array.isArray(list)) return [];
  const n = calls.length;
  const seen = new Set<string>();
  const out: BookEntry[] = [];
  for (const e of list as Array<Record<string, unknown>>) {
    const says = String(e?.buyer_says ?? "").replace(/["“”]/g, "").replace(/\s+/g, " ").trim();
    if (says.length < 3 || says.length > 80) continue;
    const slug = slugOf(says);
    if (!slug || seen.has(slug)) continue;
    const cited = citations(e?.calls, n);
    if (cited.length < MIN_CALLS) continue;
    // A reply counts only from a call that raised this worry and still moved on.
    const from = citations(e?.reply_from, n).filter((k) => cited.includes(k) && movedForward(calls[k - 1]));
    const replyText = String(e?.reply ?? "").replace(/\s+/g, " ").trim().slice(0, 240);
    const reply = from.length && replyText.length >= 10 ? replyText : null;
    seen.add(slug);
    out.push({ slug, buyer_says: says, calls: cited.length, reply, reply_calls: reply ? from.length : 0 });
  }
  return out.sort((a, b) => b.calls - a.calls).slice(0, MAX_ENTRIES);
}

/** The line the coach's brain stores, and match_knowledge hands back. */
export function bookChunk(e: BookEntry, days = BOOK_DAYS): { title: string; content: string } {
  return {
    title: `Buyers say: ${e.buyer_says}`,
    content: e.reply
      ? `When a buyer says "${e.buyer_says}" (${e.calls} of our calls in the last ${days} days), what moved buyers ` +
        `forward in our own calls: ${e.reply}`
      : `When a buyer says "${e.buyer_says}" (${e.calls} of our calls in the last ${days} days): none of our calls ` +
        "has moved past this yet. Ask your manager for the answer before the next call.",
  };
}
