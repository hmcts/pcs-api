// Yesterday 10:30 is in the past wherever the test runs; hour 25 is not a real time.
const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
const yesterdayDate = `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}`;
const pastDateTime = `${yesterdayDate}/10/30`;
const invalidDateTime = `${yesterdayDate}/25/30`;

export const scheduleEviction = {
  mainHeader: `Schedule eviction`,
  evictionDetailsHeader: `Eviction details`,
  claimantTypeParagraph: `Claimant type`,
  claimantNameParagraph: `Claimant name`,
  defendantsNamesParagraph: `Defendant(s) name(s)`,
  dispenseWithServiceQuestion: `Has the court given permission to dispense with service?`,
  yesRadioOption: `Yes`,
  noRadioOption: `No`,
  whenDoYouWantToScheduleQuestion: `When do you want to schedule?`,
  use24HourClockParagraph: `Use the 24-hour clock. For example, use 17:30 instead of 5:30pm.`,
  dayTextLabel: `Day`,
  monthTextLabel: `Month`,
  yearTextLabel: `Year`,
  hourTextLabel: `Hour`,
  minuteTextLabel: `Minute`,
  previousButton: `Previous`,
  continueButton: `Continue`,
  cancelLink: `Cancel`,
  thereIsAProblemErrorMessageHeader: `There is a problem`,
  errorValidation: `YES`,
  errorValidationType: { one: `dateTimeField` },
  errorValidationField: {
    errorDateTimeField: [
      { type: `empty`, input: `empty`, errMessage: `Enter the date and time you want to schedule the eviction`, errInlineMessage: `Enter the date and time you want to schedule the eviction` },
      { type: `invalid`, dateTime: invalidDateTime, errMessage: `Enter a real date and time for the eviction`, errInlineMessage: `Enter a real date and time for the eviction` },
      { type: `past`, dateTime: pastDateTime, errMessage: `The date and time of the eviction must be in the future`, errInlineMessage: `The date and time of the eviction must be in the future` },
    ],
  },
};
