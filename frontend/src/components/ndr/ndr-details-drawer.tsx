"use client";

import { AlertCircle, ArrowUpRight, MapPin, Phone, X } from "lucide-react";
import Link from "next/link";
import { useEffect, useState } from "react";
import { NdrStatusBadge } from "@/components/ndr/ndr-status-badge";
import { OpsChatLinkPanel } from "@/components/customer-chat/ops-chat-link-panel";
import { api, getErrorMessage } from "@/lib/api";
import type { CustomerChatLinkInfo } from "@/types/customer-chat";
import type { NdrDetails } from "@/types/ndr";

function DetailField({ label, value }: { label: string; value: string | number | null }) {
  return (
    <div className="min-w-0">
      <dt className="text-[10px] font-bold uppercase tracking-[0.12em] text-slate-400">{label}</dt>
      <dd className="mt-1 break-words text-sm font-medium text-slate-800">{value ?? "—"}</dd>
    </div>
  );
}

export function NdrDetailsDrawer({
  ndrId,
  conversationId,
  onClose,
}: {
  ndrId: string;
  conversationId: number | null;
  onClose: () => void;
}) {
  const notCreatedChatLink: CustomerChatLinkInfo = {
    chatUrl: null,
    linkStatus: "NOT_CREATED",
    notificationStatus: "NOT_CREATED",
    expiresAt: null,
  };
  const [details, setDetails] = useState<NdrDetails | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [chatLinkInfo, setChatLinkInfo] = useState<CustomerChatLinkInfo | null>(null);
  const [chatLinkLoading, setChatLinkLoading] = useState(conversationId !== null);
  const [chatLinkError, setChatLinkError] = useState("");

  useEffect(() => {
    let active = true;
    api.get<NdrDetails>(`/api/ndr/${encodeURIComponent(ndrId)}`)
      .then((response) => {
        if (active) {
          setDetails(response.data);
          setError("");
        }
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
  }, [ndrId]);

  useEffect(() => {
    if (conversationId === null) return;
    let active = true;
    api.get<CustomerChatLinkInfo>(
      `/api/ops/customer-chat-links/conversations/${conversationId}`,
    )
      .then((response) => {
        if (active) {
          setChatLinkInfo(response.data);
          setChatLinkError("");
        }
      })
      .catch((requestError: unknown) => {
        if (active) setChatLinkError(getErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setChatLinkLoading(false);
      });
    return () => {
      active = false;
    };
  }, [conversationId]);

  useEffect(() => {
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === "Escape") onClose();
    }
    window.addEventListener("keydown", closeOnEscape);
    return () => window.removeEventListener("keydown", closeOnEscape);
  }, [onClose]);

  return (
    <div className="fixed inset-0 z-50 flex justify-end">
      <button
        className="absolute inset-0 cursor-default bg-slate-950/40"
        aria-label="Close NDR details"
        onClick={onClose}
      />
      <aside
        className="relative flex h-full w-full max-w-xl flex-col overflow-y-auto bg-white shadow-2xl"
        role="dialog"
        aria-modal="true"
        aria-labelledby="ndr-details-title"
      >
        <div className="sticky top-0 z-10 flex items-start justify-between border-b border-slate-100 bg-white px-6 py-5">
          <div>
            <p className="eyebrow">NDR DETAILS</p>
            <h2 id="ndr-details-title" className="mt-1 text-xl font-bold tracking-tight text-slate-900">
              {details?.awb ?? "Shipment"}
            </h2>
            {details && <p className="mt-1 text-xs text-slate-500">NDR ID: {details.ndrId}</p>}
          </div>
          <button className="rounded-lg p-2 text-slate-500 hover:bg-slate-100" aria-label="Close" onClick={onClose}>
            <X className="size-5" />
          </button>
        </div>

        {loading ? (
          <div className="p-6 text-sm text-slate-500">Loading NDR details…</div>
        ) : error ? (
          <div className="m-6 flex items-start gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-700" role="alert">
            <AlertCircle className="mt-0.5 size-4 shrink-0" />
            {error}
          </div>
        ) : details ? (
          <div className="space-y-6 p-6">
            <div className="flex items-center justify-between">
              <span className="pill pill-slate">{(details.reasonCode || "Unspecified").replaceAll("_", " ")}</span>
              <NdrStatusBadge status={details.status} />
            </div>

            <section>
              <h3 className="mb-3 text-sm font-bold text-slate-800">Delivery attempt</h3>
              <dl className="grid grid-cols-2 gap-4 rounded-xl border border-slate-100 bg-slate-50 p-4">
                <DetailField label="Attempt number" value={details.attemptNo} />
                <DetailField label="Attempted at" value={details.attemptedAt} />
                <DetailField label="Courier remark" value={details.courierRemark} />
                <DetailField label="Brand" value={details.brand} />
              </dl>
            </section>

            <section>
              <h3 className="mb-3 text-sm font-bold text-slate-800">Customer and payment</h3>
              <dl className="grid grid-cols-2 gap-4 rounded-xl border border-slate-100 p-4">
                <DetailField label="Customer" value={details.customerName} />
                <DetailField label="Language" value={details.preferredLanguage} />
                <DetailField label="Payment mode" value={details.paymentMode} />
                <DetailField label="COD amount" value={details.codAmount ? `₹${details.codAmount}` : null} />
              </dl>
              {details.customerPhone && (
                <a className="mt-3 inline-flex items-center gap-2 text-sm font-semibold text-blue-700 hover:text-blue-900" href={`tel:${details.customerPhone}`}>
                  <Phone className="size-4" /> {details.customerPhone}
                </a>
              )}
            </section>

            <section>
              <h3 className="mb-3 flex items-center gap-2 text-sm font-bold text-slate-800">
                <MapPin className="size-4 text-slate-400" /> Delivery address
              </h3>
              <address className="rounded-xl border border-slate-100 p-4 text-sm not-italic leading-6 text-slate-600">
                {details.addressLine1 || "Address unavailable"}
                {(details.city || details.pincode) && (
                  <span className="block">{[details.city, details.pincode].filter(Boolean).join(" - ")}</span>
                )}
              </address>
            </section>

            <OpsChatLinkPanel
              linkInfo={conversationId === null ? notCreatedChatLink : chatLinkInfo}
              loading={chatLinkLoading}
              error={chatLinkError}
            />

            {conversationId !== null && (
              <Link className="button button-primary w-full justify-center" href={`/conversations/${conversationId}`}>
                Open associated conversation <ArrowUpRight className="size-4" />
              </Link>
            )}
          </div>
        ) : null}
      </aside>
    </div>
  );
}
