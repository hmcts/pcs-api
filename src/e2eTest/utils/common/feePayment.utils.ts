import Axios from 'axios';
import { paymentApiData } from '@data/api-data/payment.api.data';

export type FeePaymentInfo = {
  serviceRequestReference?: string;
  amount?: number;
  paymentStatus?: string;
};

export async function fetchFeePayments(): Promise<FeePaymentInfo[]> {
  const paymentApi = Axios.create(paymentApiData.paymentApiInstance());
  const { data } = await paymentApi.get<FeePaymentInfo[]>(paymentApiData.getFeePaymentInfoApiEndPoint());
  return data;
}

export async function unpaidServiceRequestReferences(): Promise<string[]> {
  return (await fetchFeePayments())
    .filter(fee => fee.serviceRequestReference && fee.paymentStatus !== 'PAID')
    .map(fee => fee.serviceRequestReference as string);
}

export async function paymentStatuses(references: string[]): Promise<(string | undefined)[]> {
  try {
    const fees = await fetchFeePayments();
    return references.map(reference => fees.find(fee => fee.serviceRequestReference === reference)?.paymentStatus);
  } catch {
    return references.map(() => undefined);
  }
}
