import { getCaseTypeName } from '@utils/common/caseType.utils';

export const createCase =
  {
    title: `Create a case - HM Courts & Tribunals Service - GOV.UK`,
    mainHeader: `Creu achos`,
    jurisdictionLabel: `Awdurdodaeth`,
    caseTypeLabel: `Math o achos`,
    eventLabel: `Digwyddiad`,
    possessionsJurisdiction: `Meddiannur Sifil`,
    caseType:
      {
        civilPossessions: getCaseTypeName()
      },
    makeAPossessionClaimEvent: ``,
    start: `Dechrau`
  };
