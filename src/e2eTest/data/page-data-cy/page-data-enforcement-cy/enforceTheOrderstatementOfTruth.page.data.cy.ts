export const statementOfTruth = (testTitle: string) => ( {
  EnforceTheOrderCaption: `Gorfodi'r gorchymyn`,
  mainHeader: `Datganiad gwirionedd`,
  iCertifyCheckboxDynamic: `Rwy’n tystio:`,
  // TODO: the suspended-order wording has not been captured in Welsh yet, so the English text is kept for that case
  clarificationLabelOneList: testTitle.includes('NonSuspendedOrder')
    ? `nid yw’r diffynnydd wedi gadael y tir fel y gorchmynnwyd`
    : `the defendant has not vacated the land as ordered and has failed to comply with the terms upon which the order was suspended.`,
  clarificationLabelTwoList: testTitle.includes('NonSuspendedOrder')
    ? ``
    : `a statement of the payments due and made under the judgement or order is attached to this request.`,
  clarificationLabelThreeList: testTitle.includes('ClaimantSOT')
    ? `Credaf bod y ffeithiau a nodir yn y ffurflen hawlio hon yn wir.`
    : `Creda’r hawlydd fod y ffeithiau a nodir yn y ffurflen hawlio hon yn wir. Fe’m hawdurdodir gan yr hawlydd i lofnodi’r datganiad hwn.`,
  fullNameHiddenTextLabel: `Enw llawn`,
  nameOfFirmHiddenTextLabel: `Enw’r cwmni`,
  positionOrOfficeHeldHiddenTextLabel: `Safle neu swydd a ddelir`,
  fullNameHiddenTextInput: `John Doe`,
  nameOfFirmHiddenTextInput: `Doe & Co Solicitors`,
  positionOrOfficeHeldHiddenTextInput: `Solicitor`,
  completedByParagraph: `Cwblhawyd gan`,
  claimantRadioOption: `Hawlydd`,
  claimantLegalRepresentativeRadioOption: `Cynrychiolydd cyfreithiol yr hawlydd (fel y’i diffinnir gan CPR 2.3(1))`,
  summarySaveApplicationLink: `Rwyf eisiau cadw'r cais hwn a dychwelyd ato'n ddiweddarach`,
  errorValidation: `NO`,//set it to `NO` before raising a PR
  errorValidationType: { one: `moneyField`, two: `textField`, three: `radioOptions`, four: `checkBox`, five: `moneyFieldAndRadioOption` },
  errorValidationField: {
    errorCheckBoxOption: [
      { type: `none`, input: ``, errMessage: `Field yn ofynnol` }
    ],
    errorRadioOption: [
      { type: `none`, input: ``, isSOT: true, errInlineMessage: `Cwblhawyd gan yn ofynnol`, errMessage: `Cwblhawyd gan yn ofynnol` }
    ],
    errorTextField1: [
      { type: `moreThanMax`, input: 100, errMessage: `Enw llawn yn fwy na’r hyd mwyaf a ganiateir` },
      { type: `empty`, input: `EMPTY`, errMessage: `Enw llawn yn ofynnol` },
    ],
    errorTextField2: [
      { type: `moreThanMax`, input: 100, errMessage: `Enw’r cwmni yn fwy na’r hyd mwyaf a ganiateir` },
      { type: `empty`, input: `EMPTY`, errMessage: `Enw’r cwmni yn ofynnol` },
    ],
    errorTextField3: [
      { type: `moreThanMax`, input: 100, errMessage: `Safle neu swydd a ddelir yn fwy na’r hyd mwyaf a ganiateir` },
      { type: `empty`, input: `EMPTY`, errMessage: `Safle neu swydd a ddelir yn ofynnol` },
    ]
  },
  previousButton: `Yn ôl`,
  continueButton: `Parhau`,
});
