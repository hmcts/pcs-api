import * as englishDataEnforcement from './page-data/page-data-enforcement';
import * as welshDataEnforcement from './page-data-cy/page-data-enforcement-cy';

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
