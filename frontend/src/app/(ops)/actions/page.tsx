"use client";

import { AlertTriangle, RefreshCw } from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { UnknownAction } from "@/types/ops";

export default function UnknownActionsPage() {
  const [actions, setActions] = useState<UnknownAction[]>([]);
  const [loading, setLoading] = useState(true);
  const [activeId, setActiveId] = useState<number | null>(null);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let active = true;
    api.get<UnknownAction[]>("/api/ops/actions/unknown")
      .then((response) => {
        if (!active) return;
        setActions(response.data);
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

  async function load() {
    setLoading(true);
    setError("");
    try {
      const response = await api.get<UnknownAction[]>("/api/ops/actions/unknown");
      setActions(response.data);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  async function reconcile(actionId: number) {
    setActiveId(actionId);
    setError("");
    setNotice("");
    try {
      const response = await api.post<UnknownAction>(`/api/ops/actions/${actionId}/reconcile`);
      setNotice(`Action #${actionId} reconciliation finished: ${response.data.status}.`);
      await load();
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setActiveId(null);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="eyebrow">TMS WRITEBACKS</p>
          <h1 className="page-title">Unknown actions</h1>
          <p className="mt-1 max-w-2xl text-sm text-slate-500">
            Review writes whose outcome could not be confirmed. Reconciliation checks shipment evidence and never repeats the write.
          </p>
        </div>
        <button className="button button-secondary" onClick={() => void load()} disabled={loading}>
          <RefreshCw className={`size-4 ${loading ? "animate-spin" : ""}`} /> Refresh
        </button>
      </div>
      {error && <ErrorState message={error} onRetry={() => void load()} />}
      {notice && <div className="notice-success" role="status">{notice}</div>}
      {loading && !actions.length ? <LoadingState label="Loading unresolved actions…" /> : actions.length ? (
        <section className="panel overflow-hidden">
          <div className="overflow-x-auto">
            <table className="data-table min-w-[850px]">
              <thead><tr><th>Shipment</th><th>Action</th><th>Conversation</th><th>Last update</th><th>Details</th><th /></tr></thead>
              <tbody>
                {actions.map((action) => (
                  <tr key={action.actionId}>
                    <td className="font-semibold text-slate-800">{action.awb}</td>
                    <td><span className="pill pill-amber"><AlertTriangle className="mr-1 size-3" />{action.actionType.replaceAll("_", " ")}</span></td>
                    <td><Link className="font-semibold text-blue-700 hover:text-blue-900" href={`/conversations/${action.conversationId}`}>#{action.conversationId}</Link></td>
                    <td className="whitespace-nowrap text-slate-500">{new Date(action.updatedAt).toLocaleString()}</td>
                    <td className="max-w-[240px] text-slate-500">{action.errorMessage || "TMS outcome needs verification"}</td>
                    <td className="text-right">
                      <button className="button button-primary" disabled={activeId !== null} onClick={() => void reconcile(action.actionId)}>
                        {activeId === action.actionId ? <RefreshCw className="size-4 animate-spin" /> : <RefreshCw className="size-4" />}
                        Reconcile
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ) : !loading ? <div className="panel"><EmptyState title="No unknown actions" description="All TMS writebacks currently have a resolved outcome." /></div> : null}
    </div>
  );
}
