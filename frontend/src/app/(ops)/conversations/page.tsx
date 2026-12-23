"use client";

import { Search } from "lucide-react";
import Link from "next/link";
import { Suspense, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { ConversationSummary, PageResponse } from "@/types/ops";

export default function ConversationsPage() {
  return (
    <Suspense fallback={<LoadingState label="Loading conversations…" />}>
      <ConversationsList />
    </Suspense>
  );
}

function ConversationsList() {
  const searchParams = useSearchParams();
  const [data, setData] = useState<PageResponse<ConversationSummary> | null>(null);
  const [state, setState] = useState("");
  const [language, setLanguage] = useState("");
  const [takeover, setTakeover] = useState("");
  const [reason, setReason] = useState("");
  const [createdFrom, setCreatedFrom] = useState("");
  const [createdTo, setCreatedTo] = useState("");
  const [awb, setAwb] = useState(searchParams.get("ndr") ?? "");
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [refreshVersion, setRefreshVersion] = useState(0);

  useEffect(() => {
    let active = true;
    api.get<PageResponse<ConversationSummary>>(
        "/api/ops/conversations",
        {
          params: {
            state: state || undefined,
            language: language || undefined,
            humanTakeover: takeover || undefined,
            reason: reason || undefined,
            createdFrom: createdFrom || undefined,
            createdTo: createdTo || undefined,
            awb: awb || undefined,
            page,
            size: 20,
          },
        })
      .then((response) => {
        if (!active) return;
        setData(response.data);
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
  }, [state, language, takeover, reason, createdFrom, createdTo, awb, page, refreshVersion]);

  function refresh() {
    setLoading(true);
    setRefreshVersion((version) => version + 1);
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="eyebrow">CUSTOMER SUPPORT</p>
        <h1 className="page-title">Conversations</h1>
        <p className="mt-1 text-sm text-slate-500">
          Review customer threads and manage human handoffs.
        </p>
      </div>
      <section className="panel p-4 sm:p-5">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <label className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" />
            <input className="field pl-9" value={awb} onChange={(e) => { setAwb(e.target.value); setPage(0); }} placeholder="Search AWB" aria-label="Search by AWB" />
          </label>
          <select className="field" value={state} onChange={(e) => { setState(e.target.value); setPage(0); }}>
            <option value="">All states</option>
            {["INITIATED", "AWAITING_CUSTOMER", "COLLECTING_INFORMATION", "AWAITING_CONFIRMATION", "EXECUTING_ACTION", "ACTION_UNKNOWN", "HUMAN_HANDOFF", "RESOLVED", "CLOSED", "OPTED_OUT"].map((item) => <option key={item} value={item}>{item.replaceAll("_", " ")}</option>)}
          </select>
          <input className="field" value={language} onChange={(e) => { setLanguage(e.target.value); setPage(0); }} placeholder="Language (e.g. en)" aria-label="Filter by language" />
          <select className="field" value={takeover} onChange={(e) => { setTakeover(e.target.value); setPage(0); }}>
            <option value="">All ownership</option>
            <option value="true">Human takeover</option>
            <option value="false">AI managed</option>
          </select>
          <input className="field" value={reason} onChange={(e) => { setReason(e.target.value); setPage(0); }} placeholder="NDR reason" aria-label="Filter by NDR reason" />
          <label className="field-label">Created from<input className="field mt-1" type="date" value={createdFrom} onChange={(e) => { setCreatedFrom(e.target.value); setPage(0); }} /></label>
          <label className="field-label">Created to<input className="field mt-1" type="date" value={createdTo} onChange={(e) => { setCreatedTo(e.target.value); setPage(0); }} /></label>
          <div className="flex items-end">
            <button className="button button-quiet" onClick={() => { setState(""); setLanguage(""); setTakeover(""); setReason(""); setCreatedFrom(""); setCreatedTo(""); setAwb(""); setPage(0); }}>Clear filters</button>
          </div>
        </div>
      </section>
      {error && <ErrorState message={error} onRetry={refresh} />}
      <section className="panel overflow-hidden">
        {loading && !data ? <div className="p-5"><LoadingState label="Loading conversations…" /></div> : data?.content.length ? (
          <>
            <div className="overflow-x-auto">
              <table className="data-table min-w-[900px]">
                <thead><tr><th>Shipment / customer</th><th>NDR reason</th><th>Language</th><th>Conversation</th><th>Last message</th><th>Updated</th></tr></thead>
                <tbody>
                  {data.content.map((item) => (
                    <tr key={item.conversationId}>
                      <td><Link className="font-semibold text-blue-700 hover:text-blue-900" href={`/conversations/${item.conversationId}`}>{item.awb}</Link><span className="mt-1 block text-xs text-slate-500">{item.customerName || "—"}</span></td>
                      <td>{item.reason || "—"}</td>
                      <td><span className="pill pill-slate">{item.language || "—"}</span></td>
                      <td><div className="flex flex-col items-start gap-1"><span className="pill pill-blue">{item.state.replaceAll("_", " ")}</span>{item.humanTakeover && <span className="pill pill-amber">Human takeover</span>}</div></td>
                      <td className="max-w-[260px] truncate text-slate-500">{item.lastMessage || "No messages"}</td>
                      <td className="whitespace-nowrap text-slate-500">{new Date(item.updatedAt).toLocaleString()}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-4">
              <span className="text-sm text-slate-500">{data.totalElements.toLocaleString()} conversations · Page {data.page + 1} of {Math.max(data.totalPages, 1)}</span>
              <div className="flex gap-2">
                <button className="button button-secondary" disabled={page === 0 || loading} onClick={() => setPage((value) => value - 1)}>Previous</button>
                <button className="button button-secondary" disabled={page + 1 >= data.totalPages || loading} onClick={() => setPage((value) => value + 1)}>Next</button>
              </div>
            </div>
          </>
        ) : !loading ? <EmptyState title="No conversations found" description="Try adjusting the filters or check back when new NDR conversations arrive." /> : <div className="p-5"><LoadingState /></div>}
      </section>
    </div>
  );
}
