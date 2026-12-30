export const explainHowDefendantsReturned = {
  mainHeader: `Eglurwch sut wnaeth y diffynnydd ddychwelyd i'r eiddo ar ôl y troi allan`,
  forExampleParagraph: `Er enghraifft, eglurwch os oes gennych:`,
  policeReportList: `adroddiad gan yr heddlu am y diffynnydd yn torri mewn i'r eiddo, a dylech gynnwys y cyfeirnod trosedd os oes gennych un`,
  witnessList: `datganiad tyst, er enghraifft gan gymydog wnaeth eu gweld yn dychwelyd i'r eiddo`,
  photographList: `llun o'r difrod i'r eiddo a achoswyd gan y diffynnydd pan wnaethant ddychwelyd, er enghraifft ffenestr neu ddrws wedi torri`,
  ifYouCanParagraph: `Os gallwch, dylech gynnwys gwybodaeth am:`,
  whenTheyReturnedList: `pryd wnaethant ddychwelyd, er enghraifft y dyddiad`,
  theNamesList: `enwau'r diffynyddion wnaeth ddychwelyd`,
  otherEvidenceList: `unrhyw dystiolaeth arall sydd gennych sy'n profi bod y diffynyddion yn byw yn yr eiddo ar hyn o bryd`,
  howDidTheDefendantsReturnToThePropertyTextLabel: `Sut wnaeth y diffynnydd ddychwelyd i'r eiddo?`,
  howDidTheDefendantsReturnToThePropertyTextInput: 2000,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
  cancelLink: `Canslo`,
  eventCouldNotBeCreatedErrorMessageHeader: `The event could not be created`, // Displayed in English in AAT
  errorValidation: `YES`,//set it to `NO` before raising a PR
  errorValidationType: { one: `moneyField`, two: `textField`, three: `radioOptions`, four: `checkBox`,five: `moneyFieldAndRadioOption` },
  errorValidationField: {
    errorTextField: [
      { type: `moreThanMax`, input: `MAXPLUS`, errMessage: `In ‘How did the defendants return to the property?’, you have entered more than the maximum number of characters (6,800)` }, // Displayed in English in AAT
      { type: `empty`, input: `EMPTY`, errMessage: `Sut wnaeth y diffynnydd ddychwelyd i'r eiddo? yn ofynnol` },
    ]
  }
};
