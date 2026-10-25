/**
 * The buyer book, tested against the source that ships.
 *
 * Every line of the book goes into the coach's brain and comes back to every
 * telecaller in the company as "what moved buyers forward in our own calls".
 * So a count the model made up, or a reply taken from a call where the buyer
 * walked away, is advice the whole team follows. These checks are what keep
 * the brain to what the calls show.
 *
 *   node --experimental-strip-types supabase/tests/buyerbook.test.mts
 */
import assert from "node:assert/strict";
import {
  type BookCall, bookChunk, bookNotes, movedForward, pickCalls, slugOf, validateBook,
} from "../functions/_shared/buyerbook.ts";

const call = (i: number, d: string | null, extra: Partial<BookCall> = {}): BookCall => ({
  id: `c${i}`,
  started_at: new Date(Date.parse("2026-10-25T10:00:00Z") - i * 3600_000).toISOString(),
  duration_seconds: 180,
  summary: `Call ${i}: the buyer asked about the loan and the payment plan for the Faridabad plot.`,
  suggested_disposition: d,
  ai_actions: null,
  ...extra,
});

// What counts as the buyer taking a step.
assert.equal(movedForward(call(1, "site_visit")), "site visit fixed");
assert.equal(movedForward(call(1, "interested")), "interested");
assert.equal(movedForward(call(1, "callback", { ai_actions: { promise_at: "2026-10-28T11:00:00+05:30" } })), "next call agreed");
assert.equal(movedForward(call(1, "callback")), null, "a callback with no time is not a step");
assert.equal(movedForward(call(1, "not_interested")), null);

// C1..C6: 1,2,4 moved forward; 3,5,6 did not.
const calls = [
  call(1, "site_visit"), call(2, "interested"), call(3, "not_interested"),
  call(4, "site_visit"), call(5, "callback"), call(6, "not_interested"),
];

const book = validateBook({
  book: [
    // Real, with a reply from calls that raised it AND moved forward.
    { buyer_says: "Loan is not approved yet", calls: [1, 3, 4, 5], reply: "Tell them the 60-month plan needs no bank loan.", reply_from: [1, 4] },
    // Real worry, but the reply cites only calls that did not move: no reply.
    { buyer_says: "location is far", calls: ["C3", "C5", "C6"], reply: "Say it is near the highway.", reply_from: [3, 6] },
    // Reply cites a forward call that never raised this worry: not evidence.
    { buyer_says: "price is too high", calls: [3, 5, 6], reply: "Offer the 25% registration plan.", reply_from: [2] },
    // Two real calls is one buyer twice, not a pattern.
    { buyer_says: "family will decide", calls: [2, 3], reply: "", reply_from: [] },
    // Made-up call numbers are not calls.
    { buyer_says: "send details on WhatsApp", calls: [7, 8, 9, 1], reply: "", reply_from: [] },
    // The same worry twice is one entry.
    { buyer_says: "loan is NOT approved yet!", calls: [1, 2, 3], reply: "", reply_from: [] },
    { buyer_says: "", calls: [1, 2, 3] },
  ],
}, calls);

assert.deepEqual(book.map((e) => e.slug), ["loan-is-not-approved-yet", "location-is-far", "price-is-too-high"]);
assert.equal(book[0].calls, 4, "the count is the notes cited, counted here");
assert.equal(book[0].reply, "Tell them the 60-month plan needs no bank loan.");
assert.equal(book[0].reply_calls, 2);
assert.equal(book[1].reply, null, "a reply from calls that did not move is not what worked");
assert.equal(book[1].calls, 3, "C3-style citations are read too");
assert.equal(book[2].reply, null, "a forward call that never raised the worry proves nothing about it");
assert.equal(validateBook(null, calls).length, 0);
assert.equal(validateBook({ book: "nope" }, calls).length, 0);

// What the brain stores, and what the coach hands back.
assert.deepEqual(bookChunk(book[0]), {
  title: "Buyers say: Loan is not approved yet",
  content: 'When a buyer says "Loan is not approved yet" (4 of our calls in the last 30 days), what moved buyers ' +
    "forward in our own calls: Tell them the 60-month plan needs no bank loan.",
});
assert.match(bookChunk(book[1]).content, /none of our calls has moved past this yet/);

// The notes: numbered from 1, the forward ones marked, summaries cut short.
const notes = bookNotes([call(1, "site_visit", { ai_actions: { objections: ["loan pending", "far"] } }), call(2, "not_interested")]).split("\n");
assert.match(notes[0], /^C1 · MOVED FORWARD: site visit fixed · 3 min · Call 1: .* · buyer worries: loan pending; far$/);
assert.match(notes[1], /^C2 · did not move: not interested · 3 min · /);

// The model reads the forward calls and the worried ones first, newest first.
const many = [
  ...Array.from({ length: 60 }, (_, i) => call(i + 1, "site_visit")),
  ...Array.from({ length: 50 }, (_, i) => call(i + 100, "not_interested", { ai_actions: { objections: ["price"] } })),
  call(500, null, { summary: "short" }),
];
const picked = pickCalls(many);
assert.equal(picked.length, 80);
assert.equal(picked.filter((c) => movedForward(c)).length, 45);
assert.ok(picked.every((c, i) => i === 0 || picked[i - 1].started_at >= c.started_at), "newest first");
assert.ok(!picked.some((c) => c.id === "c500"), "a summary too short to learn from is left out");

assert.equal(slugOf("Price is too HIGH!!"), "price-is-too-high");

console.log("buyer book: all checks passed");
