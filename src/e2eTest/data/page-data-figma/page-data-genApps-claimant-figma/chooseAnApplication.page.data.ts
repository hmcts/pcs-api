export const chooseAnApplication = {
  mainHeader: `Choose an application`,
  youCannotApplyToSuspendParagraph: `You cannot apply to suspend (stop or delay) an eviction online.`,
  youMustApplyByPostParagraph: `You must apply by post:`,
  readTheGuidanceLink: `read the guidance explaining how to suspend an eviction (GOV.UK, opens in a new tab)`,
  fillN244FormLink: `fill in the N244 form`,
  findYourLocalCourtLink: `find your local court`,
  sendTheCompletedFormList: `send the completed form to the court, or deliver it by hand`,
  whatDoYouWantToApplyForQuestion: `What do you want to apply for?`,
  adjournTheHearingRadioOption: `Adjourn (delay) the hearing - You can apply to change the claimant’s court hearing until a later time or date`,
  setAsideRadioOption: `Ask the court to set aside (cancel) a decision the court has made - You can ask the court to set aside its order if you have a good reason. For example, if you were unable to attend the court hearing because you were ill`,
  // 'Dynamic' keeps this out of the automatic page content check: it only shows when enforcement-enabled is on.
  transferToHighCourtDynamicRadioOption: `Transfer enforcement of the possession order to the High Court - For example, to apply for a writ of possession`,
  somethingElseRadioOption: `Something else - Make an application for something that is not listed above`,
  errorValidationType: { three: 'radioOptions' },
  errorValidationField: {
    errorRadioOption: [
      { type: 'none', input: '', errMessage: 'What do you want to apply for? is required' }
    ]
  },
  continueButton: `Continue`,
  previousButton: `Previous`,
  cancelLink: `Cancel`,
};
