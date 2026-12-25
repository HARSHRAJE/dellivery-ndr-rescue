"use client";

import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { api, getErrorMessage } from "@/lib/api";
import type { EvaluatorConversation } from "@/types/ops";

export default function EvaluatorConversationPage() {
  const { ndrId } = useParams<{ ndrId: string }>();
  const [conversation, setConversation] = useState<EvaluatorConversation | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get<EvaluatorConversation>(
      `/api/evaluator/ndr/${encodeURIComponent(ndrId)}/conversation`,
    )
      .then((response) => {
        if (active) {
          setConversation(response.data);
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

  if (loading) return <LoadingState label="Loading redacted conversation…" />;
  if (error || !conversation) {
    return <ErrorState message={error || "Conversation not found."} />;
  }

  return (
    <div className="space-y-6">
      <Link
        href="/evaluator/ndr"
        className="text-sm font-semibold text-slate-500 hover:text-slate-900"
      >
        ← Back to NDR records
      </Link>
      <div>
        <p className="eyebrow">REDACTED CONVERSATION</p>
        <h1 className="page-title">NDR {conversation.ndrId}</h1>
        <div className="mt-2 flex flex-wrap gap-2">
          <span className="pill pill-blue">{conversation.state.replaceAll("_", " ")}</span>
          {conversation.language && (
            <span className="pill pill-slate">Language: {conversation.language}</span>
          )}
          {conversation.humanTakeover && (
            <span className="pill pill-amber">Human takeover</span>
          )}
        </div>
      </div>

      <div className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900">
        Message text is redacted for customer names, phone numbers, addresses,
        postal codes, and shipment tracking numbers. This view is read-only.
      </div>

      <section className="panel p-5">
        <h2 className="section-title">Conversation</h2>
        {conversation.messages.length ? (
          <ol className="mt-5 space-y-4">
            {conversation.messages.map((message, index) => {
              const isCustomer = message.sender === "CUSTOMER";
              return (
                <li
                  key={`${message.createdAt}-${index}`}
                  className={`flex ${isCustomer ? "justify-start" : "justify-end"}`}
                >
                  <article
                    className={`max-w-[85%] rounded-2xl px-4 py-3 ${
                      isCustomer
                        ? "rounded-tl-md bg-slate-100 text-slate-800"
                        : "rounded-tr-md bg-blue-600 text-white"
                    }`}
                  >
                    <div className="mb-1 flex justify-between gap-5 text-[10px] font-bold uppercase">
                      <span>{message.sender}</span>
                      <time>{new Date(message.createdAt).toLocaleString()}</time>
                    </div>
                    <p className="whitespace-pre-wrap text-sm leading-6">{message.text}</p>
                  </article>
                </li>
              );
            })}
          </ol>
        ) : (
          <div className="mt-4">
            <EmptyState title="No messages" description="No conversation messages are available." />
          </div>
        )}
      </section>

      <section className="panel p-5">
        <h2 className="section-title">AI decisions and action outcomes</h2>
        {conversation.actions.length ? (
          <ol className="mt-5 space-y-3">
            {conversation.actions.map((action, index) => (
              <li
                key={`${action.actionType}-${action.createdAt}-${index}`}
                className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-3 last:border-0"
              >
                <div>
                  <p className="text-sm font-semibold">
                    {action.actionType.replaceAll("_", " ")}
                  </p>
                  <time className="text-xs text-slate-500">
                    {new Date(action.createdAt).toLocaleString()}
                  </time>
                </div>
                <span className="pill pill-slate">{action.status}</span>
              </li>
            ))}
          </ol>
        ) : (
          <div className="mt-4">
            <EmptyState
              title="No actions recorded"
              description="No AI-proposed or confirmed actions are associated with this conversation."
            />
          </div>
        )}
      </section>
    </div>
  );
}
