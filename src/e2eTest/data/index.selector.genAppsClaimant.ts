import * as englishDataGenAppsClaimant from './page-data-figma/page-data-genApps-claimant-figma';
import * as welshDataGenAppsClaimant from './page-data-cy/page-data-genApps-claimant-cy';

// Pages without a Welsh file fall back to English.
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? { ...englishDataGenAppsClaimant, ...welshDataGenAppsClaimant }
  : englishDataGenAppsClaimant;

const data = selectedData as typeof englishDataGenAppsClaimant;

export const {
  applicationSubmitted,
  areThereAnyReasonsThatThisApplicationShouldNotBeShared,
  askTheCourtToMakeAnOrder,
  askTheCourtToSetAsideTheOrder,
  askToAdjournTheCourtHearing,
  checkYourAnswersClaimantGenApps,
  chooseAnApplication,
  confirmGenApps,
  confirmYourPaymentGenApps,
  doYouWantToUploadDocumentsToSupportYourApplication,
  haveTheyAlreadyAppliedForHelpWithFees,
  haveYouAskedTheOtherPartiesAgreedToThisApplication,
  helpPayingTheFee,
  isTheCourtHearingInTheNext14Days,
  paymentDetails,
  selectParty,
  serviceRequestGenApps,
  statementOfTruthClaimant,
  uploadDocumentsToSupportYourApplication,
  whatOrderDoYouWantTheCourtToMakeAndWhy,
  whichLanguageDidYouUseToCompleteThisService,
  youNeedToApplyForHelpWithYourApplicationFee
} = data;
