export function NdrStatusBadge({ status }: { status: string }) {
  const tone =
    status.toUpperCase() === "OPEN" ? "pill-amber" : "pill-slate";
  return <span className={`pill ${tone}`}>{status.replaceAll("_", " ")}</span>;
}
