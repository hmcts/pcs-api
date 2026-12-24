import { getCaseTypeName } from '@utils/common/caseType.utils';

export const caseList = {
  title: ``,
  mainHeader: `Rhestr achosion`,
  jurisdictionLabel: `Awdurdodaeth`,
  caseTypeLabel: `Math o achos`,
  eventLabel: ``,
  caseNumberLabel: ``,
  possessionsJurisdiction: `Meddiannur Sifil`,
  caseType:
    {
      civilPossessions: getCaseTypeName()
    },
  stateLabel: `Cyflwr`,
  stateAwaitingSubmission: ``,
  stateAny: `Unrhyw`,
  apply: `Gwneud cais`,
  noResultsFoundHeader: ``,
}
