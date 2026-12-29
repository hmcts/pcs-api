export const missedPayments = {
  mainHeader: `Taliadau a fethwyd`,
  haveDefendantsMissedPaymentsQuestion: `A ydych chi'n honni bod y diffynnydd wedi methu â gwneud taliadau sy'n amod dros atal y gorchymyn meddiannu?`,
  // English hint: no Welsh was supplied for the old hint. Only checks that the old hint is gone.
  paymentsHintTextHidden: `These are payments outlined in the suspended order for possession. They were ordered to make these payments by the judge.`,
  thisWillSaveHiddenParagraph: `Bydd hyn yn cadw eich cynnydd ac yn mynd â chi i'r trosolwg o'r achos.`,
  chooseHiddenListItem: `Dewiswch ‘Parhau’.`,
  cancelHiddenListItem: `Ar y dudalen nesaf dewiswch ‘Canslo’.`,
  ifYouWantToSaveHiddenText: `Os ydych eisiau cadw eich cais a dychwelyd ato'n ddiweddarach:`,
  yesRadioOption: `Ydw`,
  noRadioOption: `Nac ydw`,
  iWantToSaveThisApplicationAndReturnToItLaterLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  errorValidation: 'NO',//set it to 'NO' before raising a PR
  errorValidationType: { one: 'moneyField', two: 'textField', three: 'radioOptions', four: 'checkBox', five: 'moneyFieldAndRadioOption' },
  errorValidationField: {
    errorRadioOption: [
      { type: 'none', input: '', errMessage: 'Are you alleging that the defendant has failed to make payments which are a condition of the suspension of the order for possession? is required' }
    ]
  },
  continueButton: `Parhau`,
  previousButton: `Yn ôl`,
  cancelLink: `Canslo`,
}
