"use client";

import {
  ArrowLeft,
  Check,
  MapPin,
  MessageSquare,
  Phone,
  ShieldAlert,
  UserRound,
} from "lucide-react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { type FormEvent, useCallback, useEffect, useState } from "react";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { OpsChatLinkPanel } from "@/components/customer-chat/ops-chat-link-panel";
import { api, getErrorMessage } from "@/lib/api";
import type { CustomerChatLinkInfo } from "@/types/customer-chat";
import type { NdrDetails } from "@/types/ndr";
import type { ConversationDetail } from "@/types/ops";

export default function ConversationDetailPage() {
  const params = useParams<{ id: string }>();
  const id = params.id;
  const [conversation, setConversation] = useState<ConversationDetail | null>(null);
  const [chatLinkInfo, setChatLinkInfo] = useState<CustomerChatLinkInfo | null>(null);
  const [chatLinkLoading, setChatLinkLoading] = useState(true);
  const [chatLinkError, setChatLinkError] = useState("");
  const [shipmentDetails, setShipmentDetails] = useState<NdrDetails | null>(null);
  const [shipmentError, setShipmentError] = useState("");
  const [message, setMessage] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  const fetchConversation = useCallback(async (): Promise<ConversationDetail> => {
    const response = await api.get<ConversationDetail>(`/api/ops/conversations/${id}`);
    return response.data;
  }, [id]);

  useEffect(() => {
    let active = true;
    fetchConversation()
      .then((response) => {
        if (!active) return;
        setConversation(response);
        setError("");
        void api.get<CustomerChatLinkInfo>(
          `/api/ops/customer-chat-links/conversations/${id}`,
        )
          .then((chatResponse) => {
            if (active) {
              setChatLinkInfo(chatResponse.data);
              setChatLinkError("");
            }
          })
          .catch((requestError: unknown) => {
            if (active) setChatLinkError(getErrorMessage(requestError));
          })
          .finally(() => {
            if (active) setChatLinkLoading(false);
          });
        return api.get<NdrDetails>(`/api/ndr/${encodeURIComponent(response.ndrId)}`)
          .then((ndrResponse) => {
            if (active) {
              setShipmentDetails(ndrResponse.data);
              setShipmentError("");
            }
          })
          .catch((requestError: unknown) => {
            if (active) setShipmentError(getErrorMessage(requestError));
          });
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
  }, [fetchConversation, id]);

  async function load() {
    setLoading(true);
    setError("");
    try {
      setConversation(await fetchConversation());
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  async function updateTakeover(action: "takeover" | "resume") {
    setSaving(true);
    setError("");
    setNotice("");
    try {
      await api.post(`/api/ops/conversations/${id}/${action}`);
      setNotice(action === "takeover" ? "Human takeover enabled." : "AI handling resumed.");
      setConversation(await fetchConversation());
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  async function sendReply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!message.trim()) return;
    setSaving(true);
    setError("");
    setNotice("");
    try {
      await api.post(`/api/ops/conversations/${id}/messages`, { text: message.trim() });
      setMessage("");
      setNotice("Reply sent.");
      setConversation(await fetchConversation());
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  if (loading && !conversation) return <LoadingState label="Loading conversation…" />;
  if (!conversation) return <ErrorState message={error || "Conversation not found."} onRetry={() => void load()} />;

  return (
    <div className="space-y-6">
      <Link href="/conversations" className="inline-flex items-center gap-2 text-sm font-semibold text-slate-500 hover:text-slate-900">
        <ArrowLeft className="size-4" /> Back to conversations
      </Link>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="eyebrow">CONVERSATION #{conversation.conversationId}</p>
          <h1 className="page-title">{conversation.awb}</h1>
          <div className="mt-2 flex flex-wrap items-center gap-2">
            <span className="pill pill-blue">{conversation.state.replaceAll("_", " ")}</span>
            <span className="pill pill-slate">Language: {conversation.language}</span>
            {conversation.humanTakeover && <span className="pill pill-amber">Human takeover active</span>}
          </div>
        </div>
        {conversation.humanTakeover ? (
          <button className="button button-secondary" disabled={saving} onClick={() => void updateTakeover("resume")}>
            <Check className="size-4" /> Resume AI handling
          </button>
        ) : (
          <button className="button button-primary" disabled={saving} onClick={() => void updateTakeover("takeover")}>
            <UserRound className="size-4" /> Take over conversation
          </button>
        )}
      </div>
      {error && <ErrorState message={error} onRetry={() => void load()} />}
      {notice && <div className="notice-success" role="status">{notice}</div>}

      <div className="grid gap-5 xl:grid-cols-[1.5fr_0.85fr]">
        <section className="panel flex min-h-[560px] flex-col">
          <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-4">
            <MessageSquare className="size-4 text-blue-600" />
            <h2 className="font-semibold">Message history</h2>
          </div>
          <div className="flex-1 space-y-4 overflow-y-auto p-5">
            {conversation.messages.length ? conversation.messages.map((item) => {
              const isCustomer = item.sender === "CUSTOMER";
              return (
                <div key={item.id} className={`flex ${isCustomer ? "justify-start" : "justify-end"}`}>
                  <div className={`max-w-[85%] rounded-2xl px-4 py-3 ${isCustomer ? "rounded-tl-md bg-slate-100 text-slate-800" : "rounded-tr-md bg-blue-600 text-white"}`}>
                    <div className={`mb-1 flex items-center justify-between gap-5 text-[10px] font-bold uppercase tracking-wide ${isCustomer ? "text-slate-400" : "text-blue-100"}`}>
                      <span>{item.sender}</span><span>{new Date(item.createdAt).toLocaleString()}</span>
                    </div>
                    <p className="whitespace-pre-wrap text-sm leading-6">{item.text}</p>
                  </div>
                </div>
              );
            }) : <EmptyState title="No messages yet" description="Messages will appear here as the conversation progresses." />}
          </div>
          <form onSubmit={sendReply} className="border-t border-slate-100 p-4">
            {!conversation.humanTakeover && (
              <p className="mb-3 flex items-center gap-2 text-xs text-amber-700">
                <ShieldAlert className="size-4" /> Enable human takeover before replying.
              </p>
            )}
            <div className="flex gap-2">
              <textarea className="field min-h-[46px] flex-1 resize-y" value={message} onChange={(event) => setMessage(event.target.value)} placeholder="Write a reply…" maxLength={2000} disabled={!conversation.humanTakeover || saving} />
              <button className="button button-primary self-end" type="submit" disabled={!conversation.humanTakeover || !message.trim() || saving}>Send</button>
            </div>
          </form>
        </section>

        <div className="space-y-5">
          <section className="panel h-fit">
            <div className="border-b border-slate-100 px-5 py-4">
              <h2 className="font-semibold">Customer & shipment</h2>
              <p className="mt-1 text-xs text-slate-500">NDR #{conversation.ndrId}</p>
            </div>
            <div className="space-y-4 p-5">
              {shipmentDetails ? (
                <>
                  <dl className="grid grid-cols-2 gap-4">
                    <div>
                      <dt className="field-label">Customer</dt>
                      <dd className="mt-1 text-sm font-semibold">{shipmentDetails.customerName || "—"}</dd>
                    </div>
                    <div>
                      <dt className="field-label">Reason</dt>
                      <dd className="mt-1 text-sm">{(shipmentDetails.reasonCode || "Unspecified").replaceAll("_", " ")}</dd>
                    </div>
                    <div>
                      <dt className="field-label">Attempt</dt>
                      <dd className="mt-1 text-sm">{shipmentDetails.attemptNo ?? "—"}</dd>
                    </div>
                    <div>
                      <dt className="field-label">Payment</dt>
                      <dd className="mt-1 text-sm">
                        {shipmentDetails.paymentMode || "—"}
                        {shipmentDetails.codAmount ? ` · ₹${shipmentDetails.codAmount}` : ""}
                      </dd>
                    </div>
                  </dl>
                  {shipmentDetails.courierRemark && (
                    <div className="rounded-xl bg-slate-50 p-3">
                      <p className="field-label">Courier remark</p>
                      <p className="mt-1 text-sm text-slate-700">{shipmentDetails.courierRemark}</p>
                    </div>
                  )}
                  <details className="rounded-xl border border-slate-100 px-3 py-2.5">
                    <summary className="cursor-pointer text-xs font-semibold text-slate-600">
                      Contact and delivery address
                    </summary>
                    <div className="mt-3 space-y-3 text-sm text-slate-600">
                      {shipmentDetails.customerPhone && (
                        <a
                          className="flex items-center gap-2 text-blue-700 hover:text-blue-900"
                          href={`tel:${shipmentDetails.customerPhone}`}
                        >
                          <Phone className="size-4" /> {shipmentDetails.customerPhone}
                        </a>
                      )}
                      <p className="flex items-start gap-2">
                        <MapPin className="mt-0.5 size-4 shrink-0" />
                        <span>
                          {[
                            shipmentDetails.addressLine1,
                            shipmentDetails.city,
                            shipmentDetails.pincode,
                          ].filter(Boolean).join(", ") || "Address unavailable"}
                        </span>
                      </p>
                    </div>
                  </details>
                </>
              ) : shipmentError ? (
                <p className="text-sm text-rose-700" role="alert">{shipmentError}</p>
              ) : (
                <p className="text-sm text-slate-500">Loading shipment details…</p>
              )}
            </div>
          </section>
          <OpsChatLinkPanel
            linkInfo={chatLinkInfo}
            loading={chatLinkLoading}
            error={chatLinkError}
          />
          <section className="panel h-fit">
            <div className="border-b border-slate-100 px-5 py-4">
              <h2 className="font-semibold">Action timeline</h2>
              <p className="mt-1 text-xs text-slate-500">TMS writeback status for this conversation.</p>
            </div>
            <div className="p-5">
              {conversation.actions.length ? (
                <ol className="space-y-5">
                  {conversation.actions.map((action, index) => (
                    <li key={`${action.actionType}-${action.createdAt}-${index}`} className="relative flex gap-3">
                      {index < conversation.actions.length - 1 && <span className="absolute left-[11px] top-7 h-[calc(100%+4px)] w-px bg-slate-200" />}
                      <span className={`relative z-10 mt-0.5 size-6 rounded-full border-4 border-white ${action.status === "SUCCESS" ? "bg-emerald-500" : action.status === "UNKNOWN" ? "bg-amber-500" : action.status === "FAILED" ? "bg-rose-500" : "bg-blue-500"}`} />
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <p className="text-sm font-semibold">{action.actionType.replaceAll("_", " ")}</p>
                          <span className={`pill ${action.status === "SUCCESS" ? "pill-green" : action.status === "UNKNOWN" ? "pill-amber" : action.status === "FAILED" ? "pill-red" : "pill-blue"}`}>{action.status}</span>
                        </div>
                        <p className="mt-1 text-xs text-slate-500">{new Date(action.createdAt).toLocaleString()}</p>
                      </div>
                    </li>
                  ))}
                </ol>
              ) : <EmptyState title="No actions yet" description="Action requests and their confirmed TMS outcomes will show here." />}
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
