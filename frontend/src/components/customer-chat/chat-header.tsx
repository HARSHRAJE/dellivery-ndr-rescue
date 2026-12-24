import { MessageCircle } from "lucide-react";

export function ChatHeader({
  customerName,
  shipmentAwb,
}: {
  customerName: string | null;
  shipmentAwb: string;
}) {
  return (
    <header className="flex items-center gap-3 border-b border-slate-100 px-5 py-4">
      <span className="grid size-11 place-items-center rounded-full bg-blue-100 text-blue-700">
        <MessageCircle className="size-5" />
      </span>
      <div className="min-w-0 flex-1">
        <h1 className="font-semibold text-slate-900">Delivery Assistant</h1>
        <p className="text-xs text-slate-500">
          {customerName ? `Hello ${customerName}` : "Here to help with your delivery"}
        </p>
      </div>
      <div className="text-right">
        <span className="inline-flex items-center gap-1.5 text-xs font-medium text-emerald-700">
          <span className="size-1.5 rounded-full bg-emerald-500" />
          Online
        </span>
        <p className="mt-1 text-[10px] text-slate-400">AWB {shipmentAwb}</p>
      </div>
    </header>
  );
}
