import * as englishDataCommonComponent from './page-data-figma/page-data-common-component';
import * as welshDataCommonComponent from './page-data-cy/page-data-common-component-cy';

const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? welshDataCommonComponent
  : englishDataCommonComponent;

const data = selectedData as typeof welshDataCommonComponent;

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
} = data;
