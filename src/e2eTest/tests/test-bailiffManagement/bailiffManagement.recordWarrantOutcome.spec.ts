import { createCaseApiData, enforceWarrantApiData, makeAnApplicationApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performValidation } from '@utils/controller';
import test, { expect } from '@playwright/test';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, user } from '@data/page-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { initializeCMExecutor, performAction } from '@utils/controller-caseManagement';
import { recordWarrantReturn } from '@data/page-data-figma/page-data-caseManagement-figma';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';
import { RECORD_WARRANT_RETURN_ENABLED } from '@utils/actions/custom-actions/launchDarkly.action';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { VERY_LONG_TIMEOUT } from 'playwright.config';

test.use({ storageState: undefined })

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfFlagOff', RECORD_WARRANT_RETURN_ENABLED)
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadCaseFileView() });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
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
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.bailiffAdmin);
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
      await expect(async () => {
        await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`, { waitUntil: 'domcontentloaded' });
      }).toPass({
        timeout: VERY_LONG_TIMEOUT,
      });
      await page.waitForLoadState();
      await page.locator('.spinner-container').waitFor({ state: 'detached' });
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();

});

test.describe('Bailiff management - Bailiff records warrant outcome @nightly', async () => {
  test('Bailiff management - Bailiff records successful eviction warrant outcome',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
      ],
    },
    async () => {
      const additionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);
      // Yesterday at 10:30, so the eviction is in the past but after the warrant was issued.
      const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
      const evictionDateTime = `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}/10/30`;

      await test.step(`Given the user selects the "${caseSummary.recordWarrant}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
      });

      await test.step('And the user validates the eviction details on the Record warrant return screen', async () => {
        await performAction('validateEvictionDetails', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });

      await test.step('And the user validates the error messages on the Record warrant return screen', async () => {
        await performAction('errorValidationRecordWarrantReturn', recordWarrantReturn.errorValidation);
      });

      await test.step('When the user records a final return with outcome, return name, eviction date and time and additional details', async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalOption,
          outcome: recordWarrantReturn.outcomeEvictionSuccessfulOption,
          returnName: recordWarrantReturn.returnNameEvictionSuccessfulOption,
          evictionDateTime: evictionDateTime,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
    });

  test('Bailiff management - Bailiff records unsuccessful eviction warrant outcome',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
      ],
    },
    async () => {
      const additionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);

      await test.step(`Given the user selects the "${caseSummary.recordWarrant}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
      });

      await test.step('And the user validates the eviction details on the Record warrant return screen', async () => {
        await performAction('validateEvictionDetails', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });

      await test.step(`When the user records a final return with outcome "${recordWarrantReturn.outcomeEvictionUnsuccessfulOption}", return name "${recordWarrantReturn.returnNameEvictionUnsuccessfulOption}" and additional details`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalOption,
          outcome: recordWarrantReturn.outcomeEvictionUnsuccessfulOption,
          returnName: recordWarrantReturn.returnNameEvictionUnsuccessfulOption,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
    });

  test('Bailiff management - Bailiff records interim warrant return',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
      ],
    },
    async () => {
      const additionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);

      await test.step(`Given the user selects the "${caseSummary.recordWarrant}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
      });

      await test.step('And the user validates the eviction details on the Record warrant return screen', async () => {
        await performAction('validateEvictionDetails', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });

      await test.step(`When the user records an "${recordWarrantReturn.returnInterimOption}" return with return name "${recordWarrantReturn.returnNameInterimOption}" and additional details`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnInterimOption,
          returnName: recordWarrantReturn.returnNameInterimOption,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
    });
});
