export const addReviewDates = {
  mainHeader: `Review dates`,
  addReviewDateHintText: `Add review date`,
  reviewDateSubHeader: `Review date`,
  addNewButton: `Ychwanegu`,
  dateOfReviewHiddenLabel: `Date of review`,
  dayHiddenTextLabel: `Diwrnod`,
  monthHiddenTextLabel: `Mis`,
  yearHiddenTextLabel: `Blwyddyn`,
  reasonHiddenLabel: `Rheswm`,
  unlessOrderHiddenRadioOption: `Gorchymyn oni fydd`,
  StayCaseHiddenRadioOption: `Stay a case`,
  liftStayHiddenRadioOption: `Lift a stay`,
  dismissCaseHiddenRadioOption: `Gwrthod achos`,
  generalOrderHiddenRadioOption: `Gorchymyn Cyffredinol`,
  OtherHiddenRadioOption: `Arall`,
  reviewReasonArray: [`Gorchymyn oni fydd`, `Stay a case`, `Lift a stay`, `Gwrthod achos`, `Gorchymyn Cyffredinol`, `Arall`],
  descriptionHiddenTextLabel: `Description of review`,
  youCanEnterUpToHiddenHintText: `Gallwch nodi hyd at 500 o nodau.`,
  removeHiddenButton: `Dileu`,
  continueButton: `Parhau`,
  previousButton: `Yn ôl`,
  cancelLink: `Canslo`,
  dayInputText: `20`,
  monthInputText: `12`,
  yearInputText: `2030`,
  descriptionTextInput: 50,
  dateTypeHiddenUserInput: `past`,
  errorValidation: `YES`,
  eventCouldNotBeCreatedErrorMessageHeader: `The event could not be created`,
  thereIsProbErrorMessageHeader: `There is a problem`,
  errorValidationType: { one: `textField`, two: `radioOptions`, three: `checkBox`, four: `dropDown`, five: `dateField`, six: `dateRadioOption` },
  errorValidationField: {
    errorDateField: [
      { type: `empty`, input: `empty`, errMessage: `Date of review is required`, errInlineMessage: `Date of review is required` },
      { type: `invalid`, input: `invalid`, errMessage: `Date of review is not valid`, errInlineMessage: `The data entered is not valid for Date of review` },
    ],
    errorRadioOption: [
      { type: `none`, input: ``, errMessage: `Reason is required`, errInlineMessage: `Reason is required` }
    ],
    errorTextField: [
      { type: `none`, input: ``, errMessage: `Description of review is required` },
    ],
    errorDateRadioOption: [
      { type: `Max`, input: `510`, errMessage: `In ‘Description of review’, you have entered more than the maximum number of characters (500)` }
    ]
  },
};
