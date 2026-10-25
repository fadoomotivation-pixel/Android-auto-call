// Reading a spoken site-visit answer: the pure half of coach-voice.
//
// Kept apart from the function so it can be tested without a server: the
// date words ("kal shaam"), the codes the app accepts, and the line the phone
// reads back are where a mistake becomes a wrong save.

/** The app's own visit-outcome codes (MainViewModel.assistantVisitOutcome). */
const CAME = ["booked", "thinking", "follow_up", "price", "location", "family", "finance", "competitor", "trust", "other"];
const NOT_CAME = ["rescheduled", "no_show", "cancelled", "not_reachable"];

const LOST_WORDS: Record<string, string> = {
  price: "the price", location: "the location", family: "the family said no", finance: "money or loan",
  competitor: "they went with another project", trust: "they did not trust it", other: "another reason",
};

export const SYSTEM =
  "You read what an Indian real-estate telecaller SAID out loud, in answer to one question about ONE customer's " +
  "site visit. Her words come from speech-to-text: Hindi (often in Devanagari script), Hinglish or English, " +
  "sometimes with mistakes. Work out what she meant.\n" +
  'Reply ONLY as JSON: {"came": true|false|null, "outcome": string|null, "next_at": "YYYY-MM-DD HH:MM"|null, ' +
  '"token_amount": number|null, "note": string, "clear": true|false}.\n' +
  "came: true if the customer came to the site or office. false if they did not come. null if she did not say.\n" +
  "outcome, exactly one code:\n" +
  "- They came: \"booked\" (paid a token or booked a unit), \"thinking\" (liked it or still deciding — including " +
  "'will talk to family and tell', 'will think and tell', 'will come again'), \"follow_up\" (needs another call), " +
  "or ONLY when the deal is finished and lost: \"price\" (too costly), \"location\" (did not like the location), " +
  "\"family\" (family said no), \"finance\" (no loan or money), \"competitor\" (bought somewhere else), " +
  "\"trust\" (did not trust us), \"other\".\n" +
  "- They did not come: \"rescheduled\" (a new visit day was given or they will come on another day), " +
  "\"no_show\" (did not come, no new day — including 'pata nahi' / she does not know when), \"cancelled\" (they " +
  "dropped the plan), \"not_reachable\" (she could not reach them — phone not picked up, switched off).\n" +
  "- null when you cannot tell, and null when she only said whether they came and not how it went or what " +
  "happens next: the coach then asks her that.\n" +
  "When unsure between a lost code and an alive one, choose the alive one. Never guess a booking.\n" +
  "next_at: the day and time she gave for the next call — or, for \"rescheduled\", for the new visit — in India " +
  "time, worked out from TODAY below. 'kal' = tomorrow, 'parso' = the day after tomorrow, 'subah' = 11:00, " +
  "'dopahar' = 14:00, 'shaam' = 17:00. A day with no time = 11:00. A bare hour from 1 to 8 means afternoon or " +
  "evening (3 = 15:00). null if she gave no day and no time.\n" +
  "token_amount: rupees paid, only for \"booked\" and only if she said a number. 'lakh' = 100000.\n" +
  "note: one short line in simple English of what she said about the customer, max 20 words. Never add anything " +
  "she did not say.\n" +
  "clear: false when you cannot tell what she meant.\n" +
  "If PREVIOUS is given, it is what you understood from her earlier words about this same visit, and COACH SAID " +
  "is what the phone said to her just now: a read-back ending \"Shall I save it?\", or a follow-up question. Her " +
  "new words answer it or correct it. Keep every field of PREVIOUS — came, outcome and note included — unless her " +
  "new words clearly change it, and add what she adds. A leading 'nahi', 'no' or 'galat' after a read-back means " +
  "the read-back was wrong somewhere (most often the day or time); it does NOT by itself mean the customer did " +
  "not come. When COACH SAID asked whether they will come on another day and she names no day, the outcome is " +
  "\"no_show\" — or \"not_reachable\" if she could not reach them. When it asked how the visit went and she only " +
  "says they will talk again, the outcome is \"follow_up\".";

export const IST_MS = 5.5 * 3600_000;

export function istParts(ms: number) {
  const d = new Date(ms + IST_MS);
  return { y: d.getUTCFullYear(), m: d.getUTCMonth(), day: d.getUTCDate(), h: d.getUTCHours(), min: d.getUTCMinutes(), dow: d.getUTCDay() };
}

function istDay(ms: number): string {
  return new Date(ms + IST_MS).toISOString().slice(0, 10);
}

/** "2026-10-27 15:00" (IST) → epoch ms, kept inside working hours and the
 *  next four months. A time the model got wrong is better moved than kept. */
export function parseNextAt(s: unknown, now = Date.now()): number | null {
  const m = String(s ?? "").match(/^(\d{4})-(\d{2})-(\d{2})[ T](\d{1,2}):(\d{2})/);
  if (!m) return null;
  let h = Number(m[4]);
  const min = Number(m[5]);
  if (h >= 1 && h <= 8) h += 12;
  if (h < 9 || h > 20) h = 11;
  const ms = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]), h, min) - IST_MS;
  if (!Number.isFinite(ms) || ms < now - 10 * 60_000 || ms > now + 120 * 86400_000) return null;
  return ms;
}

/** "today at 4 PM" · "tomorrow at 11 AM" · "on Tuesday at 11 AM" · "on 3 Nov at 11 AM". */
export function whenText(ms: number | null, now = Date.now()): string {
  if (ms === null) return "tomorrow at 11 AM";
  const p = istParts(ms);
  const hour12 = p.h % 12 === 0 ? 12 : p.h % 12;
  const time = `${hour12}${p.min ? `:${String(p.min).padStart(2, "0")}` : ""} ${p.h < 12 ? "AM" : "PM"}`;
  const days = Math.round((Date.parse(`${istDay(ms)}T00:00:00Z`) - Date.parse(`${istDay(now)}T00:00:00Z`)) / 86400_000);
  if (days === 0) return `today at ${time}`;
  if (days === 1) return `tomorrow at ${time}`;
  const weekday = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"][p.dow];
  if (days > 1 && days < 7) return `on ${weekday} at ${time}`;
  const month = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"][p.m];
  return `on ${p.day} ${month} at ${time}`;
}

export type Understood = {
  came: boolean | null;
  outcome: string | null;
  next_at: string | null;
  token_amount: number | null;
  note: string;
  clear: boolean;
};

/** The model's answer, made safe: codes from the list, came and outcome
 *  agreeing, a date inside working hours, money only on a booking. */
export function normalize(
  raw: Record<string, unknown>,
  now = Date.now(),
  previous: Record<string, unknown> | null = null,
): Understood {
  let outcome = typeof raw.outcome === "string" ? raw.outcome.trim() : null;
  if (outcome && !CAME.includes(outcome) && !NOT_CAME.includes(outcome)) outcome = null;
  let came: boolean | null = raw.came === true ? true : raw.came === false ? false : null;
  if (outcome && came === null) came = CAME.includes(outcome);
  // What she said a turn ago stays said. "Pata nahi, phone nahi utha rahe",
  // answering "will they come another day?", never mentions whether they
  // came, and the model read that as not knowing.
  if (came === null && typeof previous?.came === "boolean") came = previous.came;
  // They came but the code says they did not (or the reverse): not something
  // to save on a guess.
  if (outcome && came !== null && CAME.includes(outcome) !== came) outcome = null;
  const nextMs = parseNextAt(raw.next_at, now);
  const token = Number(raw.token_amount);
  const note = (String(raw.note ?? "").replace(/\s+/g, " ").trim() || String(previous?.note ?? "").trim()).slice(0, 160);
  const clear = raw.clear !== false && outcome !== null;
  return {
    came,
    outcome,
    next_at: nextMs === null ? null : new Date(nextMs).toISOString(),
    token_amount: outcome === "booked" && Number.isFinite(token) && token > 0 ? Math.round(token) : null,
    note,
    clear,
  };
}

/**
 * What the phone reads back. Built from the fields, never written by the model.
 *
 * `needs` tells the phone what to do with her next words: null — the line
 * ends "Shall I save it?", so listen for yes or a correction; "outcome" or
 * "date" — half an answer, so ask the missing half and keep what was heard;
 * "again" — nothing usable, start the question over.
 */
export function sayBack(name: string, u: Understood, now = Date.now()): { say: string; needs: string | null } {
  const who = name.trim() || "the customer";
  // The start of a sentence, read aloud and shown: "The customer came", not "the".
  const Who = who.charAt(0).toUpperCase() + who.slice(1);
  if (!u.clear || !u.outcome) {
    // "Haan, aaye the" is half an answer, not a wrong one. Asking her to
    // start again would throw away the half she gave.
    if (u.came === true) {
      return { say: `${Who} came. How did it go? Did they book, are they still thinking, or did it not work out?`, needs: "outcome" };
    }
    if (u.came === false) {
      return { say: `${Who} did not come. Will they come on another day? Tell me the day.`, needs: "outcome" };
    }
    return {
      say: `Sorry, I did not get that. Did ${who} come for the site visit? Say yes or no, and what happens next.`,
      needs: "again",
    };
  }
  const when = whenText(u.next_at ? Date.parse(u.next_at) : null, now);
  const tail = "Shall I save it?";
  switch (u.outcome) {
    case "booked":
      return { say: `${Who} came and booked${u.token_amount ? `, ${u.token_amount} rupees` : ""}. ${tail}`, needs: null };
    case "thinking":
      return { say: `${Who} came and is still thinking. I will book the next call ${when}. ${tail}`, needs: null };
    case "follow_up":
      return { say: `${Who} came. I will book the next call ${when}. ${tail}`, needs: null };
    case "rescheduled":
      if (!u.next_at) return { say: `${Who} did not come. When is the new visit?`, needs: "date" };
      return { say: `${Who} did not come. The new visit is ${when}. ${tail}`, needs: null };
    case "no_show":
      return { say: `${Who} did not come. I will book a call ${when}. ${tail}`, needs: null };
    case "cancelled":
      return { say: `${Who} cancelled the visit. I will book a call ${when}. ${tail}`, needs: null };
    case "not_reachable":
      return { say: `You could not reach ${who}. I will book a call ${when}. ${tail}`, needs: null };
    default:
      return {
        say: `${Who} came, but it did not work out because of ${LOST_WORDS[u.outcome] ?? "another reason"}. ` +
          `I will close this lead. ${tail}`,
        needs: null,
      };
  }
}
