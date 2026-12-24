import * as englishData from './page-data';
import * as englishDataCommonComponent from './page-data/page-data-common-component';
import * as welshDataCommonComponent from './page-data-cy/page-data-common-component-cy';
import { startTheService as welshStartTheService } from './page-data-cy/startTheService.page.data.cy';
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
 * All Welsh data comes from page-data-cy/page-data-common-component-cy. The 17 Common Component
 * pages take their English data from page-data/page-data-common-component; any other page
 * with no Welsh file falls back to its English data.
 */
const isWelsh = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true';
const welsh: Partial<typeof welshDataCommonComponent> = isWelsh ? welshDataCommonComponent : {};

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
export const startTheService = isWelsh ? welshStartTheService : englishData.startTheService;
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
  [englishData.caseList, welshDataCommonComponent.caseList],
  [englishData.caseSummary, welshDataCommonComponent.caseSummary],
  [englishData.home, welshDataCommonComponent.home],
  [englishData.cancelPayment, welshDataCommonComponent.cancelPayment],
  [englishData.confirmYourPayment, welshDataCommonComponent.confirmYourPayment],
  [englishData.enterPaymentDetails, welshDataCommonComponent.enterPaymentDetails],
  [englishHistory, welshDataCommonComponent.history],
  [englishData.serviceRequest, welshDataCommonComponent.serviceRequest],
  [englishBeforeYouStart, welshDataCommonComponent.beforeYouStart],
  [englishCheckYourAnswersCaseLinking, welshDataCommonComponent.checkYourAnswersCaseLinking],
  [englishSelectCasesToLink, welshDataCommonComponent.selectCasesToLink],
  [englishSelectCasesToUnLink, welshDataCommonComponent.selectCasesToUnLink],
  [englishCheckAndSubmit, welshDataCommonComponent.checkAndSubmit],
  [englishClientDetails, welshDataCommonComponent.clientDetails],
  [englishNoc, welshDataCommonComponent.noc],
  [englishNoticeOfChangeSuccessful, welshDataCommonComponent.noticeOfChangeSuccessful],
  [englishDataCommonComponent.addCommentsForFlag, welshDataCommonComponent.addCommentsForFlag],
  [englishDataCommonComponent.challengedAccessSuccess, welshDataCommonComponent.challengedAccessSuccess],
  [englishDataCommonComponent.challengedCaseDetails, welshDataCommonComponent.challengedCaseDetails],
  [englishDataCommonComponent.confirmStatusForFlag, welshDataCommonComponent.confirmStatusForFlag],
  [englishDataCommonComponent.globalSearch, welshDataCommonComponent.globalSearch],
  [englishDataCommonComponent.manageCaseFlags, welshDataCommonComponent.manageCaseFlags],
  [englishDataCommonComponent.noResultFound, welshDataCommonComponent.noResultFound],
  [englishDataCommonComponent.reviewFlagDetails, welshDataCommonComponent.reviewFlagDetails],
  [englishDataCommonComponent.reviewSupport, welshDataCommonComponent.reviewSupport],
  [englishDataCommonComponent.searchResults, welshDataCommonComponent.searchResults],
  [englishDataCommonComponent.selectFlagType, welshDataCommonComponent.selectFlagType],
  [englishDataCommonComponent.specialMeasureForFlag, welshDataCommonComponent.specialMeasureForFlag],
  [englishDataCommonComponent.updateFlagComments, welshDataCommonComponent.updateFlagComments],
  [englishDataCommonComponent.viewCaseFlag, welshDataCommonComponent.viewCaseFlag],
  [englishDataCommonComponent.whereShouldThisFlagBeAdded, welshDataCommonComponent.whereShouldThisFlagBeAdded],
  [englishDataCommonComponent.whyDoYouNeedToAccessThisCase, welshDataCommonComponent.whyDoYouNeedToAccessThisCase],
  [englishDataCommonComponent.workAccess, welshDataCommonComponent.workAccess],
  [englishData.additionalReasonsForPossession, welshDataCommonComponent.additionalReasonsForPossession],
  [englishData.addressCheckYourAnswers, welshDataCommonComponent.addressCheckYourAnswers],
  [englishData.addressDetails, welshDataCommonComponent.addressDetails],
  [englishData.alternativesToPossession, welshDataCommonComponent.alternativesToPossession],
  [englishData.checkYourAnswers, welshDataCommonComponent.checkYourAnswers],
  [englishData.checkingNotice, welshDataCommonComponent.checkingNotice],
  [englishData.claimLanguageUsed, welshDataCommonComponent.claimLanguageUsed],
  [englishData.claimType, welshDataCommonComponent.claimType],
  [englishData.claimantCircumstances, welshDataCommonComponent.claimantCircumstances],
  [englishData.claimantInformation, welshDataCommonComponent.claimantInformation],
  [englishData.claimantType, welshDataCommonComponent.claimantType],
  [englishData.completingYourClaim, welshDataCommonComponent.completingYourClaim],
  [englishData.confirm, welshDataCommonComponent.confirm],
  [englishData.contactPreferences, welshDataCommonComponent.contactPreferences],
  [englishData.createCase, welshDataCommonComponent.createCase],
  [englishData.defendantCircumstances, welshDataCommonComponent.defendantCircumstances],
  [englishData.defendantDetails, welshDataCommonComponent.defendantDetails],
  [englishData.generalApplication, welshDataCommonComponent.generalApplication],
  [englishData.groundsForPossession, welshDataCommonComponent.groundsForPossession],
  [englishData.startTheService, welshStartTheService],
  [englishData.mediationAndSettlement, welshDataCommonComponent.mediationAndSettlement],
  [englishData.moneyJudgment, welshDataCommonComponent.moneyJudgment],
  [englishData.preactionProtocol, welshDataCommonComponent.preactionProtocol],
  [englishData.provideMoreDetailsOfClaim, welshDataCommonComponent.provideMoreDetailsOfClaim],
  [englishData.reasonsForPossession, welshDataCommonComponent.reasonsForPossession],
  [englishData.rentArrears, welshDataCommonComponent.rentArrears],
  [englishData.rentDetails, welshDataCommonComponent.rentDetails],
  [englishData.resumeClaim, welshDataCommonComponent.resumeClaim],
  [englishData.resumeClaimOptions, welshDataCommonComponent.resumeClaimOptions],
  [englishData.statementOfTruth, welshDataCommonComponent.statementOfTruth],
  [englishData.tenancyLicenceDetails, welshDataCommonComponent.tenancyLicenceDetails],
  [englishData.underlesseeMortgageeEntitledToClaimRelief, welshDataCommonComponent.underlesseeMortgageeEntitledToClaimRelief],
  [englishData.wantToUploadDocuments, welshDataCommonComponent.wantToUploadDocuments],
  [englishData.whatAreYourGroundsForPossession, welshDataCommonComponent.whatAreYourGroundsForPossession]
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
