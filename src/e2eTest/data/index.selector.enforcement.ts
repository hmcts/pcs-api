import * as englishIndex from './page-data/page-data-enforcement';
import { confirm as englishConfirm } from './page-data/page-data-enforcement/confirm.page.data';
import { deleteThisDraftApplication as englishDeleteThisDraftApplication } from './page-data/page-data-enforcement/deleteThisDraftApplication.page.data';
import { draftApplicationDeleted as englishDraftApplicationDeleted } from './page-data/page-data-enforcement/draftApplicationDeleted.page.data';
import { enterBreathingSpaceCaseworker as englishEnterBreathingSpaceCaseworker } from './page-data/page-data-enforcement/enterBreathingSpaceCaseworker.page.data';
import * as welshDataEnforcement from './page-data-cy/page-data-enforcement-cy';

// English pages and text the tests need that the English index and page files do not hold.
const englishDataEnforcement = {
  ...englishIndex,
  confirm: englishConfirm,
  deleteThisDraftApplication: englishDeleteThisDraftApplication,
  draftApplicationDeleted: englishDraftApplicationDeleted,
  enterBreathingSpaceCaseworker: englishEnterBreathingSpaceCaseworker,
  nameAndAddressForEviction: { ...englishIndex.nameAndAddressForEviction, personsUnknownDynamic: `Person(s) unknown` },
};

// Welsh: a page without a .cy file fails the test that uses it with 'Welsh page data file not found'.
const notFound = (page: string) => new Proxy({}, { get: (_t, key) => { if (typeof key === 'string' && key !== 'then') throw new Error(`Welsh page data file not found: ${page}.page.data.cy.ts`); } });
const selectedData = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true'
  ? Object.fromEntries(Object.keys(englishDataEnforcement).map(page => [page, page in welshDataEnforcement ? welshDataEnforcement[page as keyof typeof welshDataEnforcement] : notFound(page)]))
  : englishDataEnforcement;

const data = selectedData as typeof englishDataEnforcement;

export const {
  additionalInformation,
  aggressiveAnimalsRisk,
  amountDefendantOwes,
  cannotApplyForWarrantInfo,
  cannotApplyForWritInfo,
  caseSummary,
  changeNameAddress,
  confirm,
  confirmDefendantsDOB,
  confirmEvictionDetails,
  confirmHCEOfficer,
  criminalAntisocialRisk,
  defendantInBreathingSpace,
  deleteThisDraftApplication,
  draftApplicationDeleted,
  enforcementApplication,
  enterBreathingSpaceCaseworker,
  evictionDate,
  evictionDelayWarning,
  evictionRisksPosed,
  explainHowDefendantsReturned,
  firearmsPossessionRisk,
  hCEOfficerDetails,
  knownDefendantsDOBInformation,
  languageUsed,
  landRegistryFees,
  legalCosts,
  livingInTheProperty,
  missedPayments,
  moneyOwed,
  nameAndAddressForEviction,
  peopleWhoWillBeEvicted,
  peopleYouWantToEvict,
  policeOrSocialServicesRisk,
  propertyAccessDetails,
  protestorGroupRisk,
  repayments,
  repaymentsWrit,
  shareEvidenceWithJudge,
  statementOfTruthWrit,
  statementOfTruth,
  checkYourAnswersEnforcement,
  suspendedOrder,
  verbalOrWrittenThreatsRisk,
  violentAggressiveRisk,
  vulnerableAdultsChildren,
  claimSentToHighCourt,
  evidenceUpload,
  payTheClaimFeeConfirm,
  theNICEWillChoose,
  warrantOfRestitutionAnyoneAtPropertyRiskIntro
} = data;
