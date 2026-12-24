import { getCaseTypeName } from '@utils/common/caseType.utils';

export const createCase =
  {
    title: 'Create a case - HM Courts & Tribunals Service - GOV.UK',
    mainHeader: '',
    jurisdictionLabel: 'Awdurdodaeth',
    caseTypeLabel: 'Math o achos',
    eventLabel: 'Digwyddiad',
    possessionsJurisdiction: 'Meddiannur Sifil',
    caseType:
      {
        civilPossessions: process.env.CASE_TYPE_SUFFIX ? getCaseTypeName() : 'Meddiannu'
      },
    makeAPossessionClaimEvent: 'Gwneud hawliad',
    start: 'Dechrau'
  };
