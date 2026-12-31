export const evidenceUpload = {
  title: 'Create a case - HM Courts & Tribunals Service - GOV.UK',
  mainHeader: `Tystiolaeth bod y diffynnydd yn yr eiddo`,
  whatIsTheirHistoryOfFirearmPossessionTextLabel: `Beth yw eu hanes o ran meddu ar arfau tanio?`,
  whatIsTheirHistoryOfFirearmPossessionTextInput: 1200,
  witnessStatementDropDownInput: `Datganiad tyst`,
  photoGraphicEvidenceDropDownInput: `Tystiolaeth ffotograffig`,
  otherDocumentDropDownInput: `Dogfen arall`,
  policeReportDropDownInput: `Adroddiad gan yr heddlu`,
  typeOfDocumentHiddenTextLabel: `Math o ddogfen`,
  shortDescriptionHiddenTextLabel: `Disgrifiad Byr`,
  documentUploadHiddenTextLabel: `Dogfen`,
  shortDescriptionHiddenTextInput: 20,
  continueButton: `Parhau`,
  removeButton: `Dileu`,
  thereIsAProblemErrorMessageHeader: `Mae yna broblem`,
  eventCouldNotBeCreatedErrorMessage: 'The event could not be created',
  errorValidation: 'NO',//set it to 'NO' before raising a PR
  errorValidationType: { one: 'moneyField', two: 'textField', three: 'radioOptions', four: 'checkBox', five: 'moneyFieldAndRadioOption', six: 'checkBoxPageLevel', seven: 'addDocument', eight: 'dropDown', nine: 'upLoad' },
  errorValidationField: {
    errorAddDocument: [
      { type: 'none', input: '', errMessage: `Ychwanegu dogfen yn ofynnol` },
    ],
    errorDropDown: [
      { type: 'none', input: '', errMessage: `Math o ddogfen yn ofynnol` },
    ],
    errorUpload: [
      { type: 'none', input: '', errMessage: `Dewis neu lenwi'r maes Dogfen sy'n ofynnol` },
      { type: 'invalid', file: 'testInvalidFile.json', errMessage: 'Your upload contains a disallowed file type' /* Displayed in English in AAT */ },
    ],
    errorTextField: [
      { type: 'moreThanMax', input: 200, errMessage: `Disgrifiad Byr yn fwy na’r hyd mwyaf a ganiateir` },
      { type: 'empty', input: 'EMPTY', errMessage: `Disgrifiad Byr yn ofynnol` },
    ]
  },
}
