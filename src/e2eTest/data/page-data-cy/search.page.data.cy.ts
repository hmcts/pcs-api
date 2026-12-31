import { getCaseTypeName } from '@utils/common/caseType.utils';

export const search =
  {
    title: '',
    mainHeader: 'Chwilio',
    jurisdictionLabel: 'Awdurdodaeth',
    caseTypeLabel: 'Math o achos',
    eventLabel: '',
    caseNumberLabel: '',
    possessionsJurisdiction: 'Meddiannur Sifil',
    caseType:
      {
        civilPossessions: getCaseTypeName()
      },
    apply: 'Gwneud cais'
  }
