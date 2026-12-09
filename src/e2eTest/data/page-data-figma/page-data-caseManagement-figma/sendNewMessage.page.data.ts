export const sendNewMessage = {
  mainHeader: `Send a new message`,
  messageRelateToQuestion: `What does the message relate to?`,
  selectAllThatApplyHintText: `Select all that apply`,
  applicationCheckBox: `An application`,
  hearingCheckBox: `A hearing`,
  documentsCheckBox: `Documents`,
  counterClaimCheckBox: `A counterclaim`,
  enforcementCheckBox: `Enforcement Action`,
  otherCheckBox: `Other`,
  whoIsTheMessageForQuestion: `Who is the message for?`,
  messageDropDownOptions: [`Court staff`, `District Judge`, `Circuit Judge`, `Deputy District Judge`],
  subjectTextLabel: `Subject`,
  youCanEnterHintText: `You can enter up to 60 characters`,
  subjectTextInput: `TestSubject`,
  messageUrgentQuestion: `Is the message urgent?`,
  yesRadioOptions: `Yes`,
  noRadioOptions: `No`,
  messageTextLabel: `Message`,
  messageTextInput: 30,
  continueButton: `Continue`,
  previousButton: `Previous`,
  cancelLink: `Cancel`,
  errorValidation: `YES`,
  thereIsProbErrorMessageHeader: `There is a problem`,
  errorValidationType: {
    one: `textField`,
    two: `radioOptions`,
    three: `checkBox`,
    four: `dropDown`,
    five: `dateField`,
    six: `dateRadioOption`,
    seven: `moneyField`
  },
  errorValidationField: {
    errorRadioOption: [
      {
        type: `none`,
        input: ``,
        errMessage: `Do you want to send or reply to a message? is required`,
        errInlineMessage: `Do you want to send or reply to a message? is required`
      },
    ],
  }

};
