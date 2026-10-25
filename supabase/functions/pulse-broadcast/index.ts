// Sends the daily pulse to the founder's WhatsApp, at the hour they chose.
//
// Two ways in:
//   • Cron (hourly, service-role bearer) — every subscriber whose send_hour_ist
//     is the hour it currently is in India, across every company.
//   • Admin "Send now" (JWT) — one subscriber, for testing. An automation you
//     cannot test until 7pm tomorrow is an automation nobody switches on.
//
// The report comes from ../_shared/pulse.ts, the same builder the Pulse page
// reads, so what lands on the phone is what the dashboard shows. Getting it
// there is ../_shared/notify.ts's problem, not this file's: this used to hold
// Meta's Graph URL, Meta's token lookup, Meta's 24-hour rule and Meta's
// template fallback inline, which meant "send the founder their report" and
// "talk to the Cloud API" were one lump of code and a second transport could
// only be added by forking it. Now it asks for the report to be sent and does
// not know, or need to know, which WhatsApp pipe carried it.
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient, type SupabaseClient } from "jsr:@supabase/supabase-js@2";
import {
  buildCompany, forReps, istDate, istHour, PULSE_FOOTER, pulseText, repText,
  repReviewText, type RepScore,
} from "../_shared/pulse.ts";
import { loadRepPlan, planTip, repPlanText } from "../_shared/repplan.ts";
import { notifyFounder } from "../_shared/notify.ts";
import {
  buildWeekReview, defaultWeekTo, markWeekReviewSent, storedWeekReview,
} from "../_shared/weekreview.ts";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-cron-secret",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
function json(o: unknown, s = 200) {
  return new Response(JSON.stringify(o), { status: s, headers: { ...cors, "Content-Type": "application/json" } });
}
const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const ANON = Deno.env.get("SUPABASE_ANON_KEY")!;
const SERVICE = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const CRON_SECRET = Deno.env.get("CRON_SECRET") ?? "";

type Sub = {
  id: string; company_id: string; label: string; phone: string;
  send_hour_ist: number; template_name: string | null;
  /** Null = the founder, who gets the whole team. Set = one telecaller, who
   *  gets their own day and nobody else's numbers. */
  salesperson_id: string | null;
  /** Founder rows only: just these telecallers. Null = the whole team. */
  include_reps: string[] | null;
};

/**
 * The exact words this recipient would receive, built from today's real data.
 *
 * Split out from the sending so that "show me the message" and "send the
 * message" cannot drift apart. A preview assembled by a second code path is a
 * preview of nothing — the moment the two disagree, the one people trust is
 * the one that is wrong.
 */
async function buildText(
  admin: SupabaseClient, sub: Sub, date: string,
): Promise<{ text: string } | { error: string }> {
  const { data: company } = await admin.from("companies").select("name").eq("id", sub.company_id).maybeSingle();
  const companyName = company?.name ?? null;

  // A telecaller gets HER plan, not the founder's report about her.
  if (sub.salesperson_id) return await repPlanFor(admin, sub, companyName, date);

  const whole = await buildCompany(admin, sub.company_id, date);
  // A founder who chose their own people gets those people, with totals that
  // add up to them (forReps). A telecaller row is narrowed below regardless.
  const pulse = !sub.salesperson_id && sub.include_reps?.length ? forReps(whole, sub.include_reps) : whole;

  // NOTHING THAT LEAVES HERE CARRIES OFF-CRM, EVER.
  //
  // The writer below omits the showOffCrm flag on purpose, and that is the
  // whole policy: a WhatsApp cannot check who is holding the phone it lands on,
  // and forwarding it is one tap. Off-CRM is the platform owner's signal for
  // telling a dead phone from a private list. It belongs on the super admin's
  // web page and nowhere else. Do not pass true here. (The telecaller's own
  // plan, above, never had the line at all.)

  // THIS SHORTCUT SKIPPED EVERY GUARD IN pulseText().
  //
  // 8 Aug: "📊 Manas property · Daily Pulse — No calls logged today." Shweta had
  // updated SIXTY-SEVEN leads that day. The test was `calls === 0 && notes === 0`
  // — it never looked at lead updates, and it never asked whether the phone was
  // reporting at all. Hers has never reported once (app_version NULL), so "no
  // calls logged" was not even a fact; it was an absence of data printed as a
  // finding, about a person, to her founder.
  //
  // pulseText() already handles all of this properly — the per-rep sync
  // warning, "call totals are INCOMPLETE", and an idle list that separates a rep
  // who did not work from a phone that is not reporting. The line below was
  // sitting in front of it and answering first.
  //
  // So the terse version now needs the day to be genuinely empty on EVERY
  // signal, and every phone to be reporting. Anything else goes through the
  // real report.
  const anythingHappened = pulse.totals.calls > 0 || pulse.totals.notes > 0 ||
    pulse.totals.visits > 0 || pulse.totals.bookings > 0 ||
    pulse.reps.some((r) => r.moves.length > 0) ||
    // Off-CRM phone time is not work, but a day containing 33 calls is not a
    // day with "No calls logged today" either. Send the real report.
    pulse.reps.some((r) => r.offCrmCalls > 0);
  const allPhonesReporting = pulse.reps.every((r) => r.callsTrusted);
  return {
    text: !anythingHappened && allPhonesReporting
      ? `📊 ${companyName ? `${companyName} · ` : ""}Daily Pulse\n${date}\n\nNo calls logged today.\n\n${PULSE_FOOTER}`
      : pulseText(pulse, companyName),
  };
}

/**
 * A telecaller's own Daily Pulse: her plan, from rep_plan() — the same lists
 * the app's Today's Plan and the web app show — with her numbers on top and
 * one tip from her own calls.
 *
 * Before noon it is the plan for today with yesterday's numbers; after, the
 * plan for tomorrow with today's. Whatever hour the founder picks reads right.
 */
async function repPlanFor(
  admin: SupabaseClient, sub: Sub, companyName: string | null, date: string,
): Promise<{ text: string } | { error: string }> {
  const { data: rep } = await admin.from("profiles").select("id, company_id, full_name")
    .eq("id", sub.salesperson_id!).maybeSingle();
  // Her own company only. A row pointing across companies is not sent at all.
  if (!rep || rep.company_id !== sub.company_id) return { error: "This telecaller is not in this company." };

  const shift = (d: string, n: number) => new Date(Date.parse(`${d}T12:00:00Z`) + n * 86400_000).toISOString().slice(0, 10);
  const morning = istHour() < 12;
  const numbersDate = morning ? shift(date, -1) : date;

  const [pulse, plan, { data: link }] = await Promise.all([
    buildCompany(admin, sub.company_id, numbersDate, { briefs: false }),
    loadRepPlan(admin, rep.id),
    admin.from("wa_rep_sessions").select("status, link_ok_at, last_seen_at")
      .eq("salesperson_id", rep.id).maybeSingle(),
  ]);
  if (!plan) {
    // rep_plan() not there yet (0236 is applied by hand) or it failed. She
    // still gets a report tonight — the old one — rather than nothing.
    const whole = await buildCompany(admin, sub.company_id, date);
    const mine = whole.reps.find((r) => r.id === rep.id);
    return mine ? { text: repText(mine, whole.date, companyName) } : { error: "No report for this telecaller today." };
  }
  // The plan says which day it is for; the words follow it.
  const planDate = plan.plan_day ?? (morning ? date : shift(date, 1));

  // Linked and answering = the worker's heartbeat (every few minutes) or a
  // message, inside two hours.
  const at = (v: unknown) => (v ? Date.parse(String(v)) || 0 : 0);
  const heard = link ? Math.max(at(link.link_ok_at), at(link.last_seen_at)) : 0;
  const waLink: "ok" | "down" | "none" = !link ? "none"
    : link.status === "connected" && Date.now() - heard < 2 * 3600_000 ? "ok" : "down";

  // The tip is a nice-to-have. The plan goes out without it.
  const tip = await planTip(admin, rep as { id: string; company_id: string; full_name: string | null }, planDate)
    .catch(() => null);

  return {
    text: repPlanText({
      name: rep.full_name ?? sub.label,
      companyName,
      planDate,
      forTomorrow: planDate !== istDate(0),
      day: pulse.reps.find((r) => r.id === rep.id) ?? null,
      dayLabel: morning ? "Yesterday" : "Today",
      plan,
      tip,
      waLink,
    }),
  };
}

async function deliver(admin: SupabaseClient, sub: Sub, date: string) {
  const built = await buildText(admin, sub, date);
  if ("error" in built) return { ok: false as const, error: built.error };
  return await notifyFounder(admin, {
    companyId: sub.company_id,
    to: sub.phone,
    body: built.text,
    kind: "pulse",
    subscriberId: sub.id,
  });
}

/**
 * @param waId Meta's message id, so a later status webhook can find this
 *   subscriber and replace an optimistic "accepted" with what really happened.
 */
async function record(
  admin: SupabaseClient, id: string, status: string, error: string | null, waId?: string | null,
) {
  await admin.from("pulse_subscribers")
    .update({
      last_sent_at: new Date().toISOString(),
      last_status: status,
      last_error: error,
      last_wa_message_id: waId ?? null,
    })
    .eq("id", id);
}

/**
 * What we are allowed to claim, in one place.
 *
 * "queued" is its own state and not a failure: the pipe was down, the message is
 * held, and the drain cron will try again within five minutes. Calling that
 * failed would have the founder chasing something that is about to arrive.
 */
function verdictOf(r: Awaited<ReturnType<typeof deliver>>): { status: string; error: string | null } {
  if (!r.ok) return { status: "failed", error: r.error ?? "unknown" };
  if (r.queued) return { status: "queued", error: r.error ?? "Waiting for WhatsApp to come back." };
  // A Baileys send that returned reached WhatsApp's server: "sent", one tick.
  // Meta only "accepted" it. Either way delivered/read arrives later — from
  // Meta's webhook, or from the worker's receipts via whatsapp-observe.
  return { status: r.via === "baileys" ? "sent" : "accepted", error: null };
}

/**
 * The telecallers' own review, on the same hourly tick as everything else.
 *
 * Deliberately NOT a second cron. There is already an engine that wakes up
 * every hour, knows the IST clock, resolves a WhatsApp provider, handles the
 * outbox and logs what it sent — and the one thing guaranteed to turn this
 * product into spam is a second scheduler that does not know what the first
 * one just sent.
 *
 * Enrolment is derived, not listed: v_rep_review_recipients is every active
 * telecaller with a phone number, in every company, gated by the platform
 * switch and the company's own veto. Nobody has to remember to add a new hire.
 */
async function sendRepReviews(admin: SupabaseClient, hour: number, date: string) {
  const { data: gate } = await admin.from("platform_automation")
    .select("rep_review_on, rep_weekly_on").maybeSingle();
  // Monday, at 10am IST, about the week that just ended.
  const isMonday = new Date(`${date}T00:00:00+05:30`).getUTCDay() === 1;
  const weekly = isMonday && hour === 10 && gate?.rep_weekly_on === true;
  if (!gate?.rep_review_on && !weekly) return { skipped: "switched off" };

  // Not `enrolled`: that column folds in the DAILY switch, so with the daily
  // review off the weekly one could never reach anybody either.
  const { data: recips } = await admin.from("v_rep_review_recipients")
    .select("salesperson_id, company_id, full_name, phone, company_name, rep_review_hour_ist, " +
            "enrolled, device_state, device_trustworthy")
    .eq("has_phone", true).eq("company_on", true);

  let sent = 0, failed = 0, quiet = 0, untrusted = 0;
  for (const r of (recips ?? []) as Array<{
    salesperson_id: string; company_id: string; full_name: string | null;
    phone: string; company_name: string | null; rep_review_hour_ist: number;
    enrolled: boolean; device_state: string; device_trustworthy: boolean;
  }>) {
    const daily = r.enrolled && gate?.rep_review_on === true && hour === r.rep_review_hour_ist;
    if (!daily && !weekly) continue;

    // The phone has to be feeding the CRM before we grade the person.
    //
    // A rep whose device stopped reporting has a day the CRM never saw, and
    // scoring that day produces the most damaging message this product can
    // send: a low mark, in writing, for work that was actually done. It nearly
    // happened — fifteen calls made, one recorded, and an honest score of 1/100
    // waiting to go out at 7pm. Silence is the right answer, and the gap is
    // Phone Health's problem rather than the rep's.
    //
    // Daily only. "Reporting in the last three hours" is a fact about right
    // now, and at 10 AM on a Monday most phones have been off since Saturday.
    // The weekly card carries no score, and it says so itself when the phone
    // stopped reporting before the week ended.
    if (!weekly && !r.device_trustworthy) { untrusted++; continue; }

    try {
      const body = weekly
        ? await weeklyBody(admin, r)
        : await dailyBody(admin, r, date);
      if (!body) { quiet++; continue; }
      const res = await notifyFounder(admin, {
        companyId: r.company_id, to: r.phone, body,
        kind: weekly ? "rep_weekly" : "rep_review",
      });
      if (res.ok) sent++; else failed++;
      if (res.ok && weekly) await markWeekReviewSent(admin, r.salesperson_id, defaultWeekTo());
    } catch (_) {
      // One rep's broken number must never stop the rest of the floor's.
      failed++;
    }
  }
  return { sent, failed, quiet, untrusted, mode: weekly ? "weekly" : "daily" };
}

async function dailyBody(
  admin: SupabaseClient,
  r: { salesperson_id: string; full_name: string | null; company_name: string | null },
  date: string,
): Promise<string | null> {
  const { data } = await admin.rpc("rep_day_score", {
    p_salesperson: r.salesperson_id, p_date: date,
  });
  const s = data as RepScore | null;
  if (!s) return null;
  return repReviewText(s, r.full_name ?? "there", r.company_name);
}

/**
 * The Monday report card: the one rep-week-review built early this morning,
 * feedback from their recorded calls included. A card that was not built in
 * time still goes out with the numbers — the AI is never what makes the
 * message late, and it is never called from inside this loop.
 *
 * @param coach  true from the Automation Center's Preview / Send: one rep, so
 *   building the full card on the spot is fine, and it is kept, so the rep
 *   later receives exactly what was previewed.
 */
async function weeklyBody(
  admin: SupabaseClient,
  r: { salesperson_id: string; company_id: string; full_name: string | null; company_name: string | null },
  coach = false,
): Promise<string | null> {
  const weekTo = defaultWeekTo();
  const kept = await storedWeekReview(admin, r.salesperson_id, weekTo);
  if (kept) return kept.text;
  const b = await buildWeekReview(admin, r, { coach, store: coach, weekTo });
  return b.text;
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  const admin = createClient(SUPABASE_URL, SERVICE);
  const body = await req.json().catch(() => ({}));

  const cronHeader = req.headers.get("x-cron-secret") ?? "";
  const bearer = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  const isCron = (CRON_SECRET && cronHeader === CRON_SECRET) || (!!bearer && bearer === SERVICE);

  // ---- Scheduled run: everyone due this hour, every company ----
  if (isCron) {
    const hour = typeof body?.hour === "number" ? body.hour : istHour();
    const date = typeof body?.date === "string" ? body.date : istDate(0);
    const { data: subs } = await admin.from("pulse_subscribers")
      .select("id, company_id, label, phone, send_hour_ist, template_name, salesperson_id, include_reps")
      .eq("active", true).eq("send_hour_ist", hour);

    let sent = 0, failed = 0, queued = 0;
    for (const s of (subs ?? []) as Sub[]) {
      try {
        const r = await deliver(admin, s, date);
        const v = verdictOf(r);
        if (v.status === "failed") failed++;
        else if (v.status === "queued") queued++;
        else sent++;
        await record(admin, s.id, v.status, v.error, r.ok ? r.wamid : null);
      } catch (e) {
        // One company's broken WhatsApp must never stop the other companies'
        // reports going out.
        failed++;
        await record(admin, s.id, "failed", String(e).slice(0, 500));
      }
    }
    const reviews = await sendRepReviews(admin, hour, date);
    return json({ ok: true, hour, date, considered: subs?.length ?? 0, sent, queued, failed, reviews });
  }

  // ---- Admin "Send now" ----
  const auth = req.headers.get("Authorization") ?? "";
  const u = createClient(SUPABASE_URL, ANON, { global: { headers: { Authorization: auth } } });
  const { data: ud } = await u.auth.getUser();
  if (!ud?.user) return json({ ok: false, error: "Unauthorized" }, 401);

  const [{ data: me }, { data: pa }] = await Promise.all([
    admin.from("profiles").select("role, company_id").eq("id", ud.user.id).maybeSingle(),
    admin.from("platform_admins").select("user_id").eq("user_id", ud.user.id).maybeSingle(),
  ]);
  const isSuper = !!pa;
  if (me?.role !== "admin" && !isSuper) return json({ ok: false, error: "Admins only" }, 403);

  const date = typeof body?.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(body.date) ? body.date : istDate(0);

  // ---- A telecaller's own review, previewed or sent on demand ----
  if (body?.rep_review) {
    const repId = String(body.rep_review.salesperson_id ?? "");
    const { data: rec } = await admin.from("v_rep_review_recipients")
      .select("salesperson_id, company_id, full_name, phone, company_name, has_phone")
      .eq("salesperson_id", repId).maybeSingle();
    if (!rec) return json({ ok: false, error: "Not a telecaller, or not active." }, 404);
    if (!isSuper && rec.company_id !== me?.company_id) {
      return json({ ok: false, error: "Not your company." }, 403);
    }
    const text = body.rep_review.weekly
      ? await weeklyBody(admin, rec as never, true)
      : await dailyBody(admin, rec as never, date);
    if (!text) {
      return json({ ok: true, preview: null, note: "Nothing to review for this rep on this day." });
    }
    if (body.rep_review.preview) return json({ ok: true, preview: text, to: rec.phone });
    if (!rec.has_phone) {
      return json({
        ok: false,
        error: "This telecaller has no phone number on their profile, so there is nowhere to send it. " +
          "Add it on the Salespeople page.",
      });
    }
    const res = await notifyFounder(admin, {
      companyId: rec.company_id as string, to: rec.phone as string, body: text,
      kind: body.rep_review.weekly ? "rep_weekly" : "rep_review",
    });
    if (res.ok && body.rep_review.weekly) await markWeekReviewSent(admin, rec.salesperson_id as string, defaultWeekTo());
    return json(res);
  }

  // ---- A telecaller's own plan, before she gets it ----
  //
  // Whether she gets it is the admin's call, telecaller by telecaller (Daily
  // Pulse → Telecallers' own daily plan), and that call wants the message on
  // screen first. Built by the same repPlanFor() the evening send uses and
  // sent nowhere, so it works before she has a recipient row.
  if (body?.rep_plan) {
    const repId = String(body.rep_plan.salesperson_id ?? "");
    const { data: rep } = await admin.from("profiles").select("id, company_id, full_name, role")
      .eq("id", repId).maybeSingle();
    if (!rep || rep.role !== "salesperson") return json({ ok: false, error: "Not a telecaller." }, 404);
    if (!isSuper && rep.company_id !== me?.company_id) return json({ ok: false, error: "Not your company." }, 403);
    const built = await buildText(admin, {
      id: "", company_id: rep.company_id, label: rep.full_name ?? "Telecaller", phone: "",
      send_hour_ist: 19, template_name: null, salesperson_id: rep.id, include_reps: null,
    }, date);
    return "error" in built ? json({ ok: false, error: built.error }) : json({ ok: true, preview: built.text });
  }

  const { data: sub } = await admin.from("pulse_subscribers")
    .select("id, company_id, label, phone, send_hour_ist, template_name, salesperson_id, include_reps")
    .eq("id", body?.subscriber_id ?? "").maybeSingle();
  if (!sub) return json({ ok: false, error: "No such recipient." }, 404);
  // A company admin can only test their own company's recipient. Without this,
  // knowing a uuid would be enough to push another tenant's numbers to a phone.
  if (!isSuper && sub.company_id !== me?.company_id) return json({ ok: false, error: "Not your company." }, 403);


  // ---- Preview: today's real report, delivered nowhere ----
  //
  // The difference between this and Send now is the whole point. Sending to
  // check the wording means the founder's phone buzzes every time somebody
  // adjusts a line, and the recipient's last_sent_at stops meaning "the report
  // went out today". Preview touches neither.
  if (body?.preview) {
    const built = await buildText(admin, sub as Sub, date);
    return "error" in built
      ? json({ ok: false, error: built.error })
      : json({ ok: true, preview: built.text, to: sub.phone, label: sub.label });
  }

  try {
    const r = await deliver(admin, sub as Sub, date);
    const v = verdictOf(r);
    await record(admin, sub.id, v.status, v.error, r.ok ? r.wamid : null);
    return json(r);
  } catch (e) {
    await record(admin, sub.id, "failed", String(e).slice(0, 500));
    return json({ ok: false, error: String(e) });
  }
});
