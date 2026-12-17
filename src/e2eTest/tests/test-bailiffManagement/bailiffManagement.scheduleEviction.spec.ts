import { createCaseApiData, enforceWarrantApiData, submitCaseApiData } from '@data/api-data';
import { test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeCMExecutor, performAction, performValidation } from '@utils/controller-caseManagement';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, user } from '@data/page-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { checkYourAnswersScheduleEviction, scheduleEviction } from '@data/page-data-figma/page-data-caseManagement-figma';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import {getCaseTypeId} from "@utils/common/caseType.utils";
import {expect} from "@playwright/test";
import {VERY_LONG_TIMEOUT} from "../../playwright.config";

test.use({ storageState: undefined });

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.EVICTION_SCHEDULING);
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadCaseFileView() });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
  await performAction('updatePaymentAPI');
  await performAction('enforceCaseAPI', { data: enforceWarrantApiData.enforceCasePayloadYesJourney });
  await performAction('updatePaymentAPI');
  await performAction('moveWarrantToAwaitingSchedulingAPI');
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

test.describe('Bailiff management - Bailiff schedules eviction @nightly', async () => {
  test('Bailiff management - Bailiff schedules an eviction for today and returns to the case summary',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7344` },
        { type: 'ac', description: 'AC01-AC06, AC08, AC11-AC16, AC19' },
      ],
    },
    async () => {
      // Today, a few minutes ahead so the time is still in the future when the eviction is submitted.
      const eviction = {
        dispenseWithService: scheduleEviction.yesRadioOption,
        dateTime: CaseManagementCommonUtils.getScheduledEvictionDateTime(10),
      };
      await test.step(`Given the user selects the "${caseSummary.scheduleEviction}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.scheduleEviction });
      });
      await test.step('Then the Schedule eviction screen shows the case details, the eviction details and the default answers', async () => {
        await performAction('validateScheduleEvictionOnLoad', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
        await performAction('validateEvictionDetails', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
      });
      await test.step('And the user sees an error when the date and time is missing or in the past', async () => {
        await performAction('errorValidationScheduleEviction', scheduleEviction.errorValidation);
      });
      await test.step(`When the user answers "${eviction.dispenseWithService}" to dispense with service and schedules the eviction for today`, async () => {
        await performAction('scheduleEviction', eviction);
      });
      await test.step('Then Check your answers shows the case details and the answers', async () => {
        await performAction('validateScheduleEvictionCheckYourAnswers', {
          ...eviction,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step('When the user submits, the confirmation shows the scheduled date and time and returns to the case summary', async () => {
        await performAction('clickButton', checkYourAnswersScheduleEviction.submitButton);
        await performAction('confirmScheduleEviction', {
          dateTime: eviction.dateTime,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step(`And the "${caseSummary.scheduleEviction}" event is no longer available`, async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.scheduleEviction, shouldBeAvailable: false });
      });
    });

  test('Bailiff management - Bailiff uses Cancel, Change and Previous on the Schedule eviction Check your answers screen',
    {
      tag: ['@BM'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7344` },
        { type: 'ac', description: 'AC07, AC09, AC10' },
      ],
    },
    async () => {
      const original = {
        dispenseWithService: scheduleEviction.noRadioOption,
        dateTime: CaseManagementCommonUtils.getScheduledEvictionDateTime(10),
      };
      const changed = {
        dispenseWithService: scheduleEviction.yesRadioOption,
        dateTime: CaseManagementCommonUtils.getScheduledEvictionDateTime(2 * 24 * 60),
      };
      const amendedFromPrevious = {
        dispenseWithService: scheduleEviction.yesRadioOption,
        dateTime: CaseManagementCommonUtils.getScheduledEvictionDateTime(3 * 24 * 60),
      };
      await test.step(`Given the user selects the "${caseSummary.scheduleEviction}" event and reaches Check your answers`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.scheduleEviction });
        await performAction('scheduleEviction', original);
      });
      await test.step('When the user cancels, the case summary is shown and nothing is saved', async () => {
        await performAction('cancelScheduleEviction');
        await performAction('selectAnEvent', { eventType: caseSummary.scheduleEviction });
        await performAction('validateScheduleEvictionOnLoad', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
      });
      await test.step('And the user schedules the eviction again', async () => {
        await performAction('scheduleEviction', original);
        await performAction('validateScheduleEvictionCheckYourAnswers', {
          ...original,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step('When the user changes an answer, the previous answers are kept and Check your answers shows the new ones', async () => {
        await performAction('changeScheduleEviction', {
          changeLink: checkYourAnswersScheduleEviction.changeDispenseWithServiceLinkDynamic,
          retained: original,
          amended: changed,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step('When the user selects Previous, the answers are kept and Check your answers shows the amended ones', async () => {
        await performAction('previousScheduleEviction', {
          retained: changed,
          amended: amendedFromPrevious,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step('Then the user submits and the confirmation shows the amended date and time', async () => {
        await performAction('clickButton', checkYourAnswersScheduleEviction.submitButton);
        await performAction('confirmScheduleEviction', {
          dateTime: amendedFromPrevious.dateTime,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
    });
});
