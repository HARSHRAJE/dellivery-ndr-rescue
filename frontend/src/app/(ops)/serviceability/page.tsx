"use client";

import { Search } from "lucide-react";
import { FormEvent, useState } from "react";
import { checkPincodeServiceability } from "@/services/serviceabilityService";
import type {
  ServiceabilityRecord,
  ServiceabilityStatus,
} from "@/types/serviceability";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { getErrorMessage } from "@/lib/api";

function statusStyle(status: ServiceabilityStatus) {
  switch (status) {
    case "SERVICEABLE":
      return "pill-green";
    case "NOT_SERVICEABLE":
      return "pill-red";
    case "UNKNOWN":
      return "pill-amber";
  }
}

export default function ServiceabilityPage() {
  const [pincode, setPincode] = useState("");
  const [searchedPincode, setSearchedPincode] = useState("");
  const [records, setRecords] = useState<ServiceabilityRecord[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const normalized = pincode.trim();
    if (!/^[1-9]\d{5}$/.test(normalized)) {
      setError("Enter a valid six-digit Indian PIN code.");
      return;
    }

    setLoading(true);
    setError("");
    try {
      const result = await checkPincodeServiceability(normalized);
      setRecords(result);
      setSearchedPincode(normalized);
    } catch (requestError: unknown) {
      setError(getErrorMessage(requestError));
      setRecords([]);
      setSearchedPincode("");
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="eyebrow">SERVICEABILITY</p>
        <h1 className="page-title">PIN Code Serviceability</h1>
        <p className="mt-1 text-sm text-slate-500">
          Read-only carrier delivery and payment availability lookup.
        </p>
      </div>

      <div className="rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
        These are demo and OPS-managed records, not verified courier coverage.
        The source is shown on every result.
      </div>

      <form className="panel flex flex-col gap-3 p-4 sm:flex-row" onSubmit={search}>
        <label className="min-w-0 flex-1">
          <span className="field-label">Search by six-digit PIN code</span>
          <input
            className="field mt-1"
            inputMode="numeric"
            maxLength={6}
            value={pincode}
            onChange={(event) => setPincode(event.target.value.replace(/\D/g, ""))}
            placeholder="e.g. 411001"
            aria-label="Search by PIN code"
          />
        </label>
        <button className="button button-primary self-end" type="submit" disabled={loading}>
          <Search className="size-4" />
          Search
        </button>
      </form>

      {error && <ErrorState message={error} />}
      {loading && <LoadingState label="Checking serviceability…" />}

      {searchedPincode && !loading && (
        <>
          <section className="panel overflow-hidden">
            <div className="border-b border-slate-100 px-5 py-4">
              <h2 className="section-title">Results for {searchedPincode}</h2>
            </div>
            {records.length ? (
              <div className="overflow-x-auto">
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>PIN code</th>
                      <th>Carrier</th>
                      <th>Status</th>
                      <th>COD</th>
                      <th>Prepaid</th>
                      <th>Source</th>
                      <th>Updated</th>
                    </tr>
                  </thead>
                  <tbody>
                    {records.map((record, index) => (
                      <tr key={`${record.pincode}-${record.carrierCode ?? "unknown"}-${index}`}>
                        <td className="font-mono">{record.pincode ?? searchedPincode}</td>
                        <td>{record.carrierCode ?? "—"}</td>
                        <td>
                          <span className={`pill ${statusStyle(record.status)}`}>
                            {record.status.replaceAll("_", " ")}
                          </span>
                        </td>
                        <td>{record.codAvailable ? "Yes" : "No"}</td>
                        <td>{record.prepaidAvailable ? "Yes" : "No"}</td>
                        <td><span className="pill pill-slate">{record.source}</span></td>
                        <td>{record.updatedAt ? new Date(record.updatedAt).toLocaleString() : "—"}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            ) : (
              <EmptyState
                title="No serviceability records"
                description="No public serviceability record is available for this PIN code."
              />
            )}
          </section>
        </>
      )}
    </div>
  );
}
