import { createCaseApiData, enforceWarrantApiData, makeAnApplicationApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performAction, performValidation } from '@utils/controller';
import test, { expect } from '@playwright/test';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { home } from '@data/page-data';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';

let enforceDocs : string[] = [];
test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadCaseFileView() });
  await performAction('updatePaymentAPI');
  await performAction('getCaseAPI', 'Link Solicitor');
  
  for (const defendant of defendantUserDetails) {
    await performAction('makeAnApplicationAPI', {
      data: makeAnApplicationApiData.makeAnApplicationAdjournPayload(
        defendant.id,
        defendant.name
      ),
    });
  };

  await performAction('enforceCaseAPI', { data: enforceWarrantApiData.enforceCasePayloadYesJourney });
  await performAction('updatePaymentAPI');

  enforceDocs = enforceWarrantApiData.enforceCasePayloadYesJourney.chooseEnforcementType.valueCode === 'WARRANT' ? [`Warrant of possession - application 1.pdf`,`Risk assessment 1.pdf`] :[`Writ of possession - application 1.pdf`,`Risk assessment 1.pdf`];
  
  await performAction('navigateToSummaryPage');
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();

});

test.describe('Case management - e2e Journey @nightly', async () => {

  test('Case management - CaseFile View test @CM @regression', async () => {
    await performValidation('mainHeader', home.caseSummary)
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Applications',
      gaPayload: makeAnApplicationApiData.makeAnApplicationAdjournPayload(defendantUserDetails[0].id,defendantUserDetails[0].name),
      genApp: [...CaseManagementCommonUtils.getAllGenApplicationFiles(defendantUserDetails.length, `General Application`,`Defendant`)]
    });
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Enforcement',
      enforce: enforceDocs
    });
  });
});
