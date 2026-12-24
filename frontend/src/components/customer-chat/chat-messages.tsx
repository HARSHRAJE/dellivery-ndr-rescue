import type { CustomerChatMessage } from "@/types/customer-chat";

export function ChatMessages({ messages }: { messages: CustomerChatMessage[] }) {
  return (
    <ol
      className="flex-1 space-y-4 overflow-y-auto bg-slate-50/70 px-4 py-5 sm:px-6"
      aria-live="polite"
      aria-label="Conversation messages"
    >
      {messages.map((item, index) => {
        const fromCustomer = item.sender === "CUSTOMER";
        const fromOps = item.sender === "OPS";
        return (
          <li
            key={`${item.createdAt}-${item.sender}-${index}`}
            className={`flex ${fromCustomer ? "justify-end" : "justify-start"}`}
          >
            <div
              className={`max-w-[85%] rounded-2xl px-4 py-3 ${
                fromCustomer
                  ? "rounded-br-md bg-blue-600 text-white"
                  : fromOps
                    ? "rounded-bl-md border border-emerald-100 bg-white text-slate-800"
                    : "rounded-bl-md border border-slate-100 bg-white text-slate-800"
              }`}
            >
              <p
                className={`mb-1 text-[10px] font-semibold uppercase tracking-wide ${
                  fromCustomer ? "text-blue-100" : fromOps ? "text-emerald-700" : "text-slate-400"
                }`}
              >
                {fromCustomer ? "You" : fromOps ? "Delivery team" : "Delivery Assistant"}
              </p>
              <p className="whitespace-pre-wrap text-sm leading-6">{item.message}</p>
              <time
                className={`mt-2 block text-right text-[10px] ${
                  fromCustomer ? "text-blue-100" : "text-slate-400"
                }`}
                dateTime={item.createdAt}
              >
                {new Date(item.createdAt).toLocaleTimeString([], {
                  hour: "numeric",
                  minute: "2-digit",
                })}
              </time>
            </div>
          </li>
        );
      })}
    </ol>
  );
}
