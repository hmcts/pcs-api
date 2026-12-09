// The caseworker's "Review the order" page, served by pcs-frontend (src/main/views/confirm-order-review/review.njk).
export const reviewTheOrder = {
  captionText: `Confirm order review`,
  mainHeader: `Review the order`,
  caseReferenceLabel: `Case reference:`,
  caseNameSeparator: ` vs `,
  freeFormWarningText: `The Judge has created a custom order. Review the full order before issuing`,
  judgeEditsBannerTitle: `The Judge edited this order`,
  judgeAddedWordingText: `The Judge added wording to the order. Check the wording and any follow-up before issue`,
  messageFromTheJudgeHeader: `Message from the Judge`,
  orderToIssueHeader: `Order to issue`,
  restoreJudgesWordingButton: `Restore the Judge's wording`,
  queryForTheJudgeQuestion: `Do you have a query for the Judge?`,
  sendQueryToJudgeCheckbox: `Send query to Judge`,
  yourQueryForTheJudgeLabel: `Your query for the Judge`,
  continueButton: `Continue`,
  returnToJudgeButton: `Return to Judge`,
  cancelLink: `Cancel`,
  caseworkerEditInput: ` Served by the court bailiff.`,
  queryInput: `Paragraph 2 names a defendant who is not on this claim. Please confirm who it should be.`,
  thereIsAProblemErrorHeader: `There is a problem`,
  selectSendQueryErrorMessage: `Select 'Send query to Judge' and enter your query to return the order`,
  enterYourQueryErrorMessage: `Enter your query for the Judge`,
};

// The page after Continue, where court staff record what the order says before issuing it.
export const recordAndIssue = {
  mainHeader: `Record and issue`,
};

// Shown when the caseworker returns the order to the judge.
export const orderReferredToJudge = {
  mainHeader: `Referred to Judge`,
  closeAndReturnLink: `Close and return to case summary`,
};

// The caseworker's Work Allocation task on the case's Tasks tab, from pcs-api's confirm-order-review task template.
export const confirmOrderReviewTask = {
  tasksTab: `Tasks`,
  assignToMeLink: `Assign to me`,
  // pcs-api words the order type in the task link (OrderTasks.inWords): "free form" for a free form order.
  reviewOrderLink: `Review the free form order`,
};
