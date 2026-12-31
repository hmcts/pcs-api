import * as englishData from './page-data';
import * as englishDataCommonComponent from './page-data/page-data-common-component';
import * as welshDataCommonComponent from './page-data-cy/page-data-common-component-cy';
import * as welshDataPageDataCy from './page-data-cy';
import { beforeYouStart as englishBeforeYouStart } from './page-data/beforeYouStart.page.data';
import { checkYourAnswersCaseLinking as englishCheckYourAnswersCaseLinking } from './page-data/checkYourAnswersCaseLinking.page.data';
import { selectCasesToLink as englishSelectCasesToLink } from './page-data/selectCasesToLink.page.data';
import { selectCasesToUnLink as englishSelectCasesToUnLink } from './page-data/selectCasesToUnLink.page.data';
import { history as englishHistory } from './page-data/history.page.data';
import { checkAndSubmit as englishCheckAndSubmit } from './page-data/page-data-legalRepresentative/checkAndSubmit.page.data';
import { clientDetails as englishClientDetails } from './page-data/page-data-legalRepresentative/clientDetails.page.data';
import { noc as englishNoc } from './page-data/page-data-legalRepresentative/noc.page.data';
import { noticeOfChangeSuccessful as englishNoticeOfChangeSuccessful } from './page-data/page-data-legalRepresentative/noticeOfChangeSuccessful.page.data';

/**
 * Page data for the Common Component tests: Welsh when RUN_E2E_IN_WELSH=true, English otherwise.
 * Welsh data comes from page-data-cy (the Make a claim journey) and
 * page-data-cy/page-data-common-component-cy (the Common Component pages, home and the other
 * pages these tests use). The 17 Common Component pages take their English data from
 * page-data/page-data-common-component; any other page with no Welsh file falls back to English.
 */
const isWelsh = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true';
// page-data-cy holds the Make a claim journey; page-data-common-component-cy wins where both have a page (home).
const welshData = { ...welshDataPageDataCy, ...welshDataCommonComponent };
const welsh: Partial<typeof welshData> = isWelsh ? welshData : {};

export const caseList = welsh.caseList ?? englishData.caseList;
export const caseSummary = welsh.caseSummary ?? englishData.caseSummary;
export const home = welsh.home ?? englishData.home;

export const cancelPayment = welsh.cancelPayment ?? englishData.cancelPayment;
export const confirmYourPayment = welsh.confirmYourPayment ?? englishData.confirmYourPayment;
export const enterPaymentDetails = welsh.enterPaymentDetails ?? englishData.enterPaymentDetails;
export const history = welsh.history ?? englishHistory;
export const serviceRequest = welsh.serviceRequest ?? englishData.serviceRequest;

export const beforeYouStart = welsh.beforeYouStart ?? englishBeforeYouStart;
export const checkYourAnswersCaseLinking = welsh.checkYourAnswersCaseLinking ?? englishCheckYourAnswersCaseLinking;
export const selectCasesToLink = welsh.selectCasesToLink ?? englishSelectCasesToLink;
export const selectCasesToUnLink = welsh.selectCasesToUnLink ?? englishSelectCasesToUnLink;

export const checkAndSubmit = welsh.checkAndSubmit ?? englishCheckAndSubmit;
export const clientDetails = welsh.clientDetails ?? englishClientDetails;
export const noc = welsh.noc ?? englishNoc;
export const noticeOfChangeSuccessful = welsh.noticeOfChangeSuccessful ?? englishNoticeOfChangeSuccessful;

const selectedDataCommonComponent = isWelsh
  ? welshDataCommonComponent
  : englishDataCommonComponent;

const dataCommonComponent = selectedDataCommonComponent as typeof welshDataCommonComponent;

export const {
  addCommentsForFlag,
  challengedAccessSuccess,
  challengedCaseDetails,
  confirmStatusForFlag,
  globalSearch,
  manageCaseFlags,
  noResultFound,
  reviewFlagDetails,
  reviewSupport,
  searchResults,
  selectFlagType,
  specialMeasureForFlag,
  updateFlagComments,
  viewCaseFlag,
  whereShouldThisFlagBeAdded,
  whyDoYouNeedToAccessThisCase,
  workAccess
} = dataCommonComponent;

// Make a claim journey (used by groupAccess through createCase.action)
export const additionalReasonsForPossession = welsh.additionalReasonsForPossession ?? englishData.additionalReasonsForPossession;
export const addressCheckYourAnswers = welsh.addressCheckYourAnswers ?? englishData.addressCheckYourAnswers;
export const addressDetails = welsh.addressDetails ?? englishData.addressDetails;
export const alternativesToPossession = welsh.alternativesToPossession ?? englishData.alternativesToPossession;
export const checkYourAnswers = welsh.checkYourAnswers ?? englishData.checkYourAnswers;
export const checkingNotice = welsh.checkingNotice ?? englishData.checkingNotice;
export const claimLanguageUsed = welsh.claimLanguageUsed ?? englishData.claimLanguageUsed;
export const claimType = welsh.claimType ?? englishData.claimType;
export const claimantCircumstances = welsh.claimantCircumstances ?? englishData.claimantCircumstances;
export const claimantInformation = welsh.claimantInformation ?? englishData.claimantInformation;
export const claimantType = welsh.claimantType ?? englishData.claimantType;
export const completingYourClaim = welsh.completingYourClaim ?? englishData.completingYourClaim;
export const confirm = welsh.confirm ?? englishData.confirm;
export const contactPreferences = welsh.contactPreferences ?? englishData.contactPreferences;
export const createCase = welsh.createCase ?? englishData.createCase;
export const defendantCircumstances = welsh.defendantCircumstances ?? englishData.defendantCircumstances;
export const defendantDetails = welsh.defendantDetails ?? englishData.defendantDetails;
export const generalApplication = welsh.generalApplication ?? englishData.generalApplication;
export const groundsForPossession = welsh.groundsForPossession ?? englishData.groundsForPossession;
export const startTheService = welsh.startTheService ?? englishData.startTheService;
export const mediationAndSettlement = welsh.mediationAndSettlement ?? englishData.mediationAndSettlement;
export const moneyJudgment = welsh.moneyJudgment ?? englishData.moneyJudgment;
export const preactionProtocol = welsh.preactionProtocol ?? englishData.preactionProtocol;
export const provideMoreDetailsOfClaim = welsh.provideMoreDetailsOfClaim ?? englishData.provideMoreDetailsOfClaim;
export const reasonsForPossession = welsh.reasonsForPossession ?? englishData.reasonsForPossession;
export const rentArrears = welsh.rentArrears ?? englishData.rentArrears;
export const rentDetails = welsh.rentDetails ?? englishData.rentDetails;
export const resumeClaim = welsh.resumeClaim ?? englishData.resumeClaim;
export const resumeClaimOptions = welsh.resumeClaimOptions ?? englishData.resumeClaimOptions;
export const statementOfTruth = welsh.statementOfTruth ?? englishData.statementOfTruth;
export const tenancyLicenceDetails = welsh.tenancyLicenceDetails ?? englishData.tenancyLicenceDetails;
export const underlesseeMortgageeEntitledToClaimRelief = welsh.underlesseeMortgageeEntitledToClaimRelief ?? englishData.underlesseeMortgageeEntitledToClaimRelief;
export const wantToUploadDocuments = welsh.wantToUploadDocuments ?? englishData.wantToUploadDocuments;
export const whatAreYourGroundsForPossession = welsh.whatAreYourGroundsForPossession ?? englishData.whatAreYourGroundsForPossession;

/** Every page above as [English data, Welsh data], for helpers that need both languages. */
const PAGE_PAIRS: Array<[unknown, unknown]> = [
  [englishData.caseList, welshData.caseList],
  [englishData.caseSummary, welshData.caseSummary],
  [englishData.home, welshData.home],
  [englishData.cancelPayment, welshData.cancelPayment],
  [englishData.confirmYourPayment, welshData.confirmYourPayment],
  [englishData.enterPaymentDetails, welshData.enterPaymentDetails],
  [englishHistory, welshData.history],
  [englishData.serviceRequest, welshData.serviceRequest],
  [englishBeforeYouStart, welshData.beforeYouStart],
  [englishCheckYourAnswersCaseLinking, welshData.checkYourAnswersCaseLinking],
  [englishSelectCasesToLink, welshData.selectCasesToLink],
  [englishSelectCasesToUnLink, welshData.selectCasesToUnLink],
  [englishCheckAndSubmit, welshData.checkAndSubmit],
  [englishClientDetails, welshData.clientDetails],
  [englishNoc, welshData.noc],
  [englishNoticeOfChangeSuccessful, welshData.noticeOfChangeSuccessful],
  [englishDataCommonComponent.addCommentsForFlag, welshData.addCommentsForFlag],
  [englishDataCommonComponent.challengedAccessSuccess, welshData.challengedAccessSuccess],
  [englishDataCommonComponent.challengedCaseDetails, welshData.challengedCaseDetails],
  [englishDataCommonComponent.confirmStatusForFlag, welshData.confirmStatusForFlag],
  [englishDataCommonComponent.globalSearch, welshData.globalSearch],
  [englishDataCommonComponent.manageCaseFlags, welshData.manageCaseFlags],
  [englishDataCommonComponent.noResultFound, welshData.noResultFound],
  [englishDataCommonComponent.reviewFlagDetails, welshData.reviewFlagDetails],
  [englishDataCommonComponent.reviewSupport, welshData.reviewSupport],
  [englishDataCommonComponent.searchResults, welshData.searchResults],
  [englishDataCommonComponent.selectFlagType, welshData.selectFlagType],
  [englishDataCommonComponent.specialMeasureForFlag, welshData.specialMeasureForFlag],
  [englishDataCommonComponent.updateFlagComments, welshData.updateFlagComments],
  [englishDataCommonComponent.viewCaseFlag, welshData.viewCaseFlag],
  [englishDataCommonComponent.whereShouldThisFlagBeAdded, welshData.whereShouldThisFlagBeAdded],
  [englishDataCommonComponent.whyDoYouNeedToAccessThisCase, welshData.whyDoYouNeedToAccessThisCase],
  [englishDataCommonComponent.workAccess, welshData.workAccess],
  [englishData.additionalReasonsForPossession, welshData.additionalReasonsForPossession],
  [englishData.addressCheckYourAnswers, welshData.addressCheckYourAnswers],
  [englishData.addressDetails, welshData.addressDetails],
  [englishData.alternativesToPossession, welshData.alternativesToPossession],
  [englishData.checkYourAnswers, welshData.checkYourAnswers],
  [englishData.checkingNotice, welshData.checkingNotice],
  [englishData.claimLanguageUsed, welshData.claimLanguageUsed],
  [englishData.claimType, welshData.claimType],
  [englishData.claimantCircumstances, welshData.claimantCircumstances],
  [englishData.claimantInformation, welshData.claimantInformation],
  [englishData.claimantType, welshData.claimantType],
  [englishData.completingYourClaim, welshData.completingYourClaim],
  [englishData.confirm, welshData.confirm],
  [englishData.contactPreferences, welshData.contactPreferences],
  [englishData.createCase, welshData.createCase],
  [englishData.defendantCircumstances, welshData.defendantCircumstances],
  [englishData.defendantDetails, welshData.defendantDetails],
  [englishData.generalApplication, welshData.generalApplication],
  [englishData.groundsForPossession, welshData.groundsForPossession],
  [englishData.startTheService, welshData.startTheService],
  [englishData.mediationAndSettlement, welshData.mediationAndSettlement],
  [englishData.moneyJudgment, welshData.moneyJudgment],
  [englishData.preactionProtocol, welshData.preactionProtocol],
  [englishData.provideMoreDetailsOfClaim, welshData.provideMoreDetailsOfClaim],
  [englishData.reasonsForPossession, welshData.reasonsForPossession],
  [englishData.rentArrears, welshData.rentArrears],
  [englishData.rentDetails, welshData.rentDetails],
  [englishData.resumeClaim, welshData.resumeClaim],
  [englishData.resumeClaimOptions, welshData.resumeClaimOptions],
  [englishData.statementOfTruth, welshData.statementOfTruth],
  [englishData.tenancyLicenceDetails, welshData.tenancyLicenceDetails],
  [englishData.underlesseeMortgageeEntitledToClaimRelief, welshData.underlesseeMortgageeEntitledToClaimRelief],
  [englishData.wantToUploadDocuments, welshData.wantToUploadDocuments],
  [englishData.whatAreYourGroundsForPossession, welshData.whatAreYourGroundsForPossession]
];

/**
 * In Welsh runs, every [English, Welsh] string pair found at the same key of an English page-data
 * object and its Welsh file (empty Welsh values are left out). Returns [] in English runs.
 */
export function welshTextPairs(): Array<[string, string]> {
  if (!isWelsh) {
    return [];
  }
  const out: Array<[string, string]> = [];
  const walk = (en: unknown, cy: unknown): void => {
    if (typeof en === 'string' && typeof cy === 'string') {
      if (en.trim() && cy.trim()) out.push([en, cy]);
    } else if (en && cy && typeof en === 'object' && typeof cy === 'object') {
      for (const key of Object.keys(en as object)) {
        walk((en as Record<string, unknown>)[key], (cy as Record<string, unknown>)[key]);
      }
    }
  };
  PAGE_PAIRS.forEach(([en, cy]) => walk(en, cy));
  return out;
}
