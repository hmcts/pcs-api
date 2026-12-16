import { test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { initializeCMExecutor, performAction as performCaseManagementAction } from '@utils/controller-caseManagement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { getLdFlag, LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { dismissCookieBanner } from '@config/cookie-banner';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { caseSummary, user } from '@data/page-data';
import {
  confirmEvictionDetails,
  enforcementApplication,
  enforcementFeatureFlagOff,
} from '@data/page-data-figma/page-data-enforcement-figma';
import { deleteThisDraftApplication } from '@data/page-data-figma/page-data-enforcement-figma/deleteThisDraftApplication.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { enterBreathingSpace, enterBreathingSpacecheckYourAnswers } from '@data/page-data-figma/page-data-caseManagement-figma';

/*
 * HDPI-10187: with the enforcement-enabled flag OFF, the enforcement events are refused by pcs-api,
 * not only hidden in XUI. The tests skip when the flag is ON, where the existing enforcement specs run instead.
 */

const caseSummaryUrl = () =>
  `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;

const eventTriggerUrl = (eventId: string) =>
  `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}/trigger/${eventId}`;

test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  initializeCMExecutor(page);
  test.skip(await getLdFlag(LD_FLAGS.ENFORCEMENT));
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  await test.step('Given a case is created, submitted and paid', async () => {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
    await performAction('getDefendantDetails', {
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
      payLoad: submitCaseApiData.submitCasePayload(),
    });
    await performAction('updatePaymentAPI');
  });
});

test.afterEach(async () => {
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  if (caseInfo.id && test.info().status !== 'skipped') {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Enforcement: claimant actions when the enforcement flag is off @nightly', () => {
  test.beforeEach(async () => {
    await performAction('navigateToUrl', caseSummaryUrl());
    await performValidation('mainHeader', caseSummary.mainHeader);
  });

  test('Claimant does not see enforcement events in Next step', {
    tag: ['@enforcement', '@regression'],
    annotation: [
      { type: 'issue', description: 'HDPI-10187' },
      { type: 'ac', description: 'HDPI-10187 Keep the existing show conditions: they still hide the events in the UI' },
    ],
  }, async () => {
    await test.step('When the claimant opens the Next step list', async () => {
      await performValidation('dropdownOption', caseSummary.nextStepEventList, {
        text: caseSummary.uploadAdditionalDocuments,
        shouldBeAvailable: true,
      });
    });
    await test.step('Then Enforce the order and Confirm the eviction details are not listed', async () => {
      for (const event of [caseSummary.enforceTheOrderEvent, caseSummary.confirmEvictionEvent]) {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: event,
          shouldBeAvailable: false,
        });
      }
    });
  });

  test('Claimant cannot start enforcement events from their XUI trigger URL', {
    tag: ['@enforcement', '@regression'],
    annotation: [
      { type: 'issue', description: 'HDPI-10187' },
      { type: 'ac', description: 'HDPI-10187 Starting resumeEnforcementOrder is refused, so no draft data is saved through mid-events' },
    ],
  }, async () => {
    for (const { eventId, firstPageHeader } of [
      { eventId: enforcementFeatureFlagOff.enforcementEventIds.resumeEnforcementOrder, firstPageHeader: enforcementApplication.mainHeader },
      { eventId: enforcementFeatureFlagOff.enforcementEventIds.enforceTheOrder, firstPageHeader: enforcementApplication.mainHeader },
      { eventId: enforcementFeatureFlagOff.enforcementEventIds.confirmEviction, firstPageHeader: confirmEvictionDetails.mainHeader },
    ]) {
      await test.step(`When the claimant opens ${eventId} from its trigger URL, then the start is refused`, async () => {
        await performAction('verifyEventStartIsRefused', { eventId, url: eventTriggerUrl(eventId), firstPageHeader });
      });
    }
  });

  test('Claimant gets an error when submitting Delete draft application', {
    tag: ['@enforcement', '@regression'],
    annotation: [
      { type: 'issue', description: 'HDPI-10187' },
      { type: 'ac', description: 'HDPI-10187 Submitting deleteDraftApplication returns an error' },
    ],
  }, async () => {
    await test.step('When the claimant submits Delete draft application from its trigger URL', async () => {
      await performAction('navigateToUrl', eventTriggerUrl(enforcementFeatureFlagOff.enforcementEventIds.deleteDraftApplication));
      await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
      await performAction('clickRadioButton', {
        question: deleteThisDraftApplication.deleteDraftApplicationQuestion,
        option: deleteThisDraftApplication.yesRadioOption,
      });
      await performAction('clickButton', deleteThisDraftApplication.continueButton);
    });
    await test.step('Then an error is shown and the claimant stays on the page', async () => {
      await performValidation('errorMessage', {
        header: enforcementFeatureFlagOff.callbackErrorsHeader,
        message: enforcementFeatureFlagOff.notAvailableErrorMessage,
      });
      await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
    });
  });
});

test.describe('Enforcement: caseworker actions when the enforcement flag is off @nightly', () => {
  test.use({ storageState: undefined });

  test.beforeEach(async ({ page, context }) => {
    await context.clearCookies();
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');
  });

  test('Caseworker gets an error when submitting Enter breathing space and no breathing space is added', {
    tag: ['@enforcement', '@regression'],
    annotation: [
      { type: 'issue', description: 'HDPI-10187' },
      { type: 'ac', description: 'HDPI-10187 Submitting enterBreathingSpace returns an error, and no breathing_space row is created' },
    ],
  }, async () => {
    await test.step('Given Enter breathing space is not in the Next step list', async () => {
      await performValidation('dropdownOption', caseSummary.nextStepEventList, {
        text: caseSummary.createFlagsEvent,
        shouldBeAvailable: true,
      });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, {
        text: caseSummary.enterBreathingSpaceEvent,
        shouldBeAvailable: false,
      });
    });
    await test.step('When the caseworker submits Enter breathing space from its trigger URL', async () => {
      await performAction('navigateToUrl', eventTriggerUrl(enforcementFeatureFlagOff.enforcementEventIds.enterBreathingSpace));
      await performCaseManagementAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
      await performAction('clickButton', enterBreathingSpacecheckYourAnswers.submitButton);
    });
    await test.step('Then an error is shown', async () => {
      await performValidation('errorMessage', {
        header: enforcementFeatureFlagOff.callbackErrorsHeader,
        message: enforcementFeatureFlagOff.notAvailableErrorMessage,
      });
    });
    await test.step('And no breathing space details are shown on the case', async () => {
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl());
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('elementNotToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
    });
  });
});
