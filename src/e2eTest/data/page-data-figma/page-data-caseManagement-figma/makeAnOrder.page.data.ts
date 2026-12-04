// The judge's "Make an order" page, served by pcs-frontend (src/main/views/make-order.njk).
export const makeAnOrder = {
  mainHeader: `Make an order`,
  freeFormTab: `Free form`,
  staffMessageCheckbox: `Staff message`,
  messageForCourtStaffLabel: `Message for court staff`,
  sendOrderForReviewButton: `Send order to caseworker for review`,
  saveAsDraftButton: `Save as draft`,
  staffMessageInput: `Please check the possession date with the claimant before issue.`,
  addedWordingInput: `The defendant may apply to vary this order within 7 days of service.`,
};

// Shown to the judge once the order has gone to the caseworker.
export const orderSentForReview = {
  mainHeader: `Order sent to caseworker for review`,
  whatHappensNextParagraph: `A caseworker will review the order.`,
};
