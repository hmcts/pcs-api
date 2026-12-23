export const payTheClaimFeeConfirm = (testTitle: string) => ({
  mainHeader: `Gorfodi'r gorchymyn`,
  // The fee text and the pay link are not translated in the app yet, so they show in English on the Welsh page
  payHMCTSTextLabel: testTitle.includes('Warrant')
    ? `Pay £152 for HM Courts and Tribunals Service to review your application`
    : `Pay £82 for HM Courts and Tribunals Service to review your application`,
  weHaveSavedTextLabel: testTitle.includes('Warrant')
    ? `We have saved your application, but you still need to pay for it before we can review it. This costs £152`
    : `We have saved your application, but you still need to pay for it before we can review it. This costs £82`,
  weCannotReviewTextLabel: `We cannot review your application until you pay this fee.`,
  closeAndReturnButton: `Cau a dychwelyd i fanylion yr achos`,
  payYourApplicationFeeLink: `Pay your application fee`
});
