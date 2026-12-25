"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { NdrStatusBadge } from "@/components/ndr/ndr-status-badge";
import { api, getErrorMessage } from "@/lib/api";
import type { EvaluatorNdrItem, PageResponse } from "@/types/ops";

const PAGE_SIZE = 20;

export default function EvaluatorNdrPage() {
  const [data, setData] = useState<PageResponse<EvaluatorNdrItem> | null>(null);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get<PageResponse<EvaluatorNdrItem>>("/api/evaluator/ndr", {
      params: { page, size: PAGE_SIZE },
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
  }, [page]);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <p className="eyebrow">DELIVERY EXCEPTIONS</p>
          <h1 className="page-title">NDR records</h1>
          <p className="mt-1 text-sm text-slate-500">
            Review delivery outcomes without exposing customer contact or address data.
          </p>
        </div>
        {data && (
          <div className="rounded-xl border border-slate-200 bg-white px-4 py-3 text-right">
            <p className="text-xs font-medium text-slate-500">Total NDRs</p>
            <p className="text-2xl font-bold text-slate-900">
              {data.totalElements.toLocaleString()}
            </p>
          </div>
        )}
      </div>

      <div className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900">
        Customer names and phone numbers are masked. Addresses and shipment
        tracking numbers are not shown.
      </div>

      {error && <ErrorState message={error} />}
      <section className="panel overflow-hidden">
        {loading && !data ? (
          <div className="p-5"><LoadingState label="Loading NDR records…" /></div>
        ) : data?.content.length ? (
          <>
            <div className="overflow-x-auto">
              <table className="data-table min-w-[850px]">
                <thead>
                  <tr>
                    <th>NDR ID</th>
                    <th>Customer</th>
                    <th>Phone</th>
                    <th>Reason</th>
                    <th>Attempt</th>
                    <th>Status</th>
                    <th>Conversation</th>
                  </tr>
                </thead>
                <tbody>
                  {data.content.map((item) => (
                    <tr key={item.ndrId}>
                      <td className="font-mono text-xs">{item.ndrId}</td>
                      <td>{item.customerNameMasked}</td>
                      <td className="font-mono">{item.phoneNumberMasked}</td>
                      <td>{item.reason?.replaceAll("_", " ") ?? "Unspecified"}</td>
                      <td>{item.attemptNo ?? "—"}</td>
                      <td><NdrStatusBadge status={item.status} /></td>
                      <td>
                        {item.conversationState ? (
                          <Link
                            className="font-semibold text-blue-700 hover:text-blue-900"
                            href={`/evaluator/conversations/${encodeURIComponent(item.ndrId)}`}
                          >
                            {item.conversationState.replaceAll("_", " ")}
                          </Link>
                        ) : (
                          <span className="text-slate-400">Not started</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-5 py-4">
              <span className="text-sm text-slate-500">
                {data.totalElements.toLocaleString()} records · Page {data.page + 1} of{" "}
                {Math.max(data.totalPages, 1)}
              </span>
              <div className="flex gap-2">
                <button
                  className="button button-secondary"
                  disabled={page === 0 || loading}
                  onClick={() => {
                    setLoading(true);
                    setPage((current) => current - 1);
                  }}
                >
                  Previous
                </button>
                <button
                  className="button button-secondary"
                  disabled={page + 1 >= data.totalPages || loading}
                  onClick={() => {
                    setLoading(true);
                    setPage((current) => current + 1);
                  }}
                >
                  Next
                </button>
              </div>
            </div>
          </>
        ) : !loading ? (
          <EmptyState
            title="No NDR records found"
            description="Records will appear when NDR events are received."
          />
        ) : (
          <div className="p-5"><LoadingState /></div>
        )}
      </section>
    </div>
  );
}
