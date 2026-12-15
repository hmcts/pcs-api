import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { caseSummary } from '@data/page-data';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { confirmEvictionDetails, evictionDate } from '@data/page-data-figma/page-data-enforcement-figma';
import {home} from "@data/page-data-cy";

test.beforeEach(async ({ page } ) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.ENFORCEMENT);
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();

  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
  await performAction('getDefendantDetails', {
    defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
    additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
    payLoad: submitCaseApiData.submitCasePayload()
  });
  await performAction('updatePaymentAPI');
  // Login and cookie consent are handled globally via storageState in global-setup.config.ts
  await performAction(
    'navigateToUrl',
    `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
  );

  await expect(async () => {
    await page.waitForURL(
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`,
      { waitUntil: 'domcontentloaded' }
    );
  }).toPass({
    timeout: VERY_LONG_TIMEOUT,
  });

  await page.waitForLoadState();

  await performValidation('mainHeader', caseSummary.mainHeader);
  await expect(page.getByRole('combobox', { name: caseSummary.nextStepEventList })).toBeVisible({
    timeout: VERY_LONG_TIMEOUT,
  });
  const goButton = page.getByRole('button', { name: caseSummary.go, exact: true });
  await expect(goButton).toBeVisible({ timeout: VERY_LONG_TIMEOUT });
  await page.locator('.spinner-container').waitFor({ state: 'detached' });
  if (process.env.RUN_E2E_IN_WELSH === 'true') {
    await performAction('clickButton', home.cymraegLink);
  }
});

test.afterEach(async () => {
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Enforcement - Confirm Eviction] @nightly', async () => {
  test('Confirm Eviction - Eviction data provide by Bailiff @enforcement',
    async () => {
      await performAction('selectEventAndGo', {
        eventType: caseSummary.confirmEvictionEvent,
        nextPage: confirmEvictionDetails.mainHeader
      });
      await performValidation('mainHeader', confirmEvictionDetails.mainHeader);
      await performAction('reTryOnCallBackError', confirmEvictionDetails.continueButton, evictionDate.mainHeader);
    });
});
