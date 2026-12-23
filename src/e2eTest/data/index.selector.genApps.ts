import * as englishDataGenApps from './page-data/page-data-genApps';
import * as welshDataGenApps from './page-data-cy/page-data-genApps-cy';

const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? welshDataGenApps
  : englishDataGenApps;

const data = selectedData as typeof welshDataGenApps;

export const {
  chooseAnApplication
} = data;
