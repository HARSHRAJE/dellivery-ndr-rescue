"use client";

import { Check, Search } from "lucide-react";
import { FormEvent, useMemo, useState } from "react";
import {
  checkPincodeServiceability,
  updatePincodeServiceability,
} from "@/services/serviceabilityService";
import type {
  ServiceabilityRecord,
  ServiceabilityStatus,
} from "@/types/serviceability";
import { EmptyState, ErrorState, LoadingState } from "@/components/ops/page-state";
import { getErrorMessage } from "@/lib/api";

const DEMO_CARRIER = "DEMO_COURIER";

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
  const [carrierCode, setCarrierCode] = useState(DEMO_CARRIER);
  const [status, setStatus] = useState<ServiceabilityStatus>("SERVICEABLE");
  const [codAvailable, setCodAvailable] = useState(false);
  const [prepaidAvailable, setPrepaidAvailable] = useState(true);
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const carriers = useMemo(
    () => [...new Set(records.flatMap((record) => record.carrierCode ?? []))],
    [records],
  );

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const normalized = pincode.trim();
    if (!/^[1-9]\d{5}$/.test(normalized)) {
      setError("Enter a valid six-digit Indian PIN code.");
      setSuccess("");
      return;
    }

    setLoading(true);
    setError("");
    setSuccess("");
    try {
      const result = await checkPincodeServiceability(normalized);
      setRecords(result);
      setSearchedPincode(normalized);
      const firstRecord = result.find((record) => record.carrierCode);
      const selected = firstRecord?.carrierCode ?? DEMO_CARRIER;
      setCarrierCode(selected);
      setStatus(
        firstRecord?.status === "NOT_SERVICEABLE"
          ? "NOT_SERVICEABLE"
          : "SERVICEABLE",
      );
      setCodAvailable(firstRecord?.codAvailable ?? false);
      setPrepaidAvailable(firstRecord?.prepaidAvailable ?? true);
    } catch (requestError: unknown) {
      setError(getErrorMessage(requestError));
      setRecords([]);
      setSearchedPincode("");
    } finally {
      setLoading(false);
    }
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!searchedPincode || !carrierCode) return;

    setSaving(true);
    setError("");
    setSuccess("");
    try {
      const updated = await updatePincodeServiceability(
        searchedPincode,
        carrierCode,
        {
          serviceable: status === "SERVICEABLE",
          codAvailable: status === "SERVICEABLE" && codAvailable,
          prepaidAvailable: status === "SERVICEABLE" && prepaidAvailable,
        },
      );
      setRecords((current) => [
        ...current.filter((record) => record.carrierCode !== updated.carrierCode),
        updated,
      ].sort((left, right) =>
        (left.carrierCode ?? "").localeCompare(right.carrierCode ?? ""),
      ));
      setSuccess("Serviceability record saved as OPS_MANAGED.");
    } catch (requestError: unknown) {
      setError(getErrorMessage(requestError));
    } finally {
      setSaving(false);
    }
  }

  function chooseCarrier(value: string) {
    setCarrierCode(value);
    const record = records.find((item) => item.carrierCode === value);
    if (record) {
      setStatus(record.status === "NOT_SERVICEABLE" ? "NOT_SERVICEABLE" : "SERVICEABLE");
      setCodAvailable(record.codAvailable);
      setPrepaidAvailable(record.prepaidAvailable);
    } else {
      setStatus("SERVICEABLE");
      setCodAvailable(false);
      setPrepaidAvailable(true);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <p className="eyebrow">OPERATIONS</p>
        <h1 className="page-title">PIN Code Serviceability</h1>
        <p className="mt-1 text-sm text-slate-500">
          Review and maintain carrier-specific delivery and payment availability.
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
      {success && <div className="notice-success" role="status">{success}</div>}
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
                description="Search a PIN code to see carrier records or add an OPS-managed record."
              />
            )}
          </section>

          <form className="panel max-w-2xl space-y-5 p-5" onSubmit={save}>
            <div>
              <h2 className="section-title">Update serviceability</h2>
              <p className="mt-1 text-xs text-slate-500">
                Saving creates or updates an OPS_MANAGED record for {searchedPincode}.
              </p>
            </div>
            <label>
              <span className="field-label">Carrier</span>
              <select
                className="field mt-1"
                value={carrierCode}
                onChange={(event) => chooseCarrier(event.target.value)}
              >
                {[...new Set([DEMO_CARRIER, ...carriers])].map((carrier) => (
                  <option key={carrier} value={carrier}>{carrier}</option>
                ))}
              </select>
            </label>
            <label>
              <span className="field-label">Serviceability status</span>
              <select
                className="field mt-1"
                value={status}
                onChange={(event) => {
                  const nextStatus = event.target.value as ServiceabilityStatus;
                  setStatus(nextStatus);
                  if (nextStatus !== "SERVICEABLE") {
                    setCodAvailable(false);
                    setPrepaidAvailable(false);
                  }
                }}
              >
                <option value="SERVICEABLE">Serviceable</option>
                <option value="NOT_SERVICEABLE">Not serviceable</option>
              </select>
            </label>
            <div className="flex flex-wrap gap-5">
              <label className="flex items-center gap-2 text-sm text-slate-700">
                <input
                  type="checkbox"
                  checked={codAvailable}
                  disabled={status !== "SERVICEABLE"}
                  onChange={(event) => setCodAvailable(event.target.checked)}
                />
                COD available
              </label>
              <label className="flex items-center gap-2 text-sm text-slate-700">
                <input
                  type="checkbox"
                  checked={prepaidAvailable}
                  disabled={status !== "SERVICEABLE"}
                  onChange={(event) => setPrepaidAvailable(event.target.checked)}
                />
                Prepaid available
              </label>
            </div>
            <button className="button button-primary" type="submit" disabled={saving}>
              <Check className="size-4" />
              {saving ? "Saving…" : "Save record"}
            </button>
          </form>
        </>
      )}
    </div>
  );
}
