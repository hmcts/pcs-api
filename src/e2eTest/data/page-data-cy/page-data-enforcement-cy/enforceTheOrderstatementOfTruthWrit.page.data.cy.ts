export const statementOfTruthWrit = (testTitle: string) => ({
  EnforceTheOrderCaption: `Gorfodi'r gorchymyn`,
  mainHeader: `Datganiad gwirionedd`,
  iCertifyCheckboxDynamic: `Rwy’n tystio:`,
  clarificationTextOne: `Y manylion a roddwyd gennyf yn gywir a hyd y gwyddwn nid oes unrhyw gais na gweithdrefn arall yn yr arfaeth.`,
  clarificationTextTwo: `Rwy’n gofyn am orchymyn gorfodi yn yr Uchel Lys drwy writ meddiant.`,
  clarificationLabelThreeList: testTitle.includes('ClaimantSOT')
    ? `Credaf bod y ffeithiau a nodir yn y ffurflen hawlio hon yn wir.`
    : `Creda’r hawlydd fod y ffeithiau a nodir yn y ffurflen hawlio hon yn wir. Fe’m hawdurdodir gan yr hawlydd i lofnodi’r datganiad hwn.`,
  completedByParagraph: `Completed by`, // Displayed in English in AAT
  claimantRadioOption: `Hawlydd`,
  claimantLegalRepresentativeRadioOption: `Cynrychiolydd cyfreithiol yr hawlydd (fel y’i diffinnir gan CPR 2.3(1))`,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
  errorValidation: `NO`,//set it to `NO` before raising a PR
  errorValidationType: { one: `moneyField`, two: `textField`, three: `radioOptions`, four: `checkBox`, five: `moneyFieldAndRadioOption` },
  errorValidationField: {
    errorCheckBoxOption: [
      { type: `none`, input: ``, errMessage: `Field yn ofynnol` }
    ],
    errorRadioOption: [
      { type: `none`, input: ``, isSOT: true, errInlineMessage: `Field yn ofynnol`, errMessage: `Field yn ofynnol` }
    ],
    errorTextField1: [
      { type: `moreThanMax`, input: 100, errMessage: `Full name exceeds the maximum length` },
      { type: `empty`, input: `EMPTY`, errMessage: `Full name is required` },
    ],
    errorTextField2: [
      { type: `moreThanMax`, input: 100, errMessage: `Name of firm exceeds the maximum length` },
      { type: `empty`, input: `EMPTY`, errMessage: `Name of firm is required` },
    ],
    errorTextField3: [
      { type: `moreThanMax`, input: 100, errMessage: `Position or office held exceeds the maximum length` },
      { type: `empty`, input: `EMPTY`, errMessage: `Position or office held is required` },
    ]
  },
  fullNameHiddenTextLabel: `Enw llawn`,
  nameOfFirmHiddenTextLabel: `Enw’r cwmni`,
  positionOrOfficeHeldHiddenTextLabel: `Safle neu swydd a ddelir`,
  fullNameHiddenTextInput: `John Doe`,
  nameOfFirmHiddenTextInput: `Doe & Co Solicitors`,
  positionOrOfficeHeldHiddenTextInput: `Solicitor`,
  cancelLink: `Cancel`
});
