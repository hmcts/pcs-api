import * as englishData from './page-data';
import * as englishDataFigma from './page-data-figma';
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
 * All Welsh data comes from page-data-cy/page-data-common-component-cy. The 17 Common Component
 * pages take their English data from page-data-figma/page-data-common-component; any other page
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
  [englishDataFigma.additionalReasonsForPossession, welshDataCommonComponent.additionalReasonsForPossession],
  [englishData.addressCheckYourAnswers, welshDataCommonComponent.addressCheckYourAnswers],
  [englishData.addressDetails, welshDataCommonComponent.addressDetails],
  [englishDataFigma.alternativesToPossession, welshDataCommonComponent.alternativesToPossession],
  [englishData.checkYourAnswers, welshDataCommonComponent.checkYourAnswers],
  [englishDataFigma.checkingNotice, welshDataCommonComponent.checkingNotice],
  [englishDataFigma.claimLanguageUsed, welshDataCommonComponent.claimLanguageUsed],
  [englishDataFigma.claimType, welshDataCommonComponent.claimType],
  [englishDataFigma.claimantCircumstances, welshDataCommonComponent.claimantCircumstances],
  [englishDataFigma.claimantInformation, welshDataCommonComponent.claimantInformation],
  [englishDataFigma.claimantType, welshDataCommonComponent.claimantType],
  [englishDataFigma.completingYourClaim, welshDataCommonComponent.completingYourClaim],
  [englishDataFigma.confirm, welshDataCommonComponent.confirm],
  [englishDataFigma.contactPreferences, welshDataCommonComponent.contactPreferences],
  [englishData.createCase, welshDataCommonComponent.createCase],
  [englishDataFigma.defendantCircumstances, welshDataCommonComponent.defendantCircumstances],
  [englishDataFigma.defendantDetails, welshDataCommonComponent.defendantDetails],
  [englishDataFigma.generalApplication, welshDataCommonComponent.generalApplication],
  [englishDataFigma.groundsForPossession, welshDataCommonComponent.groundsForPossession],
  [englishData.housingPossessionClaim, welshDataCommonComponent.housingPossessionClaim],
  [englishDataFigma.mediationAndSettlement, welshDataCommonComponent.mediationAndSettlement],
  [englishDataFigma.moneyJudgment, welshDataCommonComponent.moneyJudgment],
  [englishDataFigma.preactionProtocol, welshDataCommonComponent.preactionProtocol],
  [englishDataFigma.provideMoreDetailsOfClaim, welshDataCommonComponent.provideMoreDetailsOfClaim],
  [englishData.reasonsForPossession, welshDataCommonComponent.reasonsForPossession],
  [englishDataFigma.rentArrears, welshDataCommonComponent.rentArrears],
  [englishDataFigma.rentDetails, welshDataCommonComponent.rentDetails],
  [englishData.resumeClaim, welshDataCommonComponent.resumeClaim],
  [englishData.resumeClaimOptions, welshDataCommonComponent.resumeClaimOptions],
  [englishDataFigma.statementOfTruth, welshDataCommonComponent.statementOfTruth],
  [englishDataFigma.tenancyLicenceDetails, welshDataCommonComponent.tenancyLicenceDetails],
  [englishDataFigma.underlesseeMortgageeEntitledToClaimRelief, welshDataCommonComponent.underlesseeMortgageeEntitledToClaimRelief],
  [englishDataFigma.wantToUploadDocuments, welshDataCommonComponent.wantToUploadDocuments],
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
