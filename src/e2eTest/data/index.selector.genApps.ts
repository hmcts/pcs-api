import * as englishDataGenApps from './page-data/page-data-genApps';
import * as welshDataGenApps from './page-data-cy/page-data-genApps-cy';

// Welsh: a page without a .cy file fails the test that uses it with 'Welsh page data file not found'.
const notFound = (page: string) => new Proxy({}, { get: (_t, key) => { if (typeof key === 'string' && key !== 'then') throw new Error(`Welsh page data file not found: ${page}.page.data.cy.ts`); } });
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? Object.fromEntries(Object.keys(englishDataGenApps).map(page => [page, page in welshDataGenApps ? welshDataGenApps[page as keyof typeof welshDataGenApps] : notFound(page)]))
  : englishDataGenApps;

const data = selectedData as typeof welshDataGenApps;

export const {
  chooseAnApplication
} = data;
