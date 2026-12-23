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
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { DashboardMetrics, NdrItem } from "@/types/ops";

const colors = ["#2563eb", "#0ea5e9", "#8b5cf6", "#f59e0b", "#10b981", "#f43f5e"];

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
  const [ndrItems, setNdrItems] = useState<NdrItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    Promise.all([
      api.get<DashboardMetrics>("/api/ops/dashboard/metrics"),
      api.get<{ content: NdrItem[] }>("/api/ops/ndr", {
        params: { page: 0, size: 100 },
      }),
    ])
      .then(([metricsResponse, ndrResponse]) => {
        if (!active) return;
        setMetrics(metricsResponse.data);
        setNdrItems(ndrResponse.data.content);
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
    Promise.all([
      api.get<DashboardMetrics>("/api/ops/dashboard/metrics"),
      api.get<{ content: NdrItem[] }>("/api/ops/ndr", {
        params: { page: 0, size: 100 },
      }),
    ])
      .then(([metricsResponse, ndrResponse]) => {
        setMetrics(metricsResponse.data);
        setNdrItems(ndrResponse.data.content);
      })
      .catch((requestError: unknown) => setError(getErrorMessage(requestError)))
      .finally(() => setLoading(false));
  }

  const reasonData = Object.entries(
    ndrItems.reduce<Record<string, number>>((counts, item) => {
      const reason = item.reason || "Unspecified";
      counts[reason] = (counts[reason] ?? 0) + 1;
      return counts;
    }, {}),
  )
    .map(([name, value]) => ({ name, value }))
    .sort((a, b) => b.value - a.value)
    .slice(0, 6);

  return (
    <div className="space-y-7">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="eyebrow">OVERVIEW</p>
          <h1 className="page-title">Operations dashboard</h1>
          <p className="mt-1 text-sm text-slate-500">
            A live view of delivery exceptions and rescue outcomes.
          </p>
        </div>
        <button className="button button-secondary" onClick={refresh} disabled={loading}>
          <Activity className="size-4" />
          Refresh
        </button>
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
            <article className="panel p-5 sm:p-6">
              <div className="mb-2">
                <h2 className="section-title">NDR reason distribution</h2>
                <p className="mt-1 text-xs text-slate-500">
                  Based on the latest page of up to 100 NDRs.
                </p>
              </div>
              {reasonData.length ? (
                <div className="flex flex-col items-center sm:flex-row">
                  <div className="h-[230px] w-full sm:w-1/2">
                    <ResponsiveContainer width="100%" height="100%">
                      <PieChart>
                        <Pie
                          data={reasonData}
                          dataKey="value"
                          nameKey="name"
                          innerRadius={55}
                          outerRadius={88}
                          paddingAngle={3}
                        >
                          {reasonData.map((item, index) => (
                            <Cell key={item.name} fill={colors[index % colors.length]} />
                          ))}
                        </Pie>
                        <Tooltip />
                      </PieChart>
                    </ResponsiveContainer>
                  </div>
                  <div className="w-full space-y-3 sm:w-1/2">
                    {reasonData.map((item, index) => (
                      <div key={item.name} className="flex items-center gap-2 text-xs">
                        <span
                          className="size-2 rounded-full"
                          style={{ backgroundColor: colors[index % colors.length] }}
                        />
                        <span className="min-w-0 flex-1 truncate text-slate-600">
                          {item.name}
                        </span>
                        <span className="font-semibold text-slate-800">{item.value}</span>
                      </div>
                    ))}
                  </div>
                </div>
              ) : (
                <EmptyState
                  title="No NDR data available"
                  description="Reason breakdowns will appear when NDR events are available."
                />
              )}
            </article>
          </section>
        </>
      ) : null}
    </div>
  );
}
