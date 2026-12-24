import { getCaseTypeName } from '@utils/common/caseType.utils';

export const caseList = {
  title: '',
  mainHeader: 'Rhestr achosion',
  jurisdictionLabel: '',
  caseTypeLabel: '',
  eventLabel: '',
  caseNumberLabel: '',
  possessionsJurisdiction: '',
  caseType:
    {
      civilPossessions: getCaseTypeName()
    },
  stateLabel: '',
  stateAwaitingSubmission: '',
  stateAny: '',
  apply: '',
  noResultsFoundHeader: 'No results found',
}
