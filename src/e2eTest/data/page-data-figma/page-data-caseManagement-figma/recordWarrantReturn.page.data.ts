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


const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
const invalidDateTime =
  `${String(yesterday.getDate()).padStart(2, '0')}/` +
  `${String(yesterday.getMonth() + 1).padStart(2, '0')}/` +
  `${yesterday.getFullYear()}/25/30`;

export const recordWarrantReturn = {
  mainHeader: `Record warrant return`,
  recordWarrantReturnCaption: `Record warrant return`,
  evictionDetailsHeader: `Eviction details`,
  returnSelectLabel: `Return`,
  returnHiddenOption: returnHiddenOptionArray[Math.floor(Math.random() * returnHiddenOptionArray.length)],
  returnFinalHiddenOption: `Final`,
  returnInterimHiddenOption: `Interim`,
  returnNameInterimHiddenOptions: returnNameInterimOptionArray,
  returnNameInterimHiddenOption: returnNameInterimOptionArray[Math.floor(Math.random() * returnNameInterimOptionArray.length)],
  outcomeSelectHiddenLabel: `Outcome`,
  outcomeEvictionSuccessfulHiddenOption: `Eviction successful`,
  returnNameSelectHiddenLabel: `Return name`,
  returnNameEvictionSuccessfulHiddenOption: `Eviction successful`,
  outcomeEvictionUnsuccessfulHiddenOption: `Eviction unsuccessful`,
  outcomeEvictionCancelHiddenOption: `Eviction cancelled`,
  returnNameEvictionUnsuccessfulHiddenOptions: returnNameEvictionUnsuccessfulOptionArray,
  returnNameEvictionUnsuccessfulHiddenOption: returnNameEvictionUnsuccessfulOptionArray[Math.floor(Math.random() * returnNameEvictionUnsuccessfulOptionArray.length)],
  evictionDateTimeHiddenQuestion: `Eviction date and time`,
  returnDateTimeHiddenQuestion: `Return date and time`,
  evictionDateTimeHiddenHintText: `For example, 27 3 2026 14 30. Use the 24-hour clock.`,
  dayHiddenTextLabel: `Day`,
  monthHiddenTextLabel: `Month`,
  yearHiddenTextLabel: `Year`,
  hourHiddenTextLabel: `Hour`,
  minuteHiddenTextLabel: `Minute`,
  additionalDetailsTextLabel: `Additional details`,
  additionalDetailsInputText: 100,
  youHaveCharactersRemainingHiddenHintText: `You have 6,800 characters remaining`,
  continueButton: `Continue`,
  cancelLink: `Cancel`,
  errorValidation: `YES`,
  thereIsProbErrorMessageHeader: `There is a problem`,
  errorValidationType: { one: `textField`, two: `radioOptions`, three: `checkBox`, four: `dropDown`, five: `dateField`, six: `bailiffDateField` },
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

    errorBailiffDateField1: [
      { type: `empty`, input: `empty`, errMessage: `Eviction date and time is required`, errInlineMessage: `Eviction date and time is required` },
      { type: `invalid`, dateTime: invalidDateTime, errMessage: `The data entered is not valid for Eviction date and time`, errInlineMessage: `The data entered is not valid for Eviction date and time` },
    ],

    errorBailiffDateField2: [
      { type: `empty`, input: `empty`, errMessage: `Return date and time is required`, errInlineMessage: `Return date and time is required` },
      { type: `invalid`, dateTime: invalidDateTime, errMessage: `Return time must be a real time, using the 24-hour clock`, errInlineMessage: `Return time must be a real time, using the 24-hour clock` },
    ],

    errorBailiffDateField3: [
      { type: `empty`, input: `empty`, errMessage: `Return date and time is required`, errInlineMessage: `Return date and time is required` },
      { type: `invalid`, dateTime: invalidDateTime, errMessage: `Return time must be a real time, using the 24-hour clock`, errInlineMessage: `Return time must be a real time, using the 24-hour clock` },
    ],

    errorBailiffDateField4: [
      { type: `empty`, input: `empty`, errMessage: `Return date and time is required`, errInlineMessage: `Return date and time is required` },
      { type: `invalid`, dateTime: invalidDateTime, errMessage: `Return time must be a real time, using the 24-hour clock`, errInlineMessage: `Return time must be a real time, using the 24-hour clock` },
    ],
  },
};
