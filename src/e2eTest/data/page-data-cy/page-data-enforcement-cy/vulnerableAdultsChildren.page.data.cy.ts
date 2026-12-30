export const vulnerableAdultsChildren = {
  EnforceTheOrderCaption: `Gorfodi'r gorchymyn`,
  mainHeader: `Oedolion a phlant bregus yn yr eiddo`,
  theBailiffNeedsToKnowParagraph: `Mae'r beili angen gwybod os yw unrhyw un yn yr eiddo yn fregus.`,
  someoneIsVulnerableParagraph: `Mae rhywun yn fregus os oes ganddynt:`,
  aHistoryOfDrugList: `hanes o gamddefnyddio alcohol neu gyffuriau`,
  aMentalHealthList: `cyflwr iechyd meddwl`,
  aDisabilityList: `anabledd, er enghraifft anabledd dysgu neu nam gwybyddol`,
  beenAVictimList: `wedi bod yn ddioddefwr cam-drin domestig`,
  IsAnyOneLivingAtThePropertyQuestion: `A yw unrhyw un sy'n byw yn yr eiddo yn fregus?`,
  yesRadioOption: `Ydw`,
  noRadioOption: `Nac ydw`,
  notSureRadioOption: `Nid wyf yn siŵr`,
  confirmVulnerablePeopleHiddenQuestion: `Cadarnhewch a yw'r bobl agored i niwed yn yr eiddo yn oedolion, yn blant neu'n oedolion a phlant`,
  vulnerableAdultsHiddenRadioOption: `Oedolion bregus`,
  vulnerableChildrenHiddenRadioOption: `Plant bregus`,
  vulnerableAdultsAndChildrenHiddenRadioOption: `Oedolion a phlant bregus`,
  howAreTheyVulnerableHiddenTextLabel: `Sut maent yn agored i niwed?`,
  howAreTheyVulnerableHiddenTextInput: 1000,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
  cancelLink: `Canslo`,
  eventCouldNotBeCreatedErrorMessageHeader: `The event could not be created`, // Displayed in English in AAT
  errorValidation: `NO`,//set it to `NO` before raising a PR
  errorValidationType: { one: `moneyField`, two: `textField`, three: `radioOptions`, four: `checkBox`, five: `moneyFieldAndRadioOption` },
  errorValidationField: {
    errorRadioOption1: [
      { type: `multi`, input: ``, errMessage: `A yw unrhyw un sy'n byw yn yr eiddo yn fregus? yn ofynnol` },
    ],
    errorRadioOption2: [
      { type: `none`, input: ``, errMessage: `Cadarnhewch a yw'r bobl agored i niwed yn yr eiddo yn oedolion, yn blant neu'n oedolion a phlant yn ofynnol` },
    ],
    errorTextField: [
      { type: `moreThanMax`, input: `MAXPLUS`, errMessage: `In ‘How are they vulnerable?’, you have entered more than the maximum number of characters (6,800)` }, // Displayed in English in AAT
      { type: `empty`, input: `EMPTY`, errMessage: `Sut maent yn agored i niwed? yn ofynnol` },
    ]
  }
}