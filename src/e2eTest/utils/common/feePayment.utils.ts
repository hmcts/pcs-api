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
  return [...new Set((await fetchFeePayments())
    .filter(fee => fee.serviceRequestReference && fee.paymentStatus !== 'PAID' && Number(fee.amount) > 0)
    .map(fee => fee.serviceRequestReference as string))];
}

export async function paymentStatus(reference: string): Promise<string | undefined> {
  try {
    const fees = await fetchFeePayments();
    return fees.find(fee => fee.serviceRequestReference === reference)?.paymentStatus;
  } catch (error) {
    const status = Axios.isAxiosError(error) ? error.response?.status : undefined;
    if (status !== undefined && status < 500) {
      throw error;
    }
    return undefined;
  }
}
