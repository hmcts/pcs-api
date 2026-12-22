import { createCaseApiData, enforceWarrantApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor } from '@utils/controller';
import test, { expect } from '@playwright/test';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, user } from '@data/page-data-figma';
import { dismissCookieBanner } from '@config/cookie-banner';
import { initializeCMExecutor, performAction, performValidation } from '@utils/controller-caseManagement';
import {
  recordWarrantReturn,
  checkYourAnswersRecordWarrantOutcome as cya,
} from '@data/page-data-figma/page-data-caseManagement-figma';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
test.use({ storageState: undefined })

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.RECORD_WARRANT_RETURN)
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadCaseFileView() });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
  await performAction('updatePaymentAPI');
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
  test('Bailiff management - Bailiff records Final - successful eviction warrant outcome',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8423` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9766` },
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
          option: recordWarrantReturn.returnFinalHiddenOption,
          outcome: recordWarrantReturn.outcomeEvictionSuccessfulHiddenOption,
          returnName: recordWarrantReturn.returnNameEvictionSuccessfulHiddenOption,
          dateAndTimeQuestion: recordWarrantReturn.evictionDateTimeHiddenQuestion,
          evictionDateTime: evictionDateTime,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader,
        });
      });
      await test.step('Then the warrant return is submitted successfully from the Check your answers screen', async () => {
        await performAction('clickButton', cya.submitButton);
        await performAction('confirmRecordWarrantOutcome', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          returnName: recordWarrantReturn.returnNameEvictionSuccessfulHiddenOption,
        });
      });
    });

  test('Bailiff management - Bailiff records Final - unsuccessful eviction warrant outcome',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8423` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9766` },
      ],
    },
    async () => {
      const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
      const evictionDateTime = `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}/10/30`;
      const additionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText)
      await test.step(`Given the user selects the "${caseSummary.recordWarrant}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
      });
      await test.step('And the user validates the eviction details on the Record warrant return screen', async () => {
        await performAction('validateEvictionDetails', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
        });
      });
      await test.step(`When the user records a final return with outcome "${recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption}", return name "${recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption}" and additional details`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalHiddenOption,
          outcome: recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption,
          returnName: recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption,
          dateAndTimeQuestion: recordWarrantReturn.returnDateTimeHiddenQuestion,
          evictionDateTime: evictionDateTime,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader
        });
      });
      await test.step('Then the warrant return is submitted successfully from the Check your answers screen', async () => {
        await performAction('clickButton', cya.submitButton);
        await performAction('confirmRecordWarrantOutcome', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          returnName: recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption,
        });
      });
    });

  test('Bailiff management - Bailiff records Final - cancelled eviction warrant outcome',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8423` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9766` },
      ],
    },
    async () => {
      const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
      const evictionDateTime = `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}/10/30`;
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
      await test.step(`When the user records a final return with outcome "${recordWarrantReturn.outcomeEvictionCancelHiddenOption}", return name "${recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption}" and additional details`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalHiddenOption,
          outcome: recordWarrantReturn.outcomeEvictionCancelHiddenOption,
          returnName: recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption,
          dateAndTimeQuestion: recordWarrantReturn.returnDateTimeHiddenQuestion,
          evictionDateTime: evictionDateTime,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader
        });
      });
      await test.step('Then the warrant return is submitted successfully from the Check your answers screen', async () => {
        await performAction('clickButton', cya.submitButton);
        await performAction('confirmRecordWarrantOutcome', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          returnName: recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption,
        });
      });
    });

  test('Bailiff management - Bailiff records interim warrant return',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7347` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8423` },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9766` },
      ],
    },
    async () => {
      const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
      const evictionDateTime = `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}/10/30`;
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
      await test.step(`When the user records an "${recordWarrantReturn.returnInterimHiddenOption}" return with return name "${recordWarrantReturn.returnNameInterimHiddenOption}" and additional details`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnInterimHiddenOption,
          returnName: recordWarrantReturn.returnNameInterimHiddenOption,
          dateAndTimeQuestion: recordWarrantReturn.returnDateTimeHiddenQuestion,
          evictionDateTime: evictionDateTime,
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader
        });
      });
      await test.step('Then the warrant return is submitted successfully from the Check your answers screen', async () => {
        await performAction('clickButton', cya.submitButton);
        await performAction('confirmRecordWarrantOutcome', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          returnName: recordWarrantReturn.returnNameInterimHiddenOption,
        });
      });
    });

  test('Bailiff management - Bailiff uses Cancel, Change and Previous on the Check your answers screen',
    {
      tag: ['@BM'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8423` },
        { type: 'ac', description: 'Bailiff selects cancel, Bailiff selects change, Bailiff selects previous' },
      ],
    },
    async () => {
      const cancelledAdditionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);
      const additionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);
      const amendedAdditionalDetailsText = CaseManagementCommonUtils.generateRandomString(recordWarrantReturn.additionalDetailsInputText);
      const returnName = recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOption;
      const changedReturnName = CaseManagementCommonUtils.getRandomElementForAnArray(
        recordWarrantReturn.returnNameEvictionUnsuccessfulHiddenOptions.filter(name => name !== returnName))!;
      await test.step(`Given the user selects the "${caseSummary.recordWarrant}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
      });
      await test.step(`And the user records a final return with outcome "${recordWarrantReturn.outcomeEvictionSuccessfulHiddenOption}"`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalHiddenOption,
          outcome: recordWarrantReturn.outcomeEvictionSuccessfulHiddenOption,
          returnName: recordWarrantReturn.returnNameEvictionSuccessfulHiddenOption,
          evictionDateTime: CaseManagementCommonUtils.getPastOutcomeDateTime(),
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: cancelledAdditionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader,
        });
      });
      await test.step(`When the user selects "${cya.cancelLink}" on the Check your answers screen`, async () => {
        await performAction('cancelRecordWarrantOutcome');
      });
      await test.step(`Then the entered answers are not saved when the user reopens the "${caseSummary.recordWarrant}" event`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.recordWarrant });
        await performValidation('mainHeader', recordWarrantReturn.mainHeader);
        await performValidation('validateLabelledFieldValue',
          { label: recordWarrantReturn.returnSelectLabel },
          { expected: recordWarrantReturn.selectAValueSelectOptionDynamic });
        await performValidation('validateLabelledFieldValue',
          { label: recordWarrantReturn.additionalDetailsTextLabel },
          { expected: '' });
      });
      await test.step(`When the user records a final return with outcome "${recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption}" and return name "${returnName}"`, async () => {
        await performAction('recordWarrantReturn', {
          question: recordWarrantReturn.returnSelectLabel,
          option: recordWarrantReturn.returnFinalHiddenOption,
          outcome: recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption,
          returnName: returnName,
          returnDateTime: CaseManagementCommonUtils.getPastOutcomeDateTime(),
          label: recordWarrantReturn.additionalDetailsTextLabel,
          additionalDetails: additionalDetailsText,
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          nextPage: cya.mainHeader,
        });
      });
      await test.step(`And the user selects "${recordWarrantReturn.changeLinkDynamic}" for the return name and changes it to "${changedReturnName}"`, async () => {
        await performAction('changeRecordWarrantOutcome', {
          cyaLabel: recordWarrantReturn.returnNameSelectHiddenLabel,
          retainedAnswers: {
            [recordWarrantReturn.returnSelectLabel]: recordWarrantReturn.returnFinalHiddenOption,
            [recordWarrantReturn.outcomeSelectHiddenLabel]: recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption,
            [recordWarrantReturn.returnNameSelectHiddenLabel]: returnName,
            [recordWarrantReturn.additionalDetailsTextLabel]: additionalDetailsText,
          },
          question: recordWarrantReturn.returnNameSelectHiddenLabel,
          option: changedReturnName,
        });
      });
      await test.step(`And the user selects "${cya.previousButton}" and amends the additional details`, async () => {
        await performAction('previousRecordWarrantOutcome', {
          retainedAnswers: {
            [recordWarrantReturn.returnSelectLabel]: recordWarrantReturn.returnFinalHiddenOption,
            [recordWarrantReturn.outcomeSelectHiddenLabel]: recordWarrantReturn.outcomeEvictionUnsuccessfulHiddenOption,
            [recordWarrantReturn.returnNameSelectHiddenLabel]: changedReturnName,
            [recordWarrantReturn.additionalDetailsTextLabel]: additionalDetailsText,
          },
          additionalDetails: amendedAdditionalDetailsText,
        });
      });
      await test.step('Then the warrant return is submitted successfully with the changed answers', async () => {
        await performAction('clickButton', cya.submitButton);
        await performAction('confirmRecordWarrantOutcome', {
          submitPayload: submitCaseApiData.submitCasePayloadCaseFileView(),
          returnName: changedReturnName,
        });
      });
    });
});
