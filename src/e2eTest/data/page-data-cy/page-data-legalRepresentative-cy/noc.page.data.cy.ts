export const noc = {
  mainHeader: `Hysbysiad o newid`,
  youCanUseThisNoticeParagraph: ` Gallwch ddefnyddio’r hysbysiad o newid hwn (a elwir weithiau'n 'hysbysiad o weithredu') i gael mynediad i'r ffeil achos digidol yn lle:`,
  aClientActingInPersonListItem: `a client acting in person`, // Displayed in English in AAT
  aLegalRepresentativeListItem: `a legal representative previously acting on your client's behalf`, // Displayed in English in AAT
  onlineCaseReferenceNumberTextLabel: `Online case reference number`, // Displayed in English in AAT
  thisIsHintText: `This is a 16-digit number from MyHMCTS, for example 1111-2222-3333-4444`, // Displayed in English in AAT
  continueButton: `Parhau`,
  errorValidation: `YES`,
  errMessage:`You have either not entered an exact match for the case reference, or the case you are trying to update has not yet been issued. You can retry with a different case number, wait until the case has been issued, or email your local court or Financial Remedy Centre to request the change of legal representative. You should include the 16-digit Financial Remedy case reference in your email.`, // Not displayed in AAT on this journey, English kept
  errorValidationField: {
    errorTextField: [
      { type: `tooLong`, input: `1111-2222-3333-4444-5555`, errMessage: `You have either not entered an exact match for the case reference, or the case you are trying to update has not yet been issued. You can retry with a different case number, wait until the case has been issued, or email your local court or Financial Remedy Centre to request the change of legal representative. You should include the 16-digit Financial Remedy case reference in your email.` },
      { type: `empty`, input: `EMPTY`, errMessage: `You have either not entered an exact match for the case reference, or the case you are trying to update has not yet been issued. You can retry with a different case number, wait until the case has been issued, or email your local court or Financial Remedy Centre to request the change of legal representative. You should include the 16-digit Financial Remedy case reference in your email.` },
      { type: `tooShort`, input: `1111-2222-3333`, errMessage: `You have either not entered an exact match for the case reference, or the case you are trying to update has not yet been issued. You can retry with a different case number, wait until the case has been issued, or email your local court or Financial Remedy Centre to request the change of legal representative. You should include the 16-digit Financial Remedy case reference in your email.` },
      { type: `caseNotFound`, input: `1111-2222-3333-4444`, errMessage: `You have either not entered an exact match for the case reference, or the case you are trying to update has not yet been issued. You can retry with a different case number, wait until the case has been issued, or email your local court or Financial Remedy Centre to request the change of legal representative. You should include the 16-digit Financial Remedy case reference in your email.` },
    ]
  },
};
