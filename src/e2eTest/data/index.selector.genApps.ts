import * as englishDataGenApps from './page-data-figma/page-data-genApps-figma';
import * as welshDataGenApps from './page-data-cy/page-data-genApps-cy';

// Pages without a Welsh file fall back to English.
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? { ...englishDataGenApps, ...welshDataGenApps }
  : englishDataGenApps;

const data = selectedData as typeof englishDataGenApps;

export const {
  applicationSubmitted,
  areThereAnyReasonsThatThisApplicationShouldNotBeShared,
  askTheCourtToMakeAnOrder,
  askTheCourtToSetAsideTheOrder,
  askToAdjournTheCourtHearing,
  checkYourAnswersGenApps,
  chooseAnApplication,
  confirmGenApps,
  confirmYourPaymentGenApps,
  doYouWantToUploadDocumentsToSupportDefendantsApplication,
  hasTheDefendantAskedTheOtherPartiesAgreedToThisApplication,
  haveTheyAlreadyAppliedForHelpWithFees,
  helpPayingTheFee,
  isTheCourtHearingInTheNext14Days,
  paymentDetails,
  selectParty,
  serviceRequestGenApps,
  statementOfTruth,
  uploadDocumentsToSupportDefendantsApplication,
  whatOrderDoYouWantTheCourtToMakeAndWhy,
  whichLanguageDidYouUseToCompleteThisService,
  youNeedToApplyForHelpWithYourApplicationFee
} = data;
