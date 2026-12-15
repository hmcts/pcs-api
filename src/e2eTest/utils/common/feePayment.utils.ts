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
