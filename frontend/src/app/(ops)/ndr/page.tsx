"use client";

import { Search, SlidersHorizontal } from "lucide-react";
import { useEffect, useState } from "react";
import Link from "next/link";
import { NdrDetailsDrawer } from "@/components/ndr/ndr-details-drawer";
import { NdrStatusBadge } from "@/components/ndr/ndr-status-badge";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { NdrItem, PageResponse } from "@/types/ops";

export default function NdrPage() {
  const [data, setData] = useState<PageResponse<NdrItem> | null>(null);
  const [selected, setSelected] = useState<NdrItem | null>(null);
  const [status, setStatus] = useState("");
  const [reason, setReason] = useState("");
  const [paymentMode, setPaymentMode] = useState("");
  const [conversationState, setConversationState] = useState("");
  const [city, setCity] = useState("");
  const [awb, setAwb] = useState("");
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [refreshVersion, setRefreshVersion] = useState(0);

  useEffect(() => {
    let active = true;
    api.get<PageResponse<NdrItem>>("/api/ops/ndr", {
        params: {
          status: status || undefined,
          reason: reason || undefined,
          paymentMode: paymentMode || undefined,
          conversationState: conversationState || undefined,
          city: city || undefined,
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
  }, [status, reason, paymentMode, conversationState, city, awb, page, refreshVersion]);

  function refresh() {
    setLoading(true);
    setRefreshVersion((version) => version + 1);
  }

  function resetFilters() {
    setStatus("");
    setReason("");
    setPaymentMode("");
    setConversationState("");
    setCity("");
    setAwb("");
    setPage(0);
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="eyebrow">DELIVERY EXCEPTIONS</p>
        <h1 className="page-title">NDR shipments</h1>
        <p className="mt-1 text-sm text-slate-500">
          Search and filter non-delivery reports across your shipments.
        </p>
      </div>
      <section className="panel p-4 sm:p-5">
        <div className="mb-4 flex items-center gap-2 text-sm font-semibold text-slate-700">
          <SlidersHorizontal className="size-4 text-slate-400" />
          Filters
        </div>
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-6">
          <label className="relative">
            <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400" />
            <input
              className="field pl-9"
              value={awb}
              onChange={(event) => {
                setAwb(event.target.value);
                setPage(0);
              }}
              placeholder="Search AWB"
              aria-label="Search by AWB"
            />
          </label>
          <select className="field" value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            <option value="">All NDR statuses</option>
            <option value="OPEN">Open</option>
            <option value="CLOSED">Closed</option>
          </select>
          <input
            className="field"
            value={reason}
            onChange={(e) => { setReason(e.target.value); setPage(0); }}
            placeholder="Reason code"
            aria-label="Filter by reason"
          />
          <select className="field" value={paymentMode} onChange={(e) => { setPaymentMode(e.target.value); setPage(0); }}>
            <option value="">All payment modes</option>
            <option value="COD">COD</option>
            <option value="PREPAID">Prepaid</option>
          </select>
          <select className="field" value={conversationState} onChange={(e) => { setConversationState(e.target.value); setPage(0); }}>
            <option value="">All conversation states</option>
            {["INITIATED", "AWAITING_CUSTOMER", "COLLECTING_INFORMATION", "AWAITING_CONFIRMATION", "EXECUTING_ACTION", "ACTION_UNKNOWN", "HUMAN_HANDOFF", "RESOLVED", "CLOSED", "OPTED_OUT"].map((item) => (
              <option key={item} value={item}>{item.replaceAll("_", " ")}</option>
            ))}
          </select>
          <input
            className="field"
            value={city}
            onChange={(e) => { setCity(e.target.value); setPage(0); }}
            placeholder="City"
            aria-label="Filter by city"
          />
        </div>
        <div className="mt-3 flex justify-end">
          <button className="button button-quiet" onClick={resetFilters}>Clear filters</button>
        </div>
      </section>

      {error && <ErrorState message={error} onRetry={refresh} />}
      <section className="panel overflow-hidden">
        {loading && !data ? (
          <div className="p-5"><LoadingState label="Loading NDR shipments…" /></div>
        ) : data?.content.length ? (
          <>
            <div className="overflow-x-auto">
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Shipment / customer</th><th>NDR ID</th><th>Reason</th><th>City</th><th>Payment</th><th>NDR status</th><th>Conversation</th><th />
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((item) => (
                    <tr key={item.ndrId}>
                      <td><span className="font-semibold text-slate-800">{item.awb}</span><span className="mt-1 block text-xs text-slate-500">{item.customerName || "—"}</span></td>
                      <td><span className="font-mono text-xs">{item.ndrId}</span></td>
                      <td><span className="pill pill-slate">{item.reason || "Unspecified"}</span></td>
                      <td>{item.city || "—"}</td>
                      <td>{item.paymentMode || "—"}</td>
                      <td><NdrStatusBadge status={item.status} /></td>
                      <td><span className={`pill ${item.conversationState === "RESOLVED" ? "pill-green" : "pill-blue"}`}>{item.conversationState?.replaceAll("_", " ") || "No conversation"}</span></td>
                      <td className="text-right">
                        <div className="flex items-center justify-end gap-3">
                          <button className="text-sm font-semibold text-slate-600 hover:text-slate-900" onClick={() => setSelected(item)}>Details</button>
                          {item.conversationId !== null ? (
                            <Link href={`/conversations/${item.conversationId}`} className="text-sm font-semibold text-blue-700 hover:text-blue-900">Conversation</Link>
                          ) : <span className="text-xs text-slate-400">No conversation</span>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-4">
              <span className="text-sm text-slate-500">
                {data.totalElements.toLocaleString()} results · Page {data.page + 1} of {Math.max(data.totalPages, 1)}
              </span>
              <div className="flex gap-2">
                <button className="button button-secondary" disabled={page === 0 || loading} onClick={() => setPage((value) => value - 1)}>Previous</button>
                <button className="button button-secondary" disabled={page + 1 >= data.totalPages || loading} onClick={() => setPage((value) => value + 1)}>Next</button>
              </div>
            </div>
          </>
        ) : !loading ? (
          <EmptyState title="No shipments found" description="Try changing or clearing the filters." />
        ) : <div className="p-5"><LoadingState /></div>}
      </section>
      {selected && (
        <NdrDetailsDrawer
          key={selected.ndrId}
          ndrId={selected.ndrId}
          conversationId={selected.conversationId}
          onClose={() => setSelected(null)}
        />
      )}
    </div>
  );
}
