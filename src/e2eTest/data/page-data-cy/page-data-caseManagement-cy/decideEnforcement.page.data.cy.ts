export const decideEnforcement = {
  mainHeader: ``,
  acceptOrRejectQuestion: ``,
  acceptRadioOption: ``,
  rejectRadioOption: ``,
  rejectHiddenOptions : [``,``,``,``,``,``,``,``,``],
  selectReasonHiddenLabel: ``,
  explainOtherHiddenTextLabel: ``,
  explainChangeHiddenTextLabel: ``,
  rejectHiddenNotes: 50,
  errorValidation: `YES`,
  errorValidationType: { one: `textField`, two: `radioOptions`, three: `checkBox`, four: `dropDown` },
  eventCouldNotBeCreatedErrorMessageHeader: `The event could not be created`,
  errorValidationField: {
    errorRadioOption: [
      { type: 'none', input: '', errMessage: `Would you like to accept or reject the warrant/writ? is required`, errInlineMessage: `Would you like to accept or reject the warrant/writ? is required` }
    ],
    errorRadioOption1: [
      { type: 'none', input: '', errMessage: `Select your reason for rejection is required`, errInlineMessage: `Select your reason for rejection is required` }
    ],
    errorTextField: [
      { type: `moreThanMax`, input: 6805, errMessage: `In ‘Explain why you are rejecting the warrant or writ’, you have entered more than the maximum number of characters (6,800)` },
      { type: `empty`, input: `EMPTY`, errMessage: `Explain why you are rejecting the warrant or writ is required`},
    ],
    errorTextField1: [
      { type: `moreThanMax`, input: 6805, errMessage: `In ‘Provide details about the change in party circumstances’, you have entered more than the maximum number of characters (6,800)` },
      { type: `empty`, input: `EMPTY`, errMessage: `Provide details about the change in party circumstances is required`},
    ]
  },
  continueButton: ``,
  previousButton: ``,
  cancelLink: ``,
};
