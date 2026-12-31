import * as englishIndex from './page-data/page-data-caseManagement';
import { confirmRemoveParties as englishConfirmRemoveParties } from './page-data/page-data-caseManagement/confirmremoveParties.page.data';
import { manageParties as englishManageParties } from './page-data/page-data-caseManagement/manageParties.page.data';
import * as welshDataCaseManagement from './page-data-cy/page-data-caseManagement-cy';

// These two pages are not exported from the English index.
const englishDataCaseManagement = {
  ...englishIndex,
  confirmRemoveParties: englishConfirmRemoveParties,
  manageParties: englishManageParties,
};

// Pages without a Welsh file fall back to English.
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? { ...englishDataCaseManagement, ...welshDataCaseManagement }
  : englishDataCaseManagement;

const data = selectedData as typeof englishDataCaseManagement;

export const {
  addHearing,
  addJudicialNotes,
  addParty,
  addReviewDates,
  amendDocumentDetails,
  cancelHearing,
  changeCaseState,
  checkFullPartyDetails,
  checkYourAnswersAddReviewDates,
  checkYourAnswersAmendDocument,
  checkYourAnswersCancelHearing,
  checkYourAnswersChangeState,
  checkYourAnswersDecideEnforcement,
  checkYourAnswersEditHearing,
  checkYourAnswersJudicialNotes,
  checkYourAnswersManageHearing,
  checkYourAnswersManageParties,
  checkYourAnswersRecordWarrantOutcome,
  checkYourAnswersSendNewMessage,
  checkYourAnswersUploadADocument,
  confirmAmend,
  confirmCancelHearing,
  confirmCaseStateChange,
  confirmEditHearing,
  confirmEnforcementDecision,
  confirmHearing,
  confirmJudicialNotes,
  confirmManageParties,
  confirmRecordWarrantOutcome,
  confirmRemoveParties,
  confirmReplyMessage,
  confirmReviewDatesAdded,
  confirmSentMessage,
  confirmUpload,
  decideEnforcement,
  editHearing,
  enterBreathingSpace,
  enterBreathingSpacecheckYourAnswers,
  enterGenappApplication,
  enterGenAppapplicationFee,
  enterGenAppConfirmation,
  enterGenAppConsentAndNotice,
  enterGenAppHearingDate,
  enterGenAppPreferApplicationToJudge,
  enterGenAppUploadGeneralApplication,
  enterGenAppUploadRelatedEvidence,
  genAppsCheckYourAnswers,
  manageHearing,
  manageParties,
  manageParty,
  partyDetails,
  recordWarrantReturn,
  replyToMessage,
  replyToMessageDetails,
  selectDocument,
  sendAndReplyMessage,
  sendNewMessage,
  updatePartyDetails,
  uploadADocument
} = data;
