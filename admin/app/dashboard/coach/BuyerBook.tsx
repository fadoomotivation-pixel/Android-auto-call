"use client";

import { useEffect, useMemo, useState } from "react";
import type { CSSProperties } from "react";
import { createClient } from "@/lib/supabase/client";
import { ist } from "@/lib/dashboard/format";

type Entry = {
  company_id: string;
  slug: string;
  buyer_says: string;
  calls: number;
  reply: string | null;
  reply_calls: number;
  built_from: number | null;
  built_at: string;
  companies: { name: string | null } | null;
};

/**
 * What the coach learned from the team's own calls.
 *
 * Every night win-harvest reads each company's last 30 days of recorded calls
 * and writes down what buyers keep saying that holds a sale back, and what the
 * telecaller said on the calls where the buyer moved forward anyway. The same
 * lines go into the coach's brain, so every telecaller in the company hears
 * them: in answers, in the daily tip, and in the morning call.
 *
 * A worry nobody has got past yet is shown as plainly as one that has been
 * cracked. That is the line a manager can do something about.
 */
export function BuyerBook({ isSuper, initialCompanyId = null }: { isSuper: boolean; initialCompanyId?: string | null }) {
  const supabase = createClient();
  const [rows, setRows] = useState<Entry[] | null>(null);
  const [err, setErr] = useState<string | null>(null);
  const [company, setCompany] = useState(initialCompanyId || "all");

  useEffect(() => {
    void (async () => {
      // RLS keeps a company admin inside their own company; the platform admin sees every company's book.
      const base = supabase.from("buyer_book")
        .select("company_id, slug, buyer_says, calls, reply, reply_calls, built_from, built_at, companies(name)");
      const { data, error } = await (initialCompanyId ? base.eq("company_id", initialCompanyId) : base)
        .order("calls", { ascending: false });
      if (error) { setErr(error.message); setRows([]); return; }
      setRows((data as unknown as Entry[]) ?? []);
    })();
  }, [supabase, initialCompanyId]);

  const companies = useMemo(() => {
    const m = new Map<string, string>();
    for (const r of rows ?? []) m.set(r.company_id, (r.companies?.name ?? "Company").trim());
    return [...m.entries()].sort((a, b) => a[1].localeCompare(b[1]));
  }, [rows]);

  const shown = (rows ?? []).filter((r) => company === "all" || r.company_id === company);
  const groups = useMemo(() => {
    const m = new Map<string, Entry[]>();
    for (const r of shown) m.set(r.company_id, [...(m.get(r.company_id) ?? []), r]);
    return [...m.entries()];
  }, [shown]);

  const card: CSSProperties = {
    border: "1px solid var(--border)", borderRadius: 12, padding: "12px 14px", marginBottom: 10, background: "var(--panel)",
  };
  const small: CSSProperties = { fontSize: "var(--text-caption1)", color: "var(--muted)" };

  return (
    <div style={{ marginTop: 26 }}>
      <h3 style={{ margin: 0, color: "var(--text)" }}>🧠 What the coach learned from your calls</h3>
      <p className="subtitle" style={{ margin: "6px 0 0" }}>
        Every night the coach reads the last 30 days of recorded calls and writes down what buyers keep saying, and
        what your telecallers said on the calls where the buyer still moved forward. Every telecaller hears these lines:
        in the coach&apos;s answers, in the daily tip, and in the morning call.
      </p>

      {isSuper && companies.length > 1 && (
        <div style={{ display: "flex", margin: "12px 0" }}>
          <select value={company} onChange={(e) => setCompany(e.target.value)} style={{ width: "auto", marginLeft: "auto" }}>
            <option value="all">🏢 All companies</option>
            {companies.map(([id, name]) => <option key={id} value={id}>{name}</option>)}
          </select>
        </div>
      )}

      {err && <div className="error" style={{ marginTop: 10 }}>{err}</div>}
      {!rows && !err && <div className="empty" role="status" style={{ marginTop: 10 }}>Loading what the coach learned.</div>}
      {rows && !err && shown.length === 0 && (
        <div className="empty" style={{ marginTop: 10 }}>
          Nothing yet. It is built every night once a company has 20 or more recorded calls in the last 30 days.
        </div>
      )}

      {groups.map(([companyId, entries]) => (
        <div key={companyId} style={{ marginTop: 12 }}>
          {isSuper && (
            <div style={{ ...small, fontWeight: "var(--weight-semibold)", marginBottom: 6 }}>
              {(entries[0].companies?.name ?? "Company").trim()}
            </div>
          )}
          {entries.map((e) => (
            <div key={e.slug} style={card}>
              <div style={{ display: "flex", gap: 10, alignItems: "baseline", flexWrap: "wrap" }}>
                <strong style={{ color: "var(--text)", fontSize: "var(--text-subheadline)" }}>Buyers say: “{e.buyer_says}”</strong>
                <span style={small}>{e.calls} calls</span>
              </div>
              {e.reply ? (
                <p style={{ margin: "6px 0 0", fontSize: "var(--text-footnote)", color: "var(--text)", lineHeight: 1.5 }}>
                  <span style={{ color: "var(--good)", fontWeight: "var(--weight-semibold)" }}>What moved buyers forward: </span>
                  {e.reply}
                  <span style={small}> · from {e.reply_calls} {e.reply_calls === 1 ? "call" : "calls"}</span>
                </p>
              ) : (
                <p style={{ margin: "6px 0 0", fontSize: "var(--text-footnote)", color: "var(--warn)", lineHeight: 1.5 }}>
                  No call has moved past this yet.{" "}
                  <a href="#knowledge-base" style={{ color: "var(--accent)" }}>Teach the coach the right answer</a>
                </p>
              )}
            </div>
          ))}
          <div style={small}>
            Read from {entries[0].built_from ?? "recent"} calls · rebuilt every night · last {ist(entries[0].built_at)}
          </div>
        </div>
      ))}
    </div>
  );
}
