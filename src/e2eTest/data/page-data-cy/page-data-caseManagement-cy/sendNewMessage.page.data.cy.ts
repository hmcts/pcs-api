export const sendNewMessage = {
  mainHeader: `Send a new message`,
  messageRelateToQuestion: `What does the message relate to?`,
  selectAllThatApplyHintText: `Dewiswch bob un sy'n berthnasol`,
  applicationCheckBox: `An application`,
  hearingCheckBox: `A hearing`,
  documentsCheckBox: `Documents`,
  counterClaimCheckBox: `A counterclaim`,
  enforcementCheckBox: `Enforcement Action`,
  otherCheckBox: `Arall`,
  whoIsTheMessageForQuestion: `Who is the message for?`,
  messageDropDownOptions: [`Court Staff`, `Barnwr Rhanbarth`, `Barnwr Cylchdaith`, `Deputy District Judge`],
  subjectTextLabel: `Pwnc`,
  youCanEnterHintText: `You can enter up to 60 characters`,
  subjectTextInput: `TestSubject`,
  messageUrgentQuestion: `Is the message urgent?`,
  yesRadioOptions: `Ydw`,
  noRadioOptions: `Nac ydw`,
  messageTextLabel: `Message`,
  messageTextInput: 30,
  continueButton: `Parhau`,
  previousButton: `Yn ôl`,
  cancelLink: `Canslo`,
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
