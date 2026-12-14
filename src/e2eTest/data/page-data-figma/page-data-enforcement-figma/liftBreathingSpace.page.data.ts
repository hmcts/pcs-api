/**
 * HDPI-6345: Lift breathing space page (event liftBreathingSpace, page liftBreathingSpaceApplication).
 * Keys with "Hidden" are never shown on the page.
 */
export const liftBreathingSpace = {
  mainHeader: 'Lift breathing space',
  liftPageUrlHidden: /\/trigger\/liftBreathingSpace\/liftBreathingSpaceliftBreathingSpaceApplication/,
  caseNumberLabel: 'Case number: ',
  propertyAddressLabel: 'Property address: ',
  whichTypeOfBreathingSpaceQuestion: 'Which type of breathing space is it?',
  // Read-only CCD field configured with NEVER_SHOW: its label must not appear (dev-assurance finding V1).
  typeOfBreathingSpaceHiddenLabel: 'Type of breathing space',
  previousButton: 'Previous',
  saveAndContinueButton: 'Save and continue',
  cancelLink: 'Cancel',
};
