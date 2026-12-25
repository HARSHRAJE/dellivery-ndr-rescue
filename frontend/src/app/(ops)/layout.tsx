import { Suspense } from "react";
import { AppShell } from "@/components/ops/app-shell";

export default function OpsLayout({
  children,
}: Readonly<{ children: React.ReactNode }>) {
  return (
    <Suspense
      fallback={
        <div className="grid min-h-screen place-items-center text-sm text-slate-500">
          Loading evaluator view…
        </div>
      }
    >
      <AppShell>{children}</AppShell>
    </Suspense>
  );
}
