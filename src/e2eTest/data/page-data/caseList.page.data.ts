import { getCaseTypeName } from '@utils/common/caseType.utils';

export const caseList = {
  title: 'Create a case - HM Courts & Tribunals Service - GOV.UK',
  mainHeader: 'Case list',
  jurisdictionLabel: 'Jurisdiction',
  caseTypeLabel: 'Case type',
  eventLabel: 'Event',
  caseNumberLabel: 'Case Number',
  possessionsJurisdiction: 'Civil Possession',
  caseType:
    {
      civilPossessions: getCaseTypeName()
    },
  stateLabel: 'State',
  stateAwaitingSubmission: 'Awaiting Submission to HMCTS',
  stateAny: 'Any',
  lastModifiedDateFromLabel: 'Date From',
  apply: 'Apply',
  noResultsFoundHeader: 'No results found',
}
