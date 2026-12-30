export const hCEOfficerDetails = {
  mainHeader: `Eich Swyddog Gorfodi yr Uchel Lys`,
  //Raised under HDPI-5199 E and O is capital in Figma but its small in implementation.
  whoHaveYouHiredQuestion: `Pwy ydych chi'n ei ddefnyddio i gyflawni'r troi allan?`,
  nameOfYourHCEOTextLabel: `Enw eich Swyddog Gorfodi yr Uchel Lys`,
  ifYouDoNotKnowHintText: `Os nad ydych yn gwybod eu henw, defnyddiwch enw'r sefydliad maent yn gweithio iddo`,
  nameOfYourHCEOTextInput: `Morgan Freeman`,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
  cancelLink: `Canslo`,
  thereIsAProblemErrorMessageHeader: `Mae yna broblem`,
  errorValidation: 'NO',//set it to 'NO' before raising a PR
  errorValidationType: { one: 'moneyField', two: 'textField', three: 'radioOptions', four: 'checkBox', five: 'moneyFieldAndRadioOption' },
  errorValidationField: {
    errorTextField: [
      { type: 'moreThanMax', input: 120, errMessage: `Enw eich Swyddog Gorfodi yr Uchel Lys yn fwy na’r hyd mwyaf a ganiateir` },
      { type: 'empty', input: 'EMPTY', errMessage: `Enw eich Swyddog Gorfodi yr Uchel Lys yn ofynnol` },
    ]
  }
}