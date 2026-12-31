import { getCaseTypeName } from '@utils/common/caseType.utils';

export const caseList = {
  title: '',
  mainHeader: 'Rhestr achosion',
  jurisdictionLabel: 'Awdurdodaeth',
  caseTypeLabel: 'Math o achos',
  eventLabel: '',
  caseNumberLabel: '',
  possessionsJurisdiction: 'Meddiannur Sifil',
  caseType:
    {
      // AAT translates only the main case type, not the suffixed ones such as "Possession staging".
      civilPossessions: process.env.CASE_TYPE_SUFFIX ? getCaseTypeName() : 'Meddiannu'
    },
  stateLabel: 'Cyflwr',
  stateAwaitingSubmission: 'Aros i gyflwyno i GLlTEF',
  stateAny: 'Unrhyw',
  lastModifiedDateFromLabel: 'Dyddiad o', // The aria-label; the visible label is English in AAT
  apply: 'Gwneud cais',
  noResultsFoundHeader: '',
}
