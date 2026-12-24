export function ChatStatus({ status }: { status: string }) {
  const normalized = status.toUpperCase();
  const message =
    normalized === "HUMAN_HANDOFF"
      ? "A delivery team member is reviewing your conversation."
      : normalized === "RESOLVED"
        ? "Your delivery request has been resolved."
        : normalized === "CLOSED" || normalized === "OPTED_OUT"
          ? "This conversation is closed."
          : normalized === "ACTION_UNKNOWN"
            ? "We’re checking the status of your request."
            : normalized === "EXECUTING_ACTION"
              ? "Your request is being processed."
              : "";

  if (!message) return null;
  return (
    <p className="border-t border-slate-100 bg-blue-50 px-5 py-3 text-center text-xs text-blue-800">
      {message}
    </p>
  );
}
