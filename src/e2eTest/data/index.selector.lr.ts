import { addressDetails as englishAddressDetails, caseSummary as englishCaseSummary, contactDetailsLR as englishContactDetailsLR, home as englishHome } from './page-data';
import { addressDetails as welshAddressDetails, caseSummary as welshCaseSummary, contactDetailsLR as welshContactDetailsLR, home as welshHome } from './page-data-cy';
import * as englishDataLR from './page-data/page-data-legalRepresentative';
import * as welshDataLR from './page-data-cy/page-data-legalRepresentative-cy';

export const isWelsh = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true';

const englishData = {
  ...englishDataLR,
  addressDetails: englishAddressDetails,
  caseSummary: englishCaseSummary,
  contactDetailsLR: englishContactDetailsLR,
  home: englishHome,
};

const welshData = {
  ...welshDataLR,
  addressDetails: welshAddressDetails,
  caseSummary: welshCaseSummary,
  contactDetailsLR: welshContactDetailsLR,
  home: welshHome,
};

// Pages without a Welsh file fall back to English.
const data = (isWelsh ? { ...englishData, ...welshData } : englishData) as typeof englishData;

export const {
  CYA,
  addressDetails,
  caseSummary,
  checkAndSubmit,
  checkYourAnswersUploadAdditionalDocs,
  clientDetails,
  confirmDeleteDraftResponse,
  confirmIfTheseDocumentsRelateToAnApplication,
  confirmIfTheseDocumentsRelateToCounterClaim,
  contactDetailsLR,
  deleteDraftResponse,
  documentsUploadConfirm,
  home,
  noc,
  noticeOfChangeSuccessful,
  somethingWentWrong,
  startNow,
  uploadAdditionalDocumentsInformation,
  uploadYourDocuments,
} = data;
