import { api } from "@/lib/api";
import type {
  ServiceabilityRecord,
  UpdateServiceabilityRequest,
} from "@/types/serviceability";

export async function checkPincodeServiceability(
  pincode: string,
): Promise<ServiceabilityRecord[]> {
  const response = await api.get<ServiceabilityRecord[]>(
    `/api/serviceability/${encodeURIComponent(pincode)}`,
  );
  return response.data;
}

export async function updatePincodeServiceability(
  pincode: string,
  carrierCode: string,
  data: UpdateServiceabilityRequest,
): Promise<ServiceabilityRecord> {
  const response = await api.put<ServiceabilityRecord>(
    `/api/ops/serviceability/${encodeURIComponent(pincode)}/${encodeURIComponent(carrierCode)}`,
    data,
  );
  return response.data;
}
