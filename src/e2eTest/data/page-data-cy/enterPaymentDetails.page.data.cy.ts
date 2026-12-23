import { enterPaymentDetails as enterPaymentDetailsEnglish } from '@data/page-data/enterPaymentDetails.page.data';

// GOV.UK Pay follows the Welsh setting. Text taken from the Welsh card payment page; inputs stay the same.
export const enterPaymentDetails = {
  ...enterPaymentDetailsEnglish,
  mainHeader: `Rhowch fanylion taliad`,
  cardDetailsMainHeader: `Rhowch fanylion y cerdyn`,
  cardNoLabel: `Rhif cerdyn`,
  monthTextLabel: `Mis`,
  yearTextLabel: `Blwyddyn`,
  nameOnCardLabel: `Enw ar y cerdyn`,
  cardSecurityCodeLabel: `Cod diogelwch y cerdyn`,
  addressLine1TextLabel: `Llinell cyfeiriad 1`,
  addressLine2TextLabel: `Llinell cyfeiriad 2 (dewisol)`,
  townOrCityTextLabel: `Tref neu ddinas`,
  countryLabel: `Gwlad neu diriogaeth`,
  postcodeTextLabel: `Cod post`,
  emailLabel: `E-bost`,
  continueButton: `Parhau`,
  cancelPaymentButton: `Canslo’r taliad`
};
