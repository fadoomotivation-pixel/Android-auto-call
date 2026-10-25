"use client";

import { useCallback, useEffect, useState } from "react";
import { createClient } from "@/lib/supabase/client";
import { ist } from "@/lib/dashboard/format";
import { prettyNumber } from "../whatsapp/SendingNumbers";

/**
 * "Put the founder's number in and the report goes out at 7 every evening."
 *
 * This card is per company, and deliberately so: a subscriber belongs to ONE
 * company and only ever receives that company's pulse. For the super admin the
 * card appears under each company on the page, so setting one up for a customer
 * is the same three fields as setting one up for their own team — no separate
 * screen, no cross-company list to pick the wrong row out of.
 *
 * "Send now" exists because an automation you cannot test until 7pm tomorrow is
 * an automation nobody switches on. It sends the real report to the real number
 * through the real path, so a success here means tonight will work.
 */

type Sub = {
  id: string;
  company_id: string;
  label: string;
  phone: string;
  send_hour_ist: number;
  /** Null = the founder, who gets the whole team's roll-up. Set = one
   *  telecaller, who gets their own day and nobody else's numbers. */
  salesperson_id: string | null;
  /** Founder rows only: just these telecallers. Null = the whole team. */
  include_reps: string[] | null;
  active: boolean;
  template_name: string | null;
  last_sent_at: string | null;
  last_status: string | null;
  last_error: string | null;
};

/** Digits only, and India's country code added for a bare 10-digit number. */
function normalise(raw: string): string {
  const d = (raw ?? "").replace(/\D/g, "");
  return d.length === 10 ? `91${d}` : d;
}

/**
 * What we are actually allowed to claim.
 *
 * A 200 from Meta means "accepted" — it has taken the message and given it an
 * id, nothing more. Whether it may be handed over is decided afterwards and
 * announced only in a status webhook, so "delivered" and "read" are the only
 * two words here that prove a phone buzzed. Everything else is a stage, and
 * showing it as one is the difference between a founder who knows to go and
 * fix something and a founder who trusts a tick and never gets the report.
 */
/** How long a phone that is on takes to say "delivered". Past this, a bare
 *  "sent" means their phone has not got it — or got it and cannot open it. */
const DELIVERY_GRACE_MS = 10 * 60_000;

function notDelivered(status: string | null, sentAt: string | null): boolean {
  return status === "sent" && !!sentAt && Date.now() - new Date(sentAt).getTime() > DELIVERY_GRACE_MS;
}

function verdict(status: string | null, sentAt: string | null): { label: string; color: string; hint: string } {
  switch (status) {
    case "read":
      return { label: "✓✓ Read", color: "var(--good)", hint: "They opened it." };
    case "delivered":
      return { label: "✓✓ Delivered", color: "var(--good)", hint: "It reached their phone." };
    // One tick, as on a phone. It used to be green and say "Sent by WhatsApp",
    // and a report that never opened on the founder's phone read as a success.
    case "sent":
      return notDelivered(status, sentAt)
        ? { label: "✓ Sent · not delivered", color: "var(--warn)", hint: "WhatsApp has it, but their phone has not confirmed it." }
        : { label: "✓ Sent", color: "var(--muted)", hint: "Waiting for their phone to confirm." };
    case "accepted":
      return { label: "· Handed to WhatsApp", color: "var(--warn)", hint: "Meta accepted it. Delivery is not confirmed." };
    // Not a failure, and shown as its own thing so nobody chases a report that
    // is about to arrive on its own. The drain cron runs every five minutes.
    case "queued":
      return { label: "⏳ Waiting to send", color: "var(--accent)", hint: "WhatsApp was down. It is held and retried automatically." };
    case "failed":
      return { label: "✗ Failed", color: "var(--bad)", hint: "WhatsApp refused to deliver it." };
    default:
      return { label: "· Last try", color: "var(--muted)", hint: "No result recorded." };
  }
}

function hourLabel(h: number): string {
  const ampm = h < 12 ? "AM" : "PM";
  const twelve = h % 12 === 0 ? 12 : h % 12;
  return `${twelve}:00 ${ampm}`;
}

const box: React.CSSProperties = {
  padding: "6px 10px", borderRadius: 8, border: "1px solid var(--border-strong)",
  background: "var(--panel)", color: "var(--text)", fontSize: "var(--text-footnote)",
};

type Rep = { id: string; full_name: string | null; phone: string | null };

export function AutoSend({ companyId, companyName }: { companyId: string; companyName?: string | null }) {
  const supabase = createClient();
  const [subs, setSubs] = useState<Sub[]>([]);
  const [known, setKnown] = useState(false);
  const [open, setOpen] = useState(false);
  const [phone, setPhone] = useState("");
  const [label, setLabel] = useState("Founder");
  const [reps, setReps] = useState<Rep[]>([]);
  // Each telecaller's linked WhatsApp number, to fill in her own plan's number.
  const [waNumbers, setWaNumbers] = useState<Record<string, string>>({});
  const [hour, setHour] = useState(19);
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<string | null>(null);
  const [sendingId, setSendingId] = useState<string | null>(null);
  // Which number these reports actually leave from, asked live (the same
  // route the sender takes), so nobody has to go to the WhatsApp page to find out.
  const [from, setFrom] = useState<{ number: string | null; how: string; ok: boolean } | null>(null);
  // The founder row whose telecaller list is open for editing.
  const [picking, setPicking] = useState<string | null>(null);
  const [picked, setPicked] = useState<Set<string>>(new Set());

  const load = useCallback(async () => {
    const [{ data, error }, { data: rs, error: rsErr }, { data: links }] = await Promise.all([
      supabase.from("pulse_subscribers").select("*").eq("company_id", companyId).order("created_at"),
      supabase.from("profiles").select("id, full_name, phone")
        .eq("company_id", companyId).eq("role", "salesperson").order("full_name"),
      supabase.from("wa_rep_sessions").select("salesperson_id, wa_number").eq("company_id", companyId),
    ]);
    if (error || rsErr) {
      setMsg(error?.message || rsErr?.message || "Could not load who gets this report.");
      setKnown(true);
      return;
    }
    setSubs((data ?? []) as Sub[]);
    setReps((rs ?? []) as Rep[]);
    setWaNumbers(Object.fromEntries(
      ((links ?? []) as { salesperson_id: string; wa_number: string | null }[])
        .filter((l) => !!l.wa_number).map((l) => [l.salesperson_id, l.wa_number as string]),
    ));
    setKnown(true);
  }, [supabase, companyId]);

  useEffect(() => { void load(); }, [load]);

  useEffect(() => {
    void (async () => {
      const { data, error } = await supabase.functions.invoke<{
        ok: boolean; reason?: string;
        route?: { provider: string; via: string; lender: string | null; connected: boolean; number: string | null } | null;
      }>("notify-provider", { body: { action: "route", company_id: companyId } });
      const r = data?.route;
      if (error || !r) { setFrom({ number: null, how: data?.reason ?? "No WhatsApp number can send this yet.", ok: false }); return; }
      setFrom({
        number: prettyNumber(r.number),
        how: r.via.startsWith("platform") ? `shared platform number${r.lender ? ` (set on ${r.lender})` : ""}` : "this company's own number",
        ok: r.connected,
      });
    })();
  }, [supabase, companyId]);

  // Founders and partners here; each telecaller's own plan has its own list
  // below, one switch per person.
  const founders = subs.filter((s) => !s.salesperson_id);

  /** Open the add form already named for the next founder ("Founder 2", …). */
  function startAdd() {
    setLabel(founders.length === 0 ? "Founder" : `Founder ${founders.length + 1}`);
    setPhone(""); setMsg(null); setOpen(true);
  }

  function openPicker(s: Sub) {
    setPicking(s.id);
    setPicked(new Set(s.include_reps ?? reps.map((r) => r.id)));
  }

  async function savePicker(s: Sub) {
    if (picked.size === 0) { setMsg("Pick at least one telecaller, or tick All."); return; }
    const all = reps.every((r) => picked.has(r.id));
    await patch(s.id, { include_reps: all ? null : [...picked] });
    setPicking(null);
  }

  async function add() {
    const p = normalise(phone);
    if (p.length < 11) { setMsg("Enter a WhatsApp number with country code — e.g. 919876543210."); return; }
    setBusy(true); setMsg(null);
    // Same number twice is an update, not a second daily message to one phone.
    const { error } = await supabase.from("pulse_subscribers")
      .upsert({
        company_id: companyId, phone: p,
        label: label.trim() || "Founder",
        salesperson_id: null,
        send_hour_ist: hour, active: true,
      }, { onConflict: "company_id,phone,salesperson_id" });
    setBusy(false);
    if (error) { setMsg(error.message); return; }
    setPhone(""); setOpen(false);
    void load();
  }

  async function patch(id: string, changes: Partial<Sub>) {
    await supabase.from("pulse_subscribers").update(changes).eq("id", id);
    void load();
  }

  async function remove(id: string) {
    await supabase.from("pulse_subscribers").delete().eq("id", id);
    void load();
  }

  async function sendNow(s: Sub) {
    setSendingId(s.id); setMsg(null);
    const { data, error } = await supabase.functions.invoke<{ ok: boolean; error?: string; via?: string; parts?: number; borrowed_number?: boolean }>(
      "pulse-broadcast", { body: { subscriber_id: s.id } },
    );
    setSendingId(null);
    if (error || !data?.ok) setMsg(data?.error || error?.message || "Couldn't send.");
    // Not "Sent to" — we only know WhatsApp accepted it. Saying more than that
    // is what made tonight's silent failure look like a success.
    else setMsg(`Handed to WhatsApp for ${s.phone}${(data.parts ?? 1) > 1 ? ` in ${data.parts} messages` : ""}` +
      `${data.via === "template" ? " (as a template — the 24-hour window was closed)" : ""}` +
      `${data.borrowed_number ? " · from the platform number" : ""}. ` +
      `Check the phone — if nothing arrives, WhatsApp refused it and the reason will show here shortly.`);
    void load();
  }

  return (
    <div className="card" style={{ marginBottom: 14 }}>
      <div className="toolbar">
        <strong style={{ color: "var(--text)", fontSize: "var(--text-subheadline)" }}>Send this to WhatsApp automatically</strong>
        <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)" }}>
          {!known
            ? "Checking who gets this report. Not an empty list."
            : founders.length === 0
            ? "Add the founder's number. They get the whole team's day, on its own, every evening."
            : `${founders.filter((s) => s.active).length} number${founders.filter((s) => s.active).length === 1 ? "" : "s"} getting ${companyName ? `${companyName}'s` : "this"} report daily.`}
        </span>
        <span style={{ marginLeft: "auto", display: "flex", gap: 10 }}>
          {open
            ? <button className="link" onClick={() => setOpen(false)}>Cancel</button>
            : <button className="link" onClick={startAdd}>+ Founder</button>}
        </span>
      </div>

      {/* Which number this goes out from, in the place the report is set up. */}
      {from && (
        <div style={{ marginTop: 6, fontSize: "var(--text-caption1)", color: from.ok ? "var(--muted)" : "var(--bad)" }}>
          {from.number
            ? <>Sends from <strong style={{ color: "var(--text)" }}>{from.number}</strong> · {from.how}{from.ok ? "" : " · not connected"}</>
            : from.how}
          {" "}<a href="/dashboard/whatsapp" style={{ color: "var(--accent)" }}>Change</a>
        </div>
      )}

      {open && (
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginTop: 12, alignItems: "center" }}>
          <input value={label} onChange={(e) => setLabel(e.target.value)} placeholder="Founder" style={{ ...box, width: 110 }} />
          <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="9876543210" inputMode="tel" style={{ ...box, width: 170 }} />
          <select value={hour} onChange={(e) => setHour(Number(e.target.value))} style={box}>
            {Array.from({ length: 24 }, (_, h) => <option key={h} value={h}>{hourLabel(h)}</option>)}
          </select>
          <button className="primary" onClick={add} disabled={busy} style={{ background: "#25D366", color: "#032b17" }}>
            {busy ? "Saving…" : "Save"}
          </button>
          <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)" }}>
            Indian numbers: 10 digits is enough, 91 is added for you.
            Add as many founders or partners as you like. Each gets it on their own WhatsApp, and can pick their own telecallers after saving.
          </span>
        </div>
      )}

      {founders.map((s) => (
        <div key={s.id} style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginTop: 10, paddingTop: 10, borderTop: "1px solid var(--border)" }}>
          <span style={{ fontSize: "var(--text-footnote)", color: "var(--text)" }}>
            <strong>{s.label}</strong> · {s.phone}
            <span style={{ color: "var(--muted)", fontSize: "var(--text-caption1)" }}>
              {" "}· {s.include_reps?.length
                ? `${s.include_reps.length} telecaller${s.include_reps.length === 1 ? "" : "s"}: ${
                    s.include_reps.map((id) => reps.find((r) => r.id === id)?.full_name ?? "removed").join(", ")}`
                : "whole team"}
            </span>
          </span>
          {reps.length > 0 && picking !== s.id && (
            <button className="link" onClick={() => openPicker(s)} style={{ fontSize: "var(--text-caption1)" }}>
              Choose telecallers
            </button>
          )}
          <select value={s.send_hour_ist} onChange={(e) => patch(s.id, { send_hour_ist: Number(e.target.value) })} style={box}>
            {Array.from({ length: 24 }, (_, h) => <option key={h} value={h}>{hourLabel(h)}</option>)}
          </select>
          <label style={{ fontSize: "var(--text-caption1)", color: "var(--muted)", display: "flex", alignItems: "center", gap: 5 }}>
            <input type="checkbox" checked={s.active} onChange={(e) => patch(s.id, { active: e.target.checked })} />
            On
          </label>
          <button onClick={() => sendNow(s)} disabled={sendingId === s.id}
            style={{ fontSize: "var(--text-caption1)", padding: "5px 12px", borderRadius: 8, border: "none", background: "#25D366", color: "#032b17", fontWeight: "var(--weight-semibold)", cursor: "pointer" }}>
            {sendingId === s.id ? "Sending…" : "Send now"}
          </button>
          <button onClick={() => remove(s.id)}
            style={{ fontSize: "var(--text-caption1)", padding: "5px 10px", borderRadius: 8, border: "1px solid var(--border-strong)", background: "transparent", color: "var(--muted)", cursor: "pointer" }}>
            Remove
          </button>
          {picking === s.id && (
            <div style={{ flexBasis: "100%", display: "flex", flexWrap: "wrap", gap: 12, alignItems: "center", padding: "8px 0" }}>
              <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)" }}>Whose day goes in {s.label}&apos;s report:</span>
              <label style={{ fontSize: "var(--text-footnote)", display: "flex", gap: 5, alignItems: "center" }}>
                <input type="checkbox" checked={reps.every((r) => picked.has(r.id))}
                  onChange={(e) => setPicked(new Set(e.target.checked ? reps.map((r) => r.id) : []))} />
                All
              </label>
              {reps.map((r) => (
                <label key={r.id} style={{ fontSize: "var(--text-footnote)", display: "flex", gap: 5, alignItems: "center" }}>
                  <input type="checkbox" checked={picked.has(r.id)} onChange={(e) => {
                    const next = new Set(picked);
                    if (e.target.checked) next.add(r.id); else next.delete(r.id);
                    setPicked(next);
                  }} />
                  {r.full_name || "Telecaller"}
                </label>
              ))}
              <button className="primary" onClick={() => void savePicker(s)}>Save</button>
              <button className="link" onClick={() => setPicking(null)}>Cancel</button>
              <span style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--muted)" }}>
                Totals in the report add up only these people. Company-wide parts (what is stopping deals, promises) stay for the whole company.
              </span>
            </div>
          )}
          {s.last_sent_at && (() => {
            const v = verdict(s.last_status, s.last_sent_at);
            return (
              <span style={{ fontSize: "var(--text-caption1)", color: v.color }} title={v.hint}>
                {v.label}{" "}
                {ist(s.last_sent_at)}
              </span>
            );
          })()}
          {/* "Handed to WhatsApp" is not "arrived", and saying so is the whole
              point. A green tick over a report that never reached the phone is
              worse than no tick — the founder stops checking, and nobody finds
              out for a week. This line stays amber until WhatsApp itself says
              delivered. */}
          {s.last_status === "accepted" && (
            <div style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--warn)", lineHeight: 1.5 }}>
              WhatsApp took this message but hasn&apos;t confirmed it reached the phone. If it didn&apos;t
              arrive, it&apos;s almost always the 24-hour rule: ask them to send any message to your
              WhatsApp business number, then press Send now again.
            </div>
          )}
          {/* The failure is almost always WhatsApp's 24-hour rule, and the fix
              is a specific thing the owner has to go and do. Printing it here,
              next to the number it happened to, is the difference between a
              feature they fix and one they quietly give up on. */}
          {/* The bubble on the SENDING phone is that phone's own copy. Whether
              the founder got it is this line, from their phone's receipt. */}
          {notDelivered(s.last_status, s.last_sent_at) && (
            <div style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--warn)", lineHeight: 1.5 }}>
              Their phone hasn&apos;t confirmed this report yet. It may be switched off or offline. Ask them
              if it came. If not, press Send now. This changes to ✓✓ Delivered the moment their phone says so.
            </div>
          )}
          {s.last_status === "queued" && (
            <div style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--accent)", lineHeight: 1.5 }}>
              WhatsApp wasn&apos;t reachable, so this report is being held and retried every few minutes.
              {s.last_error ? ` (${s.last_error})` : ""}
            </div>
          )}
          {s.last_status === "failed" && s.last_error && (
            <div style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--bad)", background: "rgba(239,68,68,0.08)", border: "1px solid rgba(239,68,68,0.25)", borderRadius: 8, padding: "8px 10px", lineHeight: 1.5 }}>
              {s.last_error}
            </div>
          )}
        </div>
      ))}

      {msg && <div style={{ marginTop: 10, fontSize: "var(--text-caption1)", color: msg.startsWith("Handed") ? "var(--warn)" : "var(--bad)" }}>{msg}</div>}

      {known && (reps.length > 0 || subs.some((s) => !!s.salesperson_id)) && (
        <RepPlans
          companyId={companyId} reps={reps} waNumbers={waNumbers}
          rows={subs.filter((s) => !!s.salesperson_id)}
          sendingId={sendingId} onSendNow={(s) => void sendNow(s)} onChanged={() => void load()}
        />
      )}
    </div>
  );
}

/**
 * TELECALLERS' OWN DAILY PLAN: ONE SWITCH PER PERSON.
 *
 * The founder: "admin apne hisab se on krega". The admin decides, telecaller
 * by telecaller, and whoever is hired later appears here by herself, Off.
 * There is no company-wide switch on purpose: a WhatsApp landing on someone's
 * phone every evening is a decision about that person.
 *
 * Off keeps her row, and its delivery history; it never deletes it. Her number
 * fills itself in from her profile or her linked WhatsApp when one is known,
 * and Preview builds tonight's real plan without sending anything.
 */
function RepPlans({ companyId, reps, waNumbers, rows, sendingId, onSendNow, onChanged }: {
  companyId: string;
  reps: Rep[];
  waNumbers: Record<string, string>;
  /** Every telecaller row of this company, on or off. */
  rows: Sub[];
  sendingId: string | null;
  onSendNow: (s: Sub) => void;
  onChanged: () => void;
}) {
  const supabase = createClient();
  // What the admin has typed or picked and not saved yet, per telecaller.
  const [draft, setDraft] = useState<Record<string, { phone: string; hour: number }>>({});
  const [busyId, setBusyId] = useState<string | null>(null);
  const [preview, setPreview] = useState<{ repId: string; text: string | null; error: string | null; loading: boolean } | null>(null);
  const [err, setErr] = useState<string | null>(null);

  // Hers, on first. An old second row never decides what the switch shows.
  const rowOf = (repId: string) => {
    const mine = rows.filter((s) => s.salesperson_id === repId);
    return mine.find((s) => s.active) ?? mine[0] ?? null;
  };
  const known = (r: Rep) => r.phone?.trim() || waNumbers[r.id] || "";
  const field = (r: Rep) => {
    const row = rowOf(r.id);
    return draft[r.id] ?? { phone: row?.phone ?? known(r), hour: row?.send_hour_ist ?? 19 };
  };
  const forget = (repId: string) => setDraft((d) => {
    const next = { ...d };
    delete next[repId];
    return next;
  });

  async function setOn(r: Rep, on: boolean) {
    setErr(null);
    const mine = rows.filter((s) => s.salesperson_id === r.id);
    if (!on) {
      if (mine.length === 0) return;
      setBusyId(r.id);
      // Every row she has, so an old duplicate can never keep sending.
      const { error } = await supabase.from("pulse_subscribers").update({ active: false }).in("id", mine.map((s) => s.id));
      setBusyId(null);
      if (error) setErr(error.message);
      onChanged();
      return;
    }
    const f = field(r);
    const phone = normalise(f.phone);
    if (phone.length < 11) {
      setErr(`Add ${r.full_name || "this telecaller"}'s WhatsApp number first. 10 digits is enough.`);
      return;
    }
    const row = rowOf(r.id);
    const label = r.full_name?.trim() || "Telecaller";
    setBusyId(r.id);
    const { error } = row
      ? await supabase.from("pulse_subscribers")
        .update({ active: true, phone, send_hour_ist: f.hour, label }).eq("id", row.id)
      : await supabase.from("pulse_subscribers")
        .insert({ company_id: companyId, salesperson_id: r.id, phone, label, send_hour_ist: f.hour, active: true });
    setBusyId(null);
    if (error) { setErr(error.message); return; }
    forget(r.id);
    onChanged();
  }

  /** A new time or number. Saved at once while she is on; kept for the switch while she is off. */
  async function change(r: Rep, next: { phone: string; hour: number }) {
    setDraft((d) => ({ ...d, [r.id]: next }));
    const row = rowOf(r.id);
    if (!row?.active) return;
    const phone = normalise(next.phone);
    if (phone.length < 11) {
      setErr(`That number for ${r.full_name || "this telecaller"} is too short, so nothing was changed.`);
      return;
    }
    setErr(null);
    const { error } = await supabase.from("pulse_subscribers")
      .update({ phone, send_hour_ist: next.hour }).eq("id", row.id);
    if (error) { setErr(error.message); return; }
    forget(r.id);
    onChanged();
  }

  async function showPreview(r: Rep) {
    if (preview?.repId === r.id && !preview.loading) { setPreview(null); return; }
    setPreview({ repId: r.id, text: null, error: null, loading: true });
    const { data, error } = await supabase.functions.invoke<{ ok: boolean; preview?: string | null; error?: string }>(
      "pulse-broadcast", { body: { rep_plan: { salesperson_id: r.id } } },
    );
    setPreview({
      repId: r.id, loading: false,
      text: data?.ok ? (data.preview ?? null) : null,
      error: data?.ok ? null : (data?.error || error?.message || "Could not build her plan."),
    });
  }

  const onCount = reps.filter((r) => rowOf(r.id)?.active).length;
  // A row whose person is no longer a telecaller here. It would otherwise be
  // in neither list while it may still be sending.
  const gone = rows.filter((s) => !reps.some((r) => r.id === s.salesperson_id));

  async function switchOff(s: Sub) {
    const { error } = await supabase.from("pulse_subscribers").update({ active: false }).eq("id", s.id);
    if (error) setErr(error.message);
    onChanged();
  }

  return (
    <div style={{ marginTop: 16, paddingTop: 12, borderTop: "1px solid var(--border)" }}>
      <strong style={{ color: "var(--text)", fontSize: "var(--text-subheadline)" }}>Telecallers&apos; own daily plan</strong>
      <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)", marginLeft: 8 }}>
        {onCount} of {reps.length} on
      </span>
      <div style={{ fontSize: "var(--text-caption1)", color: "var(--muted)", marginTop: 3, lineHeight: 1.5 }}>
        Her own WhatsApp at the time you pick: who to call first, who is waiting for her reply, what she
        promised on her calls, visits to confirm. Only her own leads, never the team&apos;s numbers.
        Everyone is off until you switch them on, and new telecallers appear here off.
      </div>

      {reps.map((r) => {
        const row = rowOf(r.id);
        const on = !!row?.active;
        const f = field(r);
        // Say where a number we filled in came from, so nobody has to guess whose it is.
        const filled = !row && !draft[r.id] && f.phone
          ? (r.phone?.trim() ? "from her profile" : "her linked WhatsApp")
          : null;
        const v = row?.last_sent_at ? verdict(row.last_status, row.last_sent_at) : null;
        return (
          <div key={r.id} style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginTop: 10, paddingTop: 10, borderTop: "1px solid var(--border)" }}>
            <label style={{ display: "flex", alignItems: "center", gap: 6, minWidth: 150, fontSize: "var(--text-footnote)", color: "var(--text)" }}>
              <input type="checkbox" checked={on} disabled={busyId === r.id}
                onChange={(e) => void setOn(r, e.target.checked)} />
              <strong>{r.full_name || "Telecaller"}</strong>
            </label>
            <input value={f.phone} placeholder="Her WhatsApp number" inputMode="tel" style={{ ...box, width: 170 }}
              onChange={(e) => setDraft((d) => ({ ...d, [r.id]: { ...f, phone: e.target.value } }))}
              onBlur={() => { if (draft[r.id]) void change(r, f); }} />
            {filled && <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)" }}>{filled}</span>}
            <select value={f.hour} onChange={(e) => void change(r, { ...f, hour: Number(e.target.value) })} style={box}>
              {Array.from({ length: 24 }, (_, h) => <option key={h} value={h}>{hourLabel(h)}</option>)}
            </select>
            <button className="link" onClick={() => void showPreview(r)} style={{ fontSize: "var(--text-caption1)" }}>
              {preview?.repId === r.id && !preview.loading ? "Hide preview" : "Preview"}
            </button>
            {on && row && (
              <button className="link" onClick={() => onSendNow(row)} disabled={sendingId === row.id}
                style={{ fontSize: "var(--text-caption1)" }}>
                {sendingId === row.id ? "Sending…" : "Send now"}
              </button>
            )}
            {v && row?.last_sent_at && (
              <span style={{ fontSize: "var(--text-caption1)", color: v.color }} title={v.hint}>
                {v.label} {ist(row.last_sent_at)}
              </span>
            )}
            {on && row?.last_status === "failed" && row.last_error && (
              <div style={{ flexBasis: "100%", fontSize: "var(--text-caption1)", color: "var(--bad)", lineHeight: 1.5 }}>
                {row.last_error}
              </div>
            )}
            {preview?.repId === r.id && (
              <div style={{ flexBasis: "100%" }}>
                {preview.loading
                  ? <span style={{ fontSize: "var(--text-caption1)", color: "var(--muted)" }}>Building her plan from today&apos;s real data…</span>
                  : preview.error
                  ? <span style={{ fontSize: "var(--text-caption1)", color: "var(--bad)" }}>{preview.error}</span>
                  : (
                    <pre style={{
                      margin: 0, whiteSpace: "pre-wrap", fontSize: "var(--text-caption1)", lineHeight: 1.55,
                      background: "var(--tint)", border: "1px solid var(--border)", borderRadius: 12,
                      padding: "11px 13px", fontFamily: "inherit", color: "var(--text)",
                    }}>{preview.text ?? "Nothing in her plan today."}</pre>
                  )}
              </div>
            )}
          </div>
        );
      })}

      {gone.map((s) => (
        <div key={s.id} style={{ display: "flex", alignItems: "center", gap: 10, flexWrap: "wrap", marginTop: 10, paddingTop: 10, borderTop: "1px solid var(--border)", fontSize: "var(--text-footnote)", color: "var(--muted)" }}>
          <strong style={{ color: "var(--text)" }}>{s.label}</strong> · {s.phone} · no longer a telecaller in this company
          {s.active
            ? <button className="link" onClick={() => void switchOff(s)} style={{ fontSize: "var(--text-caption1)" }}>Switch off</button>
            : <span style={{ fontSize: "var(--text-caption1)" }}>off</span>}
        </div>
      ))}

      {err && <div style={{ marginTop: 10, fontSize: "var(--text-caption1)", color: "var(--bad)" }}>{err}</div>}
    </div>
  );
}
