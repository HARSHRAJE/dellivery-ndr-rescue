"use client";

import {
  Activity,
  AlertTriangle,
  ArrowUpRight,
  LayoutDashboard,
  LogOut,
  Menu,
  MessageSquareText,
  MapPin,
  PackageSearch,
  X,
} from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useRouter } from "next/navigation";
import { useEffect, useState, useSyncExternalStore } from "react";

function subscribeToStorage(callback: () => void) {
  window.addEventListener("storage", callback);
  return () => window.removeEventListener("storage", callback);
}

function hasStoredToken() {
  return Boolean(window.localStorage.getItem("access_token"));
}

const navigation = [
  { href: "/dashboard", label: "Dashboard", icon: LayoutDashboard },
  { href: "/ndr", label: "NDR shipments", icon: PackageSearch },
  { href: "/conversations", label: "Conversations", icon: MessageSquareText },
  { href: "/actions", label: "Unknown actions", icon: AlertTriangle },
  { href: "/serviceability", label: "PIN serviceability", icon: MapPin },
];

export function AppShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const [menuOpen, setMenuOpen] = useState(false);
  const authenticated = useSyncExternalStore(subscribeToStorage, hasStoredToken, () => false);

  useEffect(() => {
    if (!authenticated) router.replace("/login");
  }, [authenticated, router]);

  return (
    <>
      {!authenticated && (
        <div className="fixed inset-0 z-[100] grid place-items-center bg-slate-50 text-sm text-slate-500">
          Loading OPS Console…
        </div>
      )}
      <div
        className="min-h-screen bg-slate-50 text-slate-900"
        aria-hidden={!authenticated}
        inert={!authenticated}
      >
        {menuOpen && (
          <button
            aria-label="Close navigation menu"
            className="fixed inset-0 z-30 bg-slate-950/40 lg:hidden"
            onClick={() => setMenuOpen(false)}
          />
        )}
        <aside
          className={`fixed inset-y-0 left-0 z-40 flex w-[260px] flex-col border-r border-slate-200 bg-white transition-transform lg:translate-x-0 ${
            menuOpen ? "translate-x-0" : "-translate-x-full"
          }`}
        >
          <div className="flex h-[76px] items-center justify-between border-b border-slate-100 px-6">
            <Link href="/dashboard" className="flex items-center gap-3">
              <span className="grid size-10 place-items-center rounded-xl bg-blue-600 text-white">
                <Activity className="size-5" />
              </span>
              <span>
                <span className="block text-sm font-bold tracking-tight">NDR Rescue</span>
                <span className="text-[10px] font-semibold tracking-[0.18em] text-slate-400">
                  OPS CONSOLE
                </span>
              </span>
            </Link>
            <button
              aria-label="Close navigation menu"
              className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 lg:hidden"
              onClick={() => setMenuOpen(false)}
            >
              <X className="size-5" />
            </button>
          </div>
          <nav className="flex-1 space-y-1 px-3 py-6">
            <p className="mb-3 px-3 text-[10px] font-bold uppercase tracking-[0.16em] text-slate-400">
              Workspace
            </p>
            {navigation.map(({ href, label, icon: Icon }) => {
              const active =
                pathname === href ||
                (href !== "/dashboard" && pathname.startsWith(`${href}/`));
              return (
                <Link
                  key={href}
                  href={href}
                  onClick={() => setMenuOpen(false)}
                  className={`flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition ${
                    active
                      ? "bg-blue-50 text-blue-700"
                      : "text-slate-600 hover:bg-slate-50 hover:text-slate-900"
                  }`}
                >
                  <Icon className="size-[18px]" />
                  {label}
                  {active && <ArrowUpRight className="ml-auto size-4 opacity-60" />}
                </Link>
              );
            })}
          </nav>
          <div className="border-t border-slate-100 p-4">
            <div className="flex items-center gap-3 rounded-xl bg-slate-50 p-3">
              <div className="grid size-9 place-items-center rounded-full bg-blue-100 text-xs font-bold text-blue-700">
                OP
              </div>
              <div className="min-w-0 flex-1">
                <p className="truncate text-sm font-semibold">OPS User</p>
                <p className="text-xs text-slate-500">Operations</p>
              </div>
              <button
                className="rounded-lg p-2 text-slate-500 hover:bg-white hover:text-slate-900"
                onClick={() => {
                  window.localStorage.removeItem("access_token");
                  router.push("/login");
                }}
                title="Log out"
                aria-label="Log out"
              >
                <LogOut className="size-4" />
              </button>
            </div>
          </div>
        </aside>

        <div className="min-h-screen lg:pl-[260px]">
          <header className="sticky top-0 z-20 flex h-[76px] items-center justify-between border-b border-slate-200 bg-white/95 px-4 backdrop-blur sm:px-7">
            <div className="flex items-center gap-3">
              <button
                aria-label="Open navigation menu"
                className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden"
                onClick={() => setMenuOpen(true)}
              >
                <Menu className="size-5" />
              </button>
              <div>
                <p className="text-xs font-medium text-slate-400">NDR RESCUE / OPS</p>
                <p className="text-sm font-semibold text-slate-800">
                  {navigation.find(({ href }) => pathname.startsWith(href))?.label ??
                    "Conversation"}
                </p>
              </div>
            </div>
            <span className="hidden items-center gap-2 rounded-full border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-700 sm:flex">
              <span className="size-1.5 rounded-full bg-emerald-500" />
              Ops workspace
            </span>
          </header>
          <main className="mx-auto w-full max-w-[1440px] px-4 py-6 sm:px-7 sm:py-8">
            {children}
          </main>
        </div>
      </div>
    </>
  );
}
