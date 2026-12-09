// TODO: confirm the Return dropdown options and error messages against the Figma design / pcs-frontend
const returnHiddenOptionArray = [
  'Possession obtained',
  'Eviction cancelled',
];

// Return name options shown when Outcome is "Eviction unsuccessful".
// TODO: confirm the full list against pcs-frontend (the dropdown scrolls past "Claimant did not confirm eviction").
const returnNameEvictionUnsuccessfulOptionArray = [
  'Warrant withdrawn',
  'Warrant suspended by Order',
  'Possession Order set aside',
  'Unable to gain access to the property',
  'Claimant did not confirm eviction',
];

// Return name options shown when Return is "Interim" (select#interim-return-name in pcs-frontend).
const returnNameInterimOptionArray = [
  'Application unsuccessful & warrant returned to bailiff',
  'Request for additional information',
  'No animal handler in attendance (Parties unaware of animal)',
  'No Police presence (Police refused to attend when asked to)',
  'Children left unattended in property',
  'Crowds or protests',
  'Obstruction by Defendants',
  'Safeguarding or vulnerability concerns',
  'Defendant states they are in Breathing Space (Standard or Mental Health)',
  'Claimant advised Defendant in Breathing Space',
  'Other interim return',
  'Reopen warrant',
];

export const recordWarrantReturn = {
  mainHeader: `Record warrant return`,
  recordWarrantReturnCaption: `Record warrant return`,
  evictionDetailsHeader: `Eviction details`,
  claimantTypeTableHeader: `Claimant type`,
  claimantNameTableHeader: `Claimant name`,
  defendantsNamesTableHeader: `Defendant(s) name(s)`,
  returnSelectLabel: `Return`,
  returnHiddenOption: returnHiddenOptionArray[Math.floor(Math.random() * returnHiddenOptionArray.length)],
  returnFinalOption: `Final`,
  returnInterimOption: `Interim`,
  returnNameInterimOptions: returnNameInterimOptionArray,
  returnNameInterimOption: returnNameInterimOptionArray[Math.floor(Math.random() * returnNameInterimOptionArray.length)],
  outcomeSelectLabel: `Outcome`,
  outcomeEvictionSuccessfulOption: `Eviction successful`,
  returnNameSelectLabel: `Return name`,
  returnNameEvictionSuccessfulOption: `Eviction successful`,
  outcomeEvictionUnsuccessfulOption: `Eviction unsuccessful`,
  returnNameEvictionUnsuccessfulOptions: returnNameEvictionUnsuccessfulOptionArray,
  returnNameEvictionUnsuccessfulOption: returnNameEvictionUnsuccessfulOptionArray[Math.floor(Math.random() * returnNameEvictionUnsuccessfulOptionArray.length)],
  evictionDateTimeQuestion: `Eviction date and time`,
  evictionDateTimeHintText: `For example, 27 3 2026 14 30. Use the 24-hour clock.`,
  dayTextLabel: `Day`,
  monthTextLabel: `Month`,
  yearTextLabel: `Year`,
  hourTextLabel: `Hour`,
  minuteTextLabel: `Minute`,
  additionalDetailsTextLabel: `Additional details`,
  additionalDetailsInputText: 100,
  youHaveCharactersRemainingHintText: `You have 6,800 characters remaining`,
  continueButton: `Continue`,
  cancelLink: `Cancel`,
  errorValidation: `YES`,
  thereIsProbErrorMessageHeader: `There is a problem`,
  errorValidationType: { one: `textField`, two: `radioOptions`, three: `checkBox`, four: `dropDown` },
  errorValidationField: {
    errorDropDown: [
      { type: 'none', input: '', errMessage: `Return is required` },
    ],

    errorDropDown1: [
      { type: 'none', input: '', errMessage: `Final outcome is required` },
    ],

    errorDropDown2: [
      { type: 'none', input: '', errMessage: `Return name is required` },
    ],
  },
};
