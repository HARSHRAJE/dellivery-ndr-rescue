"use client";

import type { ChatLanguage } from "@/types/customer-chat";

export function ChatLanguageSelector({
  value,
  onChange,
  disabled,
}: {
  value: ChatLanguage;
  onChange: (language: ChatLanguage) => void;
  disabled: boolean;
}) {
  return (
    <div className="border-t border-slate-100 bg-white px-4 pt-3 sm:px-5">
      <label
        className="mb-1 block text-xs font-medium text-slate-600"
        htmlFor="chat-language"
      >
        Chat language
      </label>
      <select
        className="field w-full"
        id="chat-language"
        value={value}
        disabled={disabled}
        onChange={(event) => {
          const language = event.currentTarget.value;
          if (language === "en" || language === "hi" || language === "ta") {
            onChange(language);
          }
        }}
      >
        <option value="en">English</option>
        <option value="hi">हिन्दी</option>
        <option value="ta">தமிழ்</option>
      </select>
    </div>
  );
}
