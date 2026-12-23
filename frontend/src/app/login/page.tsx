"use client";

import { Activity, ArrowRight, LockKeyhole } from "lucide-react";
import { useRouter } from "next/navigation";
import { type FormEvent, useState } from "react";
import { login } from "@/lib/auth";
import { getErrorMessage } from "@/lib/api";

export default function LoginPage() {
  const router = useRouter();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setSubmitting(true);
    try {
      await login(username.trim(), password);
      router.push("/dashboard");
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setSubmitting(false);
    }
  }

  return (
    <main className="grid min-h-screen bg-white lg:grid-cols-[1.05fr_0.95fr]">
      <section className="relative hidden overflow-hidden bg-slate-950 px-12 py-14 text-white lg:flex lg:flex-col lg:justify-between xl:px-20">
        <div className="absolute -right-36 -top-32 size-[520px] rounded-full border border-white/10" />
        <div className="absolute -right-16 -top-12 size-[360px] rounded-full border border-white/10" />
        <div className="absolute bottom-[-130px] left-[-90px] size-[400px] rounded-full bg-blue-600/30 blur-3xl" />
        <div className="relative flex items-center gap-3">
          <span className="grid size-11 place-items-center rounded-xl bg-blue-500">
            <Activity className="size-6" />
          </span>
          <div>
            <p className="font-bold tracking-tight">NDR Rescue</p>
            <p className="text-[10px] font-semibold tracking-[0.18em] text-slate-400">OPS CONSOLE</p>
          </div>
        </div>
        <div className="relative max-w-lg pb-12">
          <p className="mb-5 text-xs font-bold tracking-[0.2em] text-blue-300">DELIVERY EXCEPTION OPERATIONS</p>
          <h1 className="text-5xl font-semibold leading-[1.12] tracking-tight">
            Every delivery deserves another chance.
          </h1>
          <p className="mt-6 max-w-md text-base leading-7 text-slate-300">
            Monitor non-delivery reports, support customers, and safely track every TMS action from one workspace.
          </p>
        </div>
        <p className="relative text-xs text-slate-500">Secure access for authorized operations staff.</p>
      </section>

      <section className="flex items-center justify-center px-5 py-12 sm:px-10">
        <div className="w-full max-w-[410px]">
          <div className="mb-10 flex items-center gap-3 lg:hidden">
            <span className="grid size-10 place-items-center rounded-xl bg-blue-600 text-white"><Activity className="size-5" /></span>
            <div><p className="font-bold">NDR Rescue</p><p className="text-[10px] font-semibold tracking-[0.18em] text-slate-400">OPS CONSOLE</p></div>
          </div>
          <div className="mb-8">
            <span className="grid size-12 place-items-center rounded-2xl bg-blue-50 text-blue-700"><LockKeyhole className="size-5" /></span>
            <h2 className="mt-6 text-3xl font-bold tracking-tight text-slate-900">Welcome back</h2>
            <p className="mt-2 text-sm text-slate-500">Sign in with your OPS credentials to continue.</p>
          </div>
          <form onSubmit={submit} className="space-y-5">
            <label className="field-label">
              Username
              <input className="field mt-2" autoComplete="username" required value={username} onChange={(event) => setUsername(event.target.value)} />
            </label>
            <label className="field-label">
              Password
              <input className="field mt-2" type="password" autoComplete="current-password" required value={password} onChange={(event) => setPassword(event.target.value)} />
            </label>
            {error && <p className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700" role="alert">{error}</p>}
            <button type="submit" className="button button-primary w-full justify-center py-3" disabled={submitting}>
              {submitting ? "Signing in…" : "Sign in"}
              {!submitting && <ArrowRight className="size-4" />}
            </button>
          </form>
          <p className="mt-6 text-center text-xs leading-5 text-slate-400">
            Access is restricted to authorized OPS users. Your session uses the backend JWT and expires automatically.
          </p>
        </div>
      </section>
    </main>
  );
}
