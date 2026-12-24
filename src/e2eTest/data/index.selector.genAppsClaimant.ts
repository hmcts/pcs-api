import * as englishDataGenAppsClaimant from './page-data/page-data-genApps-claimant';
import * as welshDataGenAppsClaimant from './page-data-cy/page-data-genApps-claimant-cy';

// Welsh: a page without a .cy file fails the test that uses it with 'Welsh page data file not found'.
const notFound = (page: string) => new Proxy({}, { get: (_t, key) => { if (typeof key === 'string' && key !== 'then') throw new Error(`Welsh page data file not found: ${page}.page.data.cy.ts`); } });
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? Object.fromEntries(Object.keys(englishDataGenAppsClaimant).map(page => [page, page in welshDataGenAppsClaimant ? welshDataGenAppsClaimant[page as keyof typeof welshDataGenAppsClaimant] : notFound(page)]))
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
