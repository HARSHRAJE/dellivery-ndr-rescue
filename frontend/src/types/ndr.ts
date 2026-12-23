export type NdrDetails = {
  ndrId: string;
  awb: string;
  brand: string | null;
  reasonCode: string | null;
  courierRemark: string | null;
  attemptNo: number | null;
  attemptedAt: string | null;
  status: string;
  customerName: string | null;
  customerPhone: string | null;
  preferredLanguage: string | null;
  paymentMode: string | null;
  codAmount: string | null;
  addressLine1: string | null;
  city: string | null;
  pincode: string | null;
};
