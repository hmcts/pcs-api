export const policeOrSocialServicesRisk = {
  EnforceTheOrderCaption: `Gorfodi'r gorchymyn`,
  mainHeader: `Eu hanes o ymweliadau gan yr heddlu i’r eiddo`,
  whyDidThePoliceVisitThePropertyQuestion: `Pam wnaeth yr heddlu ymweld â’r eiddo?`,
  forExampleHintText: `Os gallwch, rhowch y nifer o ymweliadau a'r cyfeirnod trosedd. Gallwch nodi hyd at 6,800 o nodau.`,
  whyDidThePoliceVisitThePropertyTextInput: 100,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
  cancelLink: `Canslo`,
  thereIsAProblemErrorMessageHeader: `Mae yna broblem`,
  eventCouldNotBeCreatedErrorMessageHeader: `The event could not be created`,
  errorValidation: `NO`,//set it to `NO` before raising a PR
  errorValidationType: { one: `textField` },
  errorValidationField: {
    errorTextField: [
      { type: `moreThanMax`, input: `MAXPLUS`, errMessage: `In ‘Why did the police visit the property?’, you have entered more than the maximum number of characters (6,800)` },
      { type: `empty`, input: `EMPTY`, errMessage: `Pam wnaeth yr heddlu ymweld â’r eiddo? yn ofynnol` },
    ]
  }
}