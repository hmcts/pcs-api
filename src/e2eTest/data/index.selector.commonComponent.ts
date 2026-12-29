import * as englishDataCommonComponent from './page-data/page-data-common-component';
import * as welshDataCommonComponent from './page-data-cy/page-data-common-component-cy';

// Welsh: a page without a .cy file fails the test that uses it with 'Welsh page data file not found'.
const notFound = (page: string) => new Proxy({}, { get: (_t, key) => { if (typeof key === 'string' && key !== 'then') throw new Error(`Welsh page data file not found: ${page}.page.data.cy.ts`); } });
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? Object.fromEntries(Object.keys(englishDataCommonComponent).map(page => [page, page in welshDataCommonComponent ? welshDataCommonComponent[page as keyof typeof welshDataCommonComponent] : notFound(page)]))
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
