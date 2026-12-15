import { AxiosRequestConfig } from 'axios';

export const scheduleEvictionApiData = {
  scheduleEvictionApiInstance: (): AxiosRequestConfig => ({
    baseURL: process.env.CASE_API_URL,
    headers: {
      ServiceAuthorization: `Bearer ${process.env.SERVICE_AUTH_TOKEN}`,
      'Content-Type': 'application/json',
      Accept: '*/*',
    },
  }),
  // TODO HDPI-7344: pcs-api's temporary testing-support endpoint; remove once a paid warrant moves to AWAITING_SCHEDULING by itself.
  moveWarrantToAwaitingSchedulingApiEndPoint: (): string =>
    `/testing-support/case/${process.env.CASE_NUMBER}/warrant/awaiting-scheduling`,
};
