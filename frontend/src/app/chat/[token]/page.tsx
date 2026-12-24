import { Suspense } from "react";
import type { Metadata } from "next";
import { CustomerChatExperience } from "@/components/customer-chat/customer-chat-experience";

export const metadata: Metadata = {
  title: "Delivery Assistant | NDR Rescue",
  referrer: "no-referrer",
};

async function CustomerChatPageContent({
  params,
}: {
  params: Promise<{ token: string }>;
}) {
  const { token } = await params;
  return <CustomerChatExperience token={token} />;
}

export default function CustomerChatPage({
  params,
}: {
  params: Promise<{ token: string }>;
}) {
  return (
    <Suspense
      fallback={
        <main className="grid min-h-screen place-items-center bg-slate-50 text-sm text-slate-500">
          Loading your conversation…
        </main>
      }
    >
      <CustomerChatPageContent params={params} />
    </Suspense>
  );
}
