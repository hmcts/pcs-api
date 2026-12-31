export const enterBreathingSpace = {
  mainHeader: 'Enter breathing space',
  referenceNumberTextLabel: 'Reference Number (dewisol)',
  whenDidBreathingSpaceStartQuestion: 'When did breathing space start? (dewisol)',
  youShouldEnterStartDateHintText:
    'You should enter the date it started, not the date you received notification of it. For example, 15 11 2020',
  whichTypeOfBreathingSpace: 'Which type of breathing space is it? (dewisol)',
  standardBreathingSpaceHintText:
    'Standard breathing space can only be used on a possession claim on the grounds of rent arrears',
  mentalHealthRadioOption: 'Mental Health Crisis Moratorium',
  standardBreathingSpaceRadioOption: 'Lle i Anadlu Safonol',
  whenIsExpectedEndDateHiddenTextLabel: 'When is the expected end date? (dewisol)',
  whenIsExpectedEndDateHiddenHintText: 'For example, 17 11 2020',
  dateTypeHiddenUserInput: 'validFuture',
  dayTextLabel: 'Diwrnod',
  monthTextLabel: 'Mis',
  yearTextLabel: 'Blwyddyn',
  errorValidation: 'YES',
  eventCouldNotBeCreatedErrorMessageHeader: 'The event could not be created',
  thereIsProbErrorMessageHeader: 'There is a problem',
  continueButton: 'Parhau',
  previousButton: 'Yn ôl',
  cancelLink: 'Canslo',
  cancelConfig: {
    referenceNumber: 'CANCEL_REF_777',
    startDate: '01/01/2024',
    targetType: 'standard',
  },
  cancelReturnHiddenHeader: 'Crynodeb',
  invalidFutureDate: {
    day: '18',
    month: '06',
    year: '2032',
  },
  happyPathConfig: {
    referenceNumber: 'REF123',
    targetType: 'standard',
  },

  errorValidationType: {
    one: 'textField',
    two: 'radioOptions',
    three: 'checkBox',
    four: 'dropDown',
    five: 'dateField',
    six: 'dateRadioOption',
    seven: 'moneyField',
  },
  errorValidationField: {
    errorTextField: [
      {
        type: 'moreThanMax',
        input: 15,
        errMessage: 'Case data validation failed',
        errDetailMessage: '(15 characters) exceeds the maximum length of 14',
      },
      { type: 'valid', input: 14 },
    ],

    errorDateField: [
      { type: 'future', day: '18', month: '06', year: '2050', errMessage: 'Date Breathing Space started must be today or in the past' },
      { type: 'past', errMessage: '' },
    ],
  },
};
