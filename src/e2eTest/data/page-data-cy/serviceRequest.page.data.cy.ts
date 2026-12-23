import { serviceRequest as serviceRequestEnglish } from '@data/page-data/serviceRequest.page.data';

// Welsh text taken from the Service Request tab and payment pages on a Welsh session. Keys not listed here
// have not been seen in Welsh yet, so they keep the English text.
export const serviceRequest = {
  ...serviceRequestEnglish,
  amountToPayLabel: `Swm i’w dalu`,
  payByAccountRadioOption: `Talu ffi drwy ddefnyddio Taliad Drwy Gyfrif (PBA)`,
  payByCardRadioOption: `Talu gyda cherdyn credyd neu ddebyd`,
  selectPBALabel: `Dewis PBA`,
  pbaReferenceLable: `Rhowch gyfeirnod ar gyfer cyfriflenni eich cyfrif PBA`,
  continueButton: `Parhau`,
  confirmPaymentButton: `Cadarnhau’r taliad`,
  notPaidStatus: `Heb dalu`,
  paymentSuccessMainHeader: `Taliad yn llwyddiannus`,
  payNowLink: `Talwch nawr`,
  reviewLink: `Adolygu`,
  // On a new case the app can show this placeholder until the Welsh translation has loaded
  notPaidStatusWhileTranslating: `Not paid [Translation in progress]`,
};
