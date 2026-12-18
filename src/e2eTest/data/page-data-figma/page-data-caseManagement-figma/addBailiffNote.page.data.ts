// pcs-frontend: src/main/steps/add-bailiff-note/add-note (character-count field "noteContent", maxLength 6800).
const noteMaxLength = 6800;

export const addBailiffNote = {
  mainHeader: `Add bailiff note`,
  evictionDetailsHeader: `Eviction details`,
  claimantTypeParagraph: `Claimant type`,
  claimantsParagraph: `Claimants`,
  defendantsParagraph: `Defendants`,
  addNoteTextLabel: `Add note`,
  youHaveCharactersRemainingParagraph: `You have 6,800 characters remaining`,
  submitButton: `Submit`,
  cancelLink: `Cancel`,
  // Letters, numbers and the special characters AC05 lists; emoji are rejected by pcs-frontend.
  noteWithSpecialCharactersInput: `Bailiff note: gate code 1234 * ( ) - & / ? ! £ % "quoted" 'apostrophe'`,
  secondNoteInput: `Second bailiff note: dog on site, ring before entry`,
  thereIsAProblemErrorMessageHeader: `There is a problem`,
  errorValidation: `YES`,
  errorValidationType: { one: `textField` },
  errorValidationField: {
    errorTextField: [
      { type: `empty`, input: `EMPTY`, errMessage: `Enter a note` },
      { type: `moreThanMax`, input: noteMaxLength + 1, errMessage: `Must be ${noteMaxLength} characters or less` },
    ],
  },
};
