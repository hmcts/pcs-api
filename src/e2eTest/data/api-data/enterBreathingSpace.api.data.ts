// CCD event "enterBreathingSpace" (EnterBreathingSpace.java). On submit, pcs-api also moves a CASE_PROGRESSION
// enforcement application to BREATHING_SPACE, which is how tests reach an enforcement state that allows bailiff events.
const isoDate = (date: Date): string => date.toISOString().slice(0, 10);

export const enterBreathingSpaceApiData = {
  enterBreathingSpaceEventName: 'enterBreathingSpace',
  enterBreathingSpaceApiInstance: () => ({
    baseURL: process.env.DATA_STORE_URL_BASE,
    headers: {
      Authorization: `Bearer ${process.env.BEARER_TOKEN_USER}`,
      ServiceAuthorization: `Bearer ${process.env.SERVICE_AUTH_TOKEN}`,
      'Content-Type': 'application/json',
      'experimental': 'experimental',
      'Accept': '*/*',
    }
  }),
  enterBreathingSpaceEventTokenApiEndPoint: () =>
    `/cases/${process.env.CASE_NUMBER}/event-triggers/enterBreathingSpace`,
  enterBreathingSpaceApiEndPoint: () =>
    `/cases/${process.env.CASE_NUMBER}/events`,
  // BreathingSpaceDetails is @JsonUnwrapped(prefix = "breathingSpace_") with UpperCamelCase field names.
  enterStandardBreathingSpacePayload: () => ({
    breathingSpace_Type: 'STANDARD',
    breathingSpace_StartDate: isoDate(new Date()),
    breathingSpace_ExpectedEndDate: isoDate(new Date(Date.now() + 60 * 24 * 60 * 60 * 1000)),
  }),
};
