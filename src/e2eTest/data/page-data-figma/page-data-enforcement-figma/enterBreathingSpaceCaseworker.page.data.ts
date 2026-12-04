/**
 * HDPI-6354 – Enter Breathing Space (caseworker) story-specific page data.
 * Imported directly by the enforcement.breathingspace.caseworker spec.
 * Does not modify shared index exports.
 */
export const enterBreathingSpaceCaseworker = {
  caseworker: {
    email: 'pcs-hearing-centre-team-leader-01@justice.gov.uk',
    password: process.env.IDAM_PCS_USER_PASSWORD,
  },
  enterEvent: 'Enter breathing space',
  /** CCD event id used in Next step value and /event-triggers/{id} (from recorded HAR). */
  enterEventId: 'enterBreathingSpace',
  liftEvent: 'Lift breathing space',
  enforceTheOrderEvent: 'Enforce the order',
  nextStepLabel: 'Next step',
  mainHeader: 'Enter breathing space',
  summaryHeader: 'Summary',
  confirmationHeader: 'Breathing space has been entered',
  whatHappensNextHeader: 'What happens next',
  whatHappensNextText:
    'If breathing space has been granted due to Mental Health Crisis Moratorium, you must add a review date for it to be referred to a judge after 6 months.',
  closeAndReturnToCaseDetailsButton: 'Close and Return to case details',
  caseUpdatedBannerPattern: 'Case #.* has been updated with event: Enter breathing space',
  checkYourAnswersHeader: 'Check your answers',
  checkInfoText: 'Check the information below carefully.',
  changeLink: 'Change',
  submitButton: 'Submit',
  previousButton: 'Previous',
  continueButton: 'Continue',
  cancelLink: 'Cancel',
  thereIsAProblemHeader: 'There is a problem',
  eventCouldNotBeCreatedHeader: 'The event could not be created',
  caseDataValidationFailed: 'Case data validation failed',
  breathingSpaceDetailsSection: 'Breathing space details',
  summaryLabels: {
    referenceNumber: 'Reference number',
    startDate: 'Start date',
    type: 'Type',
    expectedEndDate: 'Expected end date',
  },
  notProvided: 'Not provided',
  mentalHealthTypeDisplay: 'Mental Health Crisis Moratorium',
  standardTypeDisplay: 'Standard Breathing Space',
  invalidDetails: {
    referenceNumberTooLong: '01234567890123hfghg',
    referenceNumberMaxLengthDetail: 'exceeds the maximum length of 14',
    invalidStartDate: '01/02/dsasdf',
    invalidStartDateFieldError: 'The data entered is not valid for When did breathing space start?',
  },
  populatedConfig: {
    referenceNumber: '0123456789012',
    startDate: '01/02/1987',
    startDateSummary: '01/02/1987',
    startDateCyaDisplay: '1 Feb 1987',
    targetType: 'mentalHealthCrisisMoratorium' as const,
    typeDisplayText: 'Mental Health Crisis Moratorium',
  },
  optionalBlankConfig: {
    targetType: 'mentalHealthCrisisMoratorium' as const,
    typeDisplayText: 'Mental Health Crisis Moratorium',
  },
};
