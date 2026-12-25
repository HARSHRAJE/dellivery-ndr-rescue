"use client";

import { AlertCircle, LoaderCircle } from "lucide-react";
import { type FormEvent, useCallback, useEffect, useState } from "react";
import { ChatHeader } from "@/components/customer-chat/chat-header";
import { ChatInput } from "@/components/customer-chat/chat-input";
import { ChatLanguageSelector } from "@/components/customer-chat/chat-language-selector";
import { ChatMessages } from "@/components/customer-chat/chat-messages";
import { ChatStatus } from "@/components/customer-chat/chat-status";
import {
  loadCustomerChat,
  loadCustomerMessages,
  sendCustomerMessage,
} from "@/services/customerChatService";
import { getErrorMessage } from "@/lib/api";
import type {
  ChatLanguage,
  CustomerChat,
  CustomerChatMessage,
} from "@/types/customer-chat";

const stoppedStatuses = new Set([
  "CLOSED",
  "OPTED_OUT",
  "RESOLVED",
  "ACTION_UNKNOWN",
  "EXECUTING_ACTION",
]);

function chatErrorMessage(error: unknown) {
  if (
    typeof error === "object" &&
    error !== null &&
    "response" in error &&
    typeof error.response === "object" &&
    error.response !== null &&
    "status" in error.response &&
    (error.response.status === 404 || error.response.status === 410)
  ) {
    return "This chat link is invalid, expired, or has been revoked.";
  }
  return getErrorMessage(error);
}

export function CustomerChatExperience({ token }: { token: string }) {
  const [chat, setChat] = useState<CustomerChat | null>(null);
  const [messages, setMessages] = useState<CustomerChatMessage[]>([]);
  const [preferredLanguage, setPreferredLanguage] = useState<ChatLanguage>("en");
  const [message, setMessage] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  const refreshMessages = useCallback(async () => {
    const result = await loadCustomerMessages(token);
    setMessages(result);
  }, [token]);

  useEffect(() => {
    let active = true;
    loadCustomerChat(token)
      .then((result) => {
        if (!active) return;
        setChat(result);
        setMessages(result.messages);
        setPreferredLanguage(result.preferredLanguage ?? "en");
        setError("");
      })
      .catch((requestError: unknown) => {
        if (active) setError(chatErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    const pollId = window.setInterval(() => {
      void refreshMessages().catch((requestError: unknown) => {
        if (active) setError(chatErrorMessage(requestError));
      });
    }, 5000);

    return () => {
      active = false;
      window.clearInterval(pollId);
    };
  }, [refreshMessages, token]);

  async function submitMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const value = message.trim();
    if (!value || saving) return;
    setSaving(true);
    setError("");
    try {
      const result = await sendCustomerMessage(token, value, preferredLanguage);
      setChat(result);
      setMessages(result.messages);
      setPreferredLanguage(result.preferredLanguage ?? "en");
      setMessage("");
    } catch (requestError) {
      setError(chatErrorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  if (loading) {
    return (
      <div className="grid min-h-screen place-items-center text-sm text-slate-500">
        <span className="inline-flex items-center gap-2">
          <LoaderCircle className="size-4 animate-spin" /> Loading your conversation…
        </span>
      </div>
    );
  }

  if (!chat) {
    return (
      <main className="grid min-h-screen place-items-center bg-slate-50 p-5">
        <div className="panel max-w-md p-6 text-center">
          <AlertCircle className="mx-auto size-8 text-rose-600" />
          <h1 className="mt-3 text-lg font-bold text-slate-900">Chat link unavailable</h1>
          <p className="mt-2 text-sm text-slate-600">
            {error || "This customer chat link could not be validated."}
          </p>
        </div>
      </main>
    );
  }

  const disabled = stoppedStatuses.has(chat.conversationStatus.toUpperCase());

  return (
    <main className="min-h-screen bg-slate-50 px-3 py-6 sm:px-6 sm:py-10">
      <section className="panel mx-auto flex h-[min(800px,calc(100vh-3rem))] max-w-2xl flex-col overflow-hidden">
        <ChatHeader customerName={chat.customerName} shipmentAwb={chat.shipmentAwb} />
        {error && (
          <div className="flex items-center gap-2 border-b border-rose-100 bg-rose-50 px-5 py-3 text-sm text-rose-700" role="alert">
            <AlertCircle className="size-4 shrink-0" />
            {error}
          </div>
        )}
        <ChatMessages messages={messages} />
        <ChatStatus status={chat.conversationStatus} />
        <ChatLanguageSelector
          value={preferredLanguage}
          onChange={setPreferredLanguage}
          disabled={saving}
        />
        <ChatInput
          value={message}
          onChange={setMessage}
          onSubmit={submitMessage}
          disabled={disabled}
          saving={saving}
        />
      </section>
    </main>
  );
}
