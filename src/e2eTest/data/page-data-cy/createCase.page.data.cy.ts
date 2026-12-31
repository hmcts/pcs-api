import { getCaseTypeName } from '@utils/common/caseType.utils';

export const createCase =
  {
    title: 'Create a case - HM Courts & Tribunals Service - GOV.UK', // Displayed in English in AAT
    mainHeader: 'Creu achos',
    jurisdictionLabel: 'Awdurdodaeth',
    caseTypeLabel: 'Math o achos',
    eventLabel: 'Digwyddiad',
    possessionsJurisdiction: 'Meddiannur Sifil',
    caseType:
      {
        civilPossessions: getCaseTypeName()
      },
    makeAPossessionClaimEvent: 'Gwneud hawliad',
    start: 'Dechrau'
  };
