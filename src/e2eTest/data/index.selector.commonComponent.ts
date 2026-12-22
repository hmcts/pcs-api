import * as englishData from './page-data';
import * as englishDataFigma from './page-data-figma';
import * as welshData from './page-data-figma-cy';
import { beforeYouStart as englishBeforeYouStart } from './page-data/beforeYouStart.page.data';
import { checkYourAnswersCaseLinking as englishCheckYourAnswersCaseLinking } from './page-data/checkYourAnswersCaseLinking.page.data';
import { selectCasesToLink as englishSelectCasesToLink } from './page-data/selectCaseToLink.page.data';
import { selectCasesToUnLink as englishSelectCasesToUnLink } from './page-data/selectCasesToUnLink.page.data';
import { history as englishHistory } from './page-data/history.page.data';
import { reviewSupport as englishReviewSupport } from './page-data-figma/page-data-common-component/reviewSupport.page.data';
import { checkAndSubmit as englishCheckAndSubmit } from './page-data-figma/page-data-legalRepresentative/checkAndSubmit.page.data';
import { clientDetails as englishClientDetails } from './page-data-figma/page-data-legalRepresentative/clientDetails.page.data';
import { noc as englishNoc } from './page-data-figma/page-data-legalRepresentative/noc.page.data';
import { noticeOfChangeSuccessful as englishNoticeOfChangeSuccessful } from './page-data-figma/page-data-legalRepresentative/noticeOfChangeSuccessful.page.data';

/**
 * Page data for the Common Component tests: Welsh when RUN_E2E_IN_WELSH=true, English otherwise.
 * A page with no Welsh file (no entry in page-data-figma-cy) falls back to its English data.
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

export const addCommentsForFlag = welsh.addCommentsForFlag ?? englishDataFigma.addCommentsForFlag;
export const challengedAccessSuccess = welsh.challengedAccessSuccess ?? englishDataFigma.challengedAccessSuccess;
export const challengedCaseDetails = welsh.challengedCaseDetails ?? englishDataFigma.challengedCaseDetails;
export const confirmStatusForFlag = welsh.confirmStatusForFlag ?? englishDataFigma.confirmStatusForFlag;
export const globalSearch = welsh.globalSearch ?? englishDataFigma.globalSearch;
export const manageCaseFlags = welsh.manageCaseFlags ?? englishDataFigma.manageCaseFlags;
export const noResultFound = welsh.noResultFound ?? englishDataFigma.noResultFound;
export const reviewFlagDetails = welsh.reviewFlagDetails ?? englishDataFigma.reviewFlagDetails;
export const reviewSupport = welsh.reviewSupport ?? englishReviewSupport;
export const searchResults = welsh.searchResults ?? englishDataFigma.searchResults;
export const selectFlagType = welsh.selectFlagType ?? englishDataFigma.selectFlagType;
export const specialMeasureForFlag = welsh.specialMeasureForFlag ?? englishDataFigma.specialMeasureForFlag;
export const updateFlagComments = welsh.updateFlagComments ?? englishDataFigma.updateFlagComments;
export const viewCaseFlag = welsh.viewCaseFlag ?? englishDataFigma.viewCaseFlag;
export const whereShouldThisFlagBeAdded = welsh.whereShouldThisFlagBeAdded ?? englishDataFigma.whereShouldThisFlagBeAdded;
export const whyDoYouNeedToAccessThisCase = welsh.whyDoYouNeedToAccessThisCase ?? englishDataFigma.whyDoYouNeedToAccessThisCase;
export const workAccess = welsh.workAccess ?? englishDataFigma.workAccess;
