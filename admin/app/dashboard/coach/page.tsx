import { Suspense } from "react";
import { resolveScope } from "@/lib/dashboard/scope";
import { ModuleLinks } from "../ModuleLinks";
import { istDayYear } from "@/lib/dashboard/format";
import { RouteSkeleton } from "../skeletons";
import { CoachPanel } from "./CoachPanel";
import { KnowledgeBase } from "./KnowledgeBase";
import { BestCalls, type Row as BestRow } from "./BestCalls";
import { WeeklyCards } from "./WeeklyCards";
import { BuyerBook } from "./BuyerBook";

type Digest = {
  id: string;
  company_id: string;
  digest_date: string;
  content: string | null;
  stats: Record<string, number> | null;
};

export default async function CoachPage({
  searchParams,
}: { searchParams: Promise<{ company?: string }> }) {
  const scope = await resolveScope(await searchParams, { require: "any" });
  const { isSuper } = scope;
  const isAdmin = scope.role === "admin" || isSuper;

  if (!isAdmin) {
    return (
      <>
        <h2>AI Coach</h2>
        <div className="empty">This page is for managers only.</div>
      </>
    );
  }

  return (
    <>
      <h2>🤖 AI Coach</h2>
      <p className="subtitle">
        A daily AI digest of your team&apos;s performance — wins, who needs coaching, and tomorrow&apos;s focus.
        It generates automatically every night; you can also run today&apos;s on demand.
      </p>

      {isSuper && scope.companyId && (
        <p className="subtitle" style={{ marginTop: -8 }}>
          One company, from the link. <a href="/dashboard/coach">Show every company</a>
        </p>
      )}

      <CoachPanel companyId={isSuper ? scope.companyId : null} />

      {/* The brain growing on its own: what buyers keep saying, and what moved them. */}
      <BuyerBook isSuper={isSuper} initialCompanyId={isSuper ? scope.companyId : null} />

      {/* What each telecaller hears about their own calls every Monday. */}
      <WeeklyCards isSuper={isSuper} initialCompanyId={isSuper ? scope.companyId : null} />

      {/* Best calls and the digest list are independent reads. Each streams
          as soon as it returns instead of the page waiting on both. */}
      <Suspense fallback={<RouteSkeleton title="Best calls" bare />}>
        <BestCallsData isSuper={isSuper} companyId={isSuper ? scope.companyId : null} />
      </Suspense>

      <KnowledgeBase />

      <Suspense fallback={<RouteSkeleton title="AI Coach digests" bare />}>
        <DigestList isSuper={isSuper} companyId={isSuper ? scope.companyId : null} />
      </Suspense>
      <ModuleLinks current="coach" scope={scope} />
    </>
  );
}

async function BestCallsData({ isSuper, companyId }: { isSuper: boolean; companyId: string | null }) {
  const { supabase } = await resolveScope(undefined, { require: "any" });
  const { data, error } = await supabase.rpc("best_calls", { p_period: "day", p_days: 14 });
  return (
    <BestCalls
      isSuper={isSuper}
      initialCompanyId={companyId}
      initialRows={error ? [] : ((data as BestRow[] | null) ?? [])}
      initialError={error?.message ?? null}
    />
  );
}

async function DigestList({ isSuper, companyId }: { isSuper: boolean; companyId: string | null }) {
  const { supabase } = await resolveScope(undefined, { require: "any" });
  // RLS scopes digests to the admin's company; super-admin sees all.
  // Company names run in parallel with the digest read, not after it.
  let digestsQuery = supabase.from("manager_digests")
    .select("id, company_id, digest_date, content, stats")
    .order("digest_date", { ascending: false })
    .limit(30);
  if (isSuper && companyId) digestsQuery = digestsQuery.eq("company_id", companyId);
  const [digestsRes, companiesRes] = await Promise.all([
    digestsQuery.returns<Digest[]>(),
    isSuper
      ? supabase.from("companies").select("id, name").returns<{ id: string; name: string }[]>()
      : Promise.resolve({ data: [] as { id: string; name: string }[], error: null }),
  ]);
  if (digestsRes.error) {
    return <div className="error" style={{ marginTop: 16 }}>{digestsRes.error.message}</div>;
  }
  const nameById = new Map((companiesRes.data ?? []).map((c) => [c.id, c.name]));
  const rows = digestsRes.data ?? [];

  if (rows.length === 0) {
    return (
      <div className="empty">
        {companyId
          ? "No digest for this company yet. Generate today\u2019s digest to write one."
          : "No digests yet. Click \u201cGenerate today\u2019s digest\u201d to create your first one."}
      </div>
    );
  }
  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 16, marginTop: 20 }}>
      {rows.map((d) => (
        <div key={d.id} className="card hover-scale" style={{ background: "var(--tint)", border: "1px solid var(--border)", backdropFilter: "blur(16px)", borderRadius: 16, padding: 24, boxShadow: "0 8px 32px rgba(0,0,0,0.15)", transition: "all 0.3s cubic-bezier(0.4, 0, 0.2, 1)" }}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start", marginBottom: 16, flexWrap: "wrap", gap: 12 }}>
            <strong style={{ fontSize: "var(--text-callout)", color: "var(--text)", letterSpacing: "0.2px" }}>
              {istDayYear(d.digest_date)}
              {isSuper && <span style={{ color: "var(--muted)", fontWeight: "var(--weight-regular)" }}> · {nameById.get(d.company_id) ?? "—"}</span>}
            </strong>
            {d.stats && <DigestStats stats={d.stats} />}
          </div>
          <div style={{ whiteSpace: "pre-wrap", fontSize: "var(--text-subheadline)", lineHeight: 1.6, color: "rgba(255,255,255,0.85)" }}>{d.content}</div>
        </div>
      ))}
    </div>
  );
}

function DigestStats({ stats }: { stats: Record<string, number> }) {
  const chip = (label: string, value: number | undefined) => (
    <span style={{ fontSize: "var(--text-caption1)", color: "var(--text)", background: "var(--tint)", padding: "6px 12px", borderRadius: 999, border: "1px solid var(--border)", display: "flex", alignItems: "center", gap: 6, fontWeight: "var(--weight-medium)", letterSpacing: "0.5px" }}>
      <strong style={{ color: "var(--text)", fontSize: "var(--text-subheadline)" }}>{value ?? 0}</strong> <span style={{ color: "var(--muted)", textTransform: "uppercase", fontSize: "var(--text-caption2)" }}>{label}</span>
    </span>
  );
  return (
    <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
      {chip("calls", stats.calls_total)}
      {chip("connected", stats.calls_connected)}
      {chip("booked", stats.booked_today)}
      {chip("idle leads", stats.idle_leads)}
      {chip("present", stats.reps_present)}
    </div>
  );
}
