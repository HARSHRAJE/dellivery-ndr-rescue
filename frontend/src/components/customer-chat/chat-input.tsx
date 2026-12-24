"use client";

import { type FormEvent } from "react";

export function ChatInput({
  value,
  onChange,
  onSubmit,
  disabled,
  saving,
}: {
  value: string;
  onChange: (value: string) => void;
  onSubmit: (event: FormEvent<HTMLFormElement>) => void;
  disabled: boolean;
  saving: boolean;
}) {
  return (
    <form onSubmit={onSubmit} className="border-t border-slate-100 bg-white p-4 sm:p-5">
      <label className="sr-only" htmlFor="customer-message">
        Your message
      </label>
      <div className="flex items-end gap-2">
        <textarea
          id="customer-message"
          className="field min-h-12 flex-1 resize-y"
          value={value}
          onChange={(event) => onChange(event.target.value)}
          placeholder="Type your message…"
          maxLength={2000}
          rows={1}
          disabled={disabled || saving}
        />
        <button
          className="button button-primary"
          type="submit"
          disabled={disabled || saving || !value.trim()}
        >
          {saving ? "Sending…" : "Send"}
        </button>
      </div>
    </form>
  );
}
