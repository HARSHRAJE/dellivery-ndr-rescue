export type ServiceabilityStatus =
  | "SERVICEABLE"
  | "NOT_SERVICEABLE"
  | "UNKNOWN";

export type ServiceabilityRecord = {
  pincode: string | null;
  carrierCode: string | null;
  status: ServiceabilityStatus;
  codAvailable: boolean;
  prepaidAvailable: boolean;
  source: string;
  updatedAt: string | null;
};
