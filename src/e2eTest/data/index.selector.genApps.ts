import * as englishDataGenApps from './page-data-figma/page-data-genApps-figma';
import * as welshDataGenApps from './page-data-cy/page-data-genApps-figma';

const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? welshDataGenApps
  : englishDataGenApps;

const data = selectedData as typeof welshDataGenApps;

export const {
  chooseAnApplication
} = data;
