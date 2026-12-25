import { api } from "@/lib/api";
import type { ServiceabilityRecord } from "@/types/serviceability";

export async function checkPincodeServiceability(
  pincode: string,
): Promise<ServiceabilityRecord[]> {
  const response = await api.get<ServiceabilityRecord[]>(
    `/api/serviceability/${encodeURIComponent(pincode)}`,
  );
  return response.data;
}
