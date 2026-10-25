/**
 * The voice coach's reading, tested against the source that ships.
 *
 * coach-voice turns what a telecaller SAID about a site visit into the same
 * answer the visit card's buttons give, and the phone reads one line back
 * before anything is saved. The model only guesses; these functions decide
 * what is kept, so a mistake here is the line she hears and says "yes" to:
 * a call booked at 3 AM, a booking she never mentioned, "did not come" on a
 * customer who came.
 *
 * Imports the real module, so it needs Node's type stripping (22.6+):
 *
 *   node --experimental-strip-types supabase/tests/coachvoice.test.mts
 */
import assert from "node:assert/strict";
import { normalize, parseNextAt, sayBack, whenText } from "../functions/_shared/coachvoice.ts";

// Sunday 25 Oct 2026, 00:10 in India.
const now = Date.parse("2026-10-24T18:40:00Z");
const iso = (ms: number | null) => (ms === null ? null : new Date(ms).toISOString());

// Times: India time in, inside working hours, never in the past.
assert.equal(iso(parseNextAt("2026-10-27 16:00", now)), "2026-10-27T10:30:00.000Z");
assert.equal(iso(parseNextAt("2026-10-27 3:00", now)), "2026-10-27T09:30:00.000Z", "a bare 3 is 3 PM");
assert.equal(iso(parseNextAt("2026-10-27 22:00", now)), "2026-10-27T05:30:00.000Z", "night becomes 11 AM");
assert.equal(parseNextAt("2026-10-20 11:00", now), null, "the past is not a next call");
assert.equal(parseNextAt("2027-06-01 11:00", now), null, "more than four months out");
assert.equal(parseNextAt("kal", now), null);
assert.equal(parseNextAt(null, now), null);

// The words she hears.
assert.equal(whenText(null, now), "tomorrow at 11 AM");
assert.equal(whenText(Date.parse("2026-10-25T11:30:00Z"), now), "today at 5 PM");
assert.equal(whenText(Date.parse("2026-10-26T05:30:00Z"), now), "tomorrow at 11 AM");
assert.equal(whenText(Date.parse("2026-10-26T06:30:00Z"), now), "tomorrow at 12 PM");
assert.equal(whenText(Date.parse("2026-10-27T11:00:00Z"), now), "on Tuesday at 4:30 PM");
assert.equal(whenText(Date.parse("2026-11-03T05:30:00Z"), now), "on 3 Nov at 11 AM");

// came and outcome must agree, codes come from the list, money only on a booking.
assert.equal(normalize({ came: false, outcome: "thinking" }, now).outcome, null);
assert.equal(normalize({ came: true, outcome: "no_show" }, now).outcome, null);
assert.equal(normalize({ outcome: "rescheduled" }, now).came, false);
assert.equal(normalize({ outcome: "booked", token_amount: 51000 }, now).token_amount, 51000);
assert.equal(normalize({ outcome: "thinking", token_amount: 51000 }, now).token_amount, null);
assert.equal(normalize({ outcome: "made_up" }, now).outcome, null);
assert.equal(normalize({ outcome: "thinking", clear: false }, now).clear, false);
assert.equal(normalize({ came: true, outcome: null }, now).clear, false);

// What she said a turn ago stays said; newer words win.
assert.equal(normalize({ came: null, outcome: "not_reachable" }, now, { came: false }).came, false);
assert.equal(normalize({ came: null, outcome: null }, now, { came: false }).came, false);
assert.equal(normalize({ came: null, outcome: "thinking" }, now, { came: false }).came, true);
assert.equal(normalize({ note: "" }, now, { note: "liked the plot" }).note, "liked the plot");
assert.equal(normalize({ note: "wants a 3BHK" }, now, { note: "liked the plot" }).note, "wants a 3BHK");

// Half an answer asks for the missing half; nothing usable starts over.
const say = (u: Record<string, unknown>, prev: Record<string, unknown> | null = null) =>
  sayBack("Amit", normalize(u, now, prev), now);
assert.equal(say({ came: true, outcome: null }).needs, "outcome");
assert.match(say({ came: true, outcome: null }).say, /^Amit came\. How did it go\?/);
assert.equal(say({ came: false, outcome: null }).needs, "outcome");
assert.equal(say({ came: null, outcome: null, clear: false }, { came: false }).needs, "outcome");
assert.equal(say({ came: null, outcome: null }).needs, "again");
assert.equal(say({ came: false, outcome: "rescheduled" }).needs, "date");

// Every full answer ends on the question she says yes to.
assert.equal(say({ outcome: "thinking" }).needs, null);
assert.equal(
  say({ outcome: "rescheduled", next_at: "2026-10-26 11:00" }).say,
  "Amit did not come. The new visit is tomorrow at 11 AM. Shall I save it?",
);
assert.equal(say({ outcome: "booked", token_amount: 51000 }).say, "Amit came and booked, 51000 rupees. Shall I save it?");
assert.equal(
  say({ outcome: "price" }).say,
  "Amit came, but it did not work out because of the price. I will close this lead. Shall I save it?",
);
assert.equal(
  sayBack("  ", normalize({ outcome: "no_show" }, now), now).say,
  "The customer did not come. I will book a call tomorrow at 11 AM. Shall I save it?",
);

console.log("coachvoice: every read-back check passed");
