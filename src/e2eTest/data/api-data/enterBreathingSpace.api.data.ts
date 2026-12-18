export const enterBreathingSpaceApiData = {
  enterBreathingSpaceEventName: 'enterBreathingSpace',
  mentalHealthCrisisMoratoriumPayload: {
    breathingSpace_ReferenceNumber: 'LIFTMHCM01',
    breathingSpace_StartDate: '2018-03-22',
    breathingSpace_Type: 'MENTAL_HEALTH_CRISIS_MORATORIUM',
  },
  typeNotProvidedPayload: {
    breathingSpace_ReferenceNumber: 'LIFTNP01',
    breathingSpace_StartDate: '2018-03-22',
  },
  enterBreathingSpaceApiEndPoint: () =>
    `/cases/${process.env.CASE_NUMBER}/events`,
};
