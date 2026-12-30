export const payTheClaimFeeConfirm = (testTitle: string) => ({
  mainHeader: `Gorfodi'r gorchymyn`,
  payHMCTSTextLabel: testTitle.includes('Warrant')
    ? `Pay £152 for HM Courts and Tribunals Service to review your application` // Displayed in English in AAT
    : `Pay £82 for HM Courts and Tribunals Service to review your application`, // Displayed in English in AAT
  weHaveSavedTextLabel: testTitle.includes('Warrant')
    ? `We have saved your application, but you still need to pay for it before we can review it. This costs £152` // Displayed in English in AAT
    : `We have saved your application, but you still need to pay for it before we can review it. This costs £82`, // Displayed in English in AAT
  weCannotReviewTextLabel: `We cannot review your application until you pay this fee.`, // Displayed in English in AAT
  closeAndReturnButton: `Cau a dychwelyd i fanylion yr achos`,
  payYourApplicationFeeLink: `Pay your application fee` // Displayed in English in AAT
});
