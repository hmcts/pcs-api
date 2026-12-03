import { createCaseApiData, enforceWarrantApiData, makeAnApplicationApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performAction, performValidation } from '@utils/controller';
import test from '@playwright/test';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { home } from '@data/page-data';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';
import { resolveLdFlagged, whenLdFlag, BAILIFF_MANAGEMENT_ENABLED } from '@utils/actions/custom-actions/launchDarkly.action';

let enforceDocs: string[] = [];
let featureFlag = false;
test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  featureFlag = await resolveLdFlagged(
    whenLdFlag(BAILIFF_MANAGEMENT_ENABLED, {
      on: true,
      off: false,
    })
  ) as unknown as boolean;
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

  if (featureFlag) {
    await performAction('enforceCaseAPI', { data: enforceWarrantApiData.enforceCasePayloadYesJourney });
    await performAction('updatePaymentAPI');
  }

  enforceDocs = enforceWarrantApiData.enforceCasePayloadYesJourney.chooseEnforcementType.valueCode === 'WARRANT' ? [`Warrant of possession - application 1.pdf`, `Risk assessment 1.pdf`] : [`Writ of possession - application 1.pdf`, `Risk assessment 1.pdf`];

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
      gaPayload: makeAnApplicationApiData.makeAnApplicationAdjournPayload(defendantUserDetails[0].id, defendantUserDetails[0].name),
      genApp: [...CaseManagementCommonUtils.getAllGenApplicationFiles(defendantUserDetails.length, `General Application`, `Defendant`)]
    });
    if (featureFlag) {
      await performAction('validateCaseFileViewIndividualFolder', {
        folder: 'Enforcement',
        enforce: enforceDocs
      });
    }
  });
});
