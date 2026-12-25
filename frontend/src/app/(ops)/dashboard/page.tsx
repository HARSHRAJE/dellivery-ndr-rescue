"use client";

import {
  Activity,
  ArrowDownRight,
  ArrowUpRight,
  ClipboardList,
  PackageCheck,
  PackageOpen,
  RotateCcw,
  UsersRound,
} from "lucide-react";
import { useEffect, useState } from "react";
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { DashboardMetrics } from "@/types/ops";

function MetricCard({
  label,
  value,
  icon: Icon,
  tone,
  hint,
}: {
  label: string;
  value: string;
  icon: typeof Activity;
  tone: string;
  hint?: string;
}) {
  return (
    <article className="panel p-5">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-sm font-medium text-slate-500">{label}</p>
          <p className="mt-3 text-3xl font-bold tracking-tight text-slate-900">{value}</p>
          {hint && <p className="mt-2 text-xs text-slate-500">{hint}</p>}
        </div>
        <span className={`grid size-11 place-items-center rounded-xl ${tone}`}>
          <Icon className="size-5" />
        </span>
      </div>
    </article>
  );
}

export default function DashboardPage() {
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get<DashboardMetrics>("/api/evaluator/metrics")
      .then((metricsResponse) => {
        if (!active) return;
        setMetrics(metricsResponse.data);
        setError("");
      })
      .catch((requestError: unknown) => {
        if (active) setError(getErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  function refresh() {
    setLoading(true);
    setError("");
    api.get<DashboardMetrics>("/api/evaluator/metrics")
      .then((metricsResponse) => setMetrics(metricsResponse.data))
      .catch((requestError: unknown) => setError(getErrorMessage(requestError)))
      .finally(() => setLoading(false));
  }

  return (
    <div className="space-y-7">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="eyebrow">OVERVIEW</p>
          <h1 className="page-title">Evaluator dashboard</h1>
          <p className="mt-1 text-sm text-slate-500">
            Public read-only summary of delivery exceptions and rescue outcomes.
          </p>
        </div>
        <button className="button button-secondary" onClick={refresh} disabled={loading}>
          <Activity className="size-4" />
          Refresh
        </button>
      </div>

      <div className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900">
        Evaluators can review NDR IDs, reasons, masked names and phone numbers,
        and redacted conversations. Addresses and shipment tracking numbers are
        hidden; operational actions remain protected.
      </div>

      {error && <ErrorState message={error} onRetry={refresh} />}
      {loading && !metrics ? (
        <LoadingState label="Loading dashboard metrics…" />
      ) : metrics ? (
        <>
          <section className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <MetricCard
              label="Total NDRs"
              value={metrics.totalNdrs.toLocaleString()}
              icon={ClipboardList}
              tone="bg-blue-50 text-blue-700"
            />
            <MetricCard
              label="Open NDRs"
              value={metrics.openNdrs.toLocaleString()}
              icon={PackageOpen}
              tone="bg-amber-50 text-amber-700"
            />
            <MetricCard
              label="Rescued shipments"
              value={metrics.rescuedShipments.toLocaleString()}
              icon={PackageCheck}
              tone="bg-emerald-50 text-emerald-700"
              hint={`${Number(metrics.rescueRate).toFixed(2)}% rescue rate`}
            />
            <MetricCard
              label="RTO count"
              value={metrics.rtoCount.toLocaleString()}
              icon={RotateCcw}
              tone="bg-rose-50 text-rose-700"
            />
            <MetricCard
              label="Pending conversations"
              value={metrics.pendingConversations.toLocaleString()}
              icon={ArrowDownRight}
              tone="bg-violet-50 text-violet-700"
            />
            <MetricCard
              label="Human takeovers"
              value={metrics.humanTakeovers.toLocaleString()}
              icon={UsersRound}
              tone="bg-cyan-50 text-cyan-700"
            />
            <MetricCard
              label="Total conversations"
              value={metrics.totalConversations.toLocaleString()}
              icon={ArrowUpRight}
              tone="bg-indigo-50 text-indigo-700"
            />
            <MetricCard
              label="Rescue rate"
              value={`${Number(metrics.rescueRate).toFixed(2)}%`}
              icon={Activity}
              tone="bg-teal-50 text-teal-700"
              hint="Successful rescues / eligible NDR shipments"
            />
          </section>

          <section className="grid gap-5 xl:grid-cols-[1.4fr_1fr]">
            <article className="panel p-5 sm:p-6">
              <div className="mb-5">
                <h2 className="section-title">Rescue trend</h2>
                <p className="mt-1 text-xs text-slate-500">
                  Historical time-series data is not exposed by the metrics API yet.
                </p>
              </div>
              <div className="h-[260px]">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={[]}>
                    <defs>
                      <linearGradient id="rescueFill" x1="0" y1="0" x2="0" y2="1">
                        <stop offset="0%" stopColor="#2563eb" stopOpacity={0.2} />
                        <stop offset="95%" stopColor="#2563eb" stopOpacity={0} />
                      </linearGradient>
                    </defs>
                    <CartesianGrid stroke="#eef2f7" vertical={false} />
                    <XAxis dataKey="date" />
                    <YAxis />
                    <Tooltip />
                    <Area
                      type="monotone"
                      dataKey="rescued"
                      stroke="#2563eb"
                      fill="url(#rescueFill)"
                    />
                  </AreaChart>
                </ResponsiveContainer>
                <EmptyState
                  title="No historical series available"
                  description="The backend currently provides aggregate totals only."
                />
              </div>
            </article>
            <article className="panel flex min-h-[260px] flex-col justify-center p-6">
              <h2 className="section-title">Privacy-filtered evaluator records</h2>
              <p className="mt-2 text-sm leading-6 text-slate-500">
                Contact and address details are masked or removed. Full customer
                records and operational actions remain restricted to authorized
                OPS APIs.
              </p>
            </article>
          </section>
        </>
      ) : null}
    </div>
  );
}
