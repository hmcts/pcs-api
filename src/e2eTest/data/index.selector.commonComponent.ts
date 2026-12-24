import * as englishData from './page-data';
import * as englishDataFigma from './page-data-figma';
import * as welshData from './page-data-figma-cy';
import * as englishDataCommonComponent from './page-data-figma/page-data-common-component';
import * as welshDataCommonComponent from './page-data-cy/page-data-common-component-cy';
import { beforeYouStart as englishBeforeYouStart } from './page-data/beforeYouStart.page.data';
import { checkYourAnswersCaseLinking as englishCheckYourAnswersCaseLinking } from './page-data/checkYourAnswersCaseLinking.page.data';
import { selectCasesToLink as englishSelectCasesToLink } from './page-data/selectCaseToLink.page.data';
import { selectCasesToUnLink as englishSelectCasesToUnLink } from './page-data/selectCasesToUnLink.page.data';
import { history as englishHistory } from './page-data/history.page.data';
import { checkAndSubmit as englishCheckAndSubmit } from './page-data-figma/page-data-legalRepresentative/checkAndSubmit.page.data';
import { clientDetails as englishClientDetails } from './page-data-figma/page-data-legalRepresentative/clientDetails.page.data';
import { noc as englishNoc } from './page-data-figma/page-data-legalRepresentative/noc.page.data';
import { noticeOfChangeSuccessful as englishNoticeOfChangeSuccessful } from './page-data-figma/page-data-legalRepresentative/noticeOfChangeSuccessful.page.data';

/**
 * Page data for the Common Component tests: Welsh when RUN_E2E_IN_WELSH=true, English otherwise.
 * The Common Component pages come from page-data-cy/page-data-common-component-cy (Welsh) and
 * page-data-figma/page-data-common-component (English). Any other page with no Welsh file
 * (no entry in page-data-figma-cy) falls back to its English data.
 */
const isWelsh = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true';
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
export const additionalReasonsForPossession = welsh.additionalReasonsForPossession ?? englishDataFigma.additionalReasonsForPossession;
export const addressCheckYourAnswers = welsh.addressCheckYourAnswers ?? englishData.addressCheckYourAnswers;
export const addressDetails = welsh.addressDetails ?? englishData.addressDetails;
export const alternativesToPossession = welsh.alternativesToPossession ?? englishDataFigma.alternativesToPossession;
export const checkYourAnswers = welsh.checkYourAnswers ?? englishData.checkYourAnswers;
export const checkingNotice = welsh.checkingNotice ?? englishDataFigma.checkingNotice;
export const claimLanguageUsed = welsh.claimLanguageUsed ?? englishDataFigma.claimLanguageUsed;
export const claimType = welsh.claimType ?? englishDataFigma.claimType;
export const claimantCircumstances = welsh.claimantCircumstances ?? englishDataFigma.claimantCircumstances;
export const claimantInformation = welsh.claimantInformation ?? englishDataFigma.claimantInformation;
export const claimantType = welsh.claimantType ?? englishDataFigma.claimantType;
export const completingYourClaim = welsh.completingYourClaim ?? englishDataFigma.completingYourClaim;
export const confirm = welsh.confirm ?? englishDataFigma.confirm;
export const contactPreferences = welsh.contactPreferences ?? englishDataFigma.contactPreferences;
export const createCase = welsh.createCase ?? englishData.createCase;
export const defendantCircumstances = welsh.defendantCircumstances ?? englishDataFigma.defendantCircumstances;
export const defendantDetails = welsh.defendantDetails ?? englishDataFigma.defendantDetails;
export const generalApplication = welsh.generalApplication ?? englishDataFigma.generalApplication;
export const groundsForPossession = welsh.groundsForPossession ?? englishDataFigma.groundsForPossession;
export const housingPossessionClaim = welsh.housingPossessionClaim ?? englishData.housingPossessionClaim;
export const mediationAndSettlement = welsh.mediationAndSettlement ?? englishDataFigma.mediationAndSettlement;
export const moneyJudgment = welsh.moneyJudgment ?? englishDataFigma.moneyJudgment;
export const preactionProtocol = welsh.preactionProtocol ?? englishDataFigma.preactionProtocol;
export const provideMoreDetailsOfClaim = welsh.provideMoreDetailsOfClaim ?? englishDataFigma.provideMoreDetailsOfClaim;
export const reasonsForPossession = welsh.reasonsForPossession ?? englishData.reasonsForPossession;
export const rentArrears = welsh.rentArrears ?? englishDataFigma.rentArrears;
export const rentDetails = welsh.rentDetails ?? englishDataFigma.rentDetails;
export const resumeClaim = welsh.resumeClaim ?? englishData.resumeClaim;
export const resumeClaimOptions = welsh.resumeClaimOptions ?? englishData.resumeClaimOptions;
export const statementOfTruth = welsh.statementOfTruth ?? englishDataFigma.statementOfTruth;
export const tenancyLicenceDetails = welsh.tenancyLicenceDetails ?? englishDataFigma.tenancyLicenceDetails;
export const underlesseeMortgageeEntitledToClaimRelief = welsh.underlesseeMortgageeEntitledToClaimRelief ?? englishDataFigma.underlesseeMortgageeEntitledToClaimRelief;
export const wantToUploadDocuments = welsh.wantToUploadDocuments ?? englishDataFigma.wantToUploadDocuments;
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
  [englishDataFigma.additionalReasonsForPossession, welshData.additionalReasonsForPossession],
  [englishData.addressCheckYourAnswers, welshData.addressCheckYourAnswers],
  [englishData.addressDetails, welshData.addressDetails],
  [englishDataFigma.alternativesToPossession, welshData.alternativesToPossession],
  [englishData.checkYourAnswers, welshData.checkYourAnswers],
  [englishDataFigma.checkingNotice, welshData.checkingNotice],
  [englishDataFigma.claimLanguageUsed, welshData.claimLanguageUsed],
  [englishDataFigma.claimType, welshData.claimType],
  [englishDataFigma.claimantCircumstances, welshData.claimantCircumstances],
  [englishDataFigma.claimantInformation, welshData.claimantInformation],
  [englishDataFigma.claimantType, welshData.claimantType],
  [englishDataFigma.completingYourClaim, welshData.completingYourClaim],
  [englishDataFigma.confirm, welshData.confirm],
  [englishDataFigma.contactPreferences, welshData.contactPreferences],
  [englishData.createCase, welshData.createCase],
  [englishDataFigma.defendantCircumstances, welshData.defendantCircumstances],
  [englishDataFigma.defendantDetails, welshData.defendantDetails],
  [englishDataFigma.generalApplication, welshData.generalApplication],
  [englishDataFigma.groundsForPossession, welshData.groundsForPossession],
  [englishData.housingPossessionClaim, welshData.housingPossessionClaim],
  [englishDataFigma.mediationAndSettlement, welshData.mediationAndSettlement],
  [englishDataFigma.moneyJudgment, welshData.moneyJudgment],
  [englishDataFigma.preactionProtocol, welshData.preactionProtocol],
  [englishDataFigma.provideMoreDetailsOfClaim, welshData.provideMoreDetailsOfClaim],
  [englishData.reasonsForPossession, welshData.reasonsForPossession],
  [englishDataFigma.rentArrears, welshData.rentArrears],
  [englishDataFigma.rentDetails, welshData.rentDetails],
  [englishData.resumeClaim, welshData.resumeClaim],
  [englishData.resumeClaimOptions, welshData.resumeClaimOptions],
  [englishDataFigma.statementOfTruth, welshData.statementOfTruth],
  [englishDataFigma.tenancyLicenceDetails, welshData.tenancyLicenceDetails],
  [englishDataFigma.underlesseeMortgageeEntitledToClaimRelief, welshData.underlesseeMortgageeEntitledToClaimRelief],
  [englishDataFigma.wantToUploadDocuments, welshData.wantToUploadDocuments],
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
