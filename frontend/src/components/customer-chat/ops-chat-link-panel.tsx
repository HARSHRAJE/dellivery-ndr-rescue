"use client";

import { AlertCircle, Copy, ExternalLink, Link2 } from "lucide-react";
import { useState } from "react";
import type { CustomerChatLinkInfo } from "@/types/customer-chat";

export function OpsChatLinkPanel({
  linkInfo,
  loading,
  error,
}: {
  linkInfo: CustomerChatLinkInfo | null;
  loading: boolean;
  error: string;
}) {
  const [copyMessage, setCopyMessage] = useState("");

  async function copyLink() {
    if (!linkInfo?.chatUrl) return;
    try {
      await navigator.clipboard.writeText(linkInfo.chatUrl);
      setCopyMessage("Chat link copied.");
    } catch {
      setCopyMessage("Could not copy the chat link. Open it and copy the URL from your browser.");
    }
  }

  return (
    <section className="rounded-xl border border-slate-100 p-4">
      <h3 className="flex items-center gap-2 text-sm font-bold text-slate-800">
        <Link2 className="size-4 text-slate-400" /> Customer chat link
      </h3>
      {loading ? (
        <p className="mt-3 text-sm text-slate-500">Loading link status…</p>
      ) : error ? (
        <p className="mt-3 flex items-start gap-2 text-sm text-rose-700" role="alert">
          <AlertCircle className="mt-0.5 size-4 shrink-0" />
          {error}
        </p>
      ) : linkInfo ? (
        <>
          <dl className="mt-3 grid grid-cols-2 gap-3 text-xs">
            <div>
              <dt className="text-slate-400">Link status</dt>
              <dd className="mt-1 font-semibold text-slate-700">{linkInfo.linkStatus}</dd>
            </div>
            <div>
              <dt className="text-slate-400">Notification</dt>
              <dd className="mt-1 font-semibold text-slate-700">
                {linkInfo.notificationStatus === "DEMO_READY"
                  ? "Demo ready (not sent by SMS)"
                  : linkInfo.notificationStatus}
              </dd>
            </div>
          </dl>
          {linkInfo.chatUrl && (
            <div className="mt-3 space-y-3">
              <p className="break-all rounded-lg bg-slate-50 p-2 text-xs text-slate-600">
                {linkInfo.chatUrl}
              </p>
              <div className="flex flex-wrap gap-2">
                <button className="button button-secondary" type="button" onClick={() => void copyLink()}>
                  <Copy className="size-4" /> Copy Link
                </button>
                <a
                  className="button button-primary"
                  href={linkInfo.chatUrl}
                  target="_blank"
                  rel="noreferrer"
                >
                  <ExternalLink className="size-4" /> Open Customer Chat
                </a>
              </div>
              <p className="text-xs text-slate-500" aria-live="polite">
                {copyMessage}
              </p>
            </div>
          )}
          {linkInfo.expiresAt && (
            <p className="mt-3 text-[11px] text-slate-400">
              Expires {new Date(linkInfo.expiresAt).toLocaleString()}
            </p>
          )}
        </>
      ) : (
        <p className="mt-3 text-sm text-slate-500">Chat link status unavailable.</p>
      )}
    </section>
  );
}
