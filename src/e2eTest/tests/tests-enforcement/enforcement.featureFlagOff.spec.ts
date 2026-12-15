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
import { confirmEvictionDetails, enforcementApplication } from '@data/page-data-figma/page-data-enforcement-figma';
import { deleteThisDraftApplication } from '@data/page-data-figma/page-data-enforcement-figma/deleteThisDraftApplication.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { enterBreathingSpace, enterBreathingSpacecheckYourAnswers } from '@data/page-data-figma/page-data-caseManagement-figma';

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
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
  await performAction('getDefendantDetails', {
    defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
    additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
    payLoad: submitCaseApiData.submitCasePayload(),
  });
  await performAction('updatePaymentAPI');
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

test.describe('[Enforcement - Feature flag OFF - Claimant] HDPI-10187 @nightly', async () => {
  test.beforeEach(async () => {
    await performAction('navigateToUrl', caseSummaryUrl());
    await performValidation('mainHeader', caseSummary.mainHeader);
  });

  test(
    'Claimant: enforcement events are hidden from Next step when enforcement is off @enforcement @regression',
    {
      annotation: [
        { type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-10187' },
        { type: 'ac', description: 'Existing show conditions still hide the events in the UI.' },
      ],
    },
    async () => {
      await performValidation('dropdownOption', caseSummary.nextStepEventList, {
        text: caseSummary.uploadAdditionalDocuments,
        shouldBeAvailable: true,
      });
      for (const event of [
        caseSummary.enforceTheOrderEvent,
        caseSummary.confirmEvictionEvent,
      ]) {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: event,
          shouldBeAvailable: false,
        });
      }
    }
  );

  test(
    'Claimant: enforcement events cannot be started from the XUI trigger URL when enforcement is off @enforcement @regression',
    {
      annotation: [
        { type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-10187' },
        { type: 'ac', description: 'Starting resumeEnforcementOrder is refused. enforceTheOrder and confirmEviction are refused the same way.' },
      ],
    },
    async () => {
      for (const { eventId, firstPageHeader } of [
        { eventId: caseSummary.enforcementEventIds.resumeEnforcementOrder, firstPageHeader: enforcementApplication.mainHeader },
        { eventId: caseSummary.enforcementEventIds.enforceTheOrder, firstPageHeader: enforcementApplication.mainHeader },
        { eventId: caseSummary.enforcementEventIds.confirmEviction, firstPageHeader: confirmEvictionDetails.mainHeader },
      ]) {
        await test.step(`Start of ${eventId} is refused`, async () => {
          await performAction('verifyEventStartIsRefused', { eventId, url: eventTriggerUrl(eventId), firstPageHeader });
        });
      }
    }
  );

  test(
    'Claimant: submitting Delete draft application from the XUI trigger URL returns an error when enforcement is off @enforcement @regression',
    {
      annotation: [
        { type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-10187' },
        { type: 'ac', description: 'Submitting deleteDraftApplication returns an error. Draft data in the database is out of scope.' },
      ],
    },
    async () => {
      await performAction('navigateToUrl', eventTriggerUrl(caseSummary.enforcementEventIds.deleteDraftApplication));
      await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
      await performAction('clickRadioButton', {
        question: deleteThisDraftApplication.deleteDraftApplicationQuestion,
        option: deleteThisDraftApplication.yesRadioOption,
      });
      await performAction('clickButton', deleteThisDraftApplication.continueButton);
      await performValidation('errorMessage', {
        header: caseSummary.callbackErrorsHeader,
        message: caseSummary.enforcementNotAvailableError,
      });
      await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
    }
  );
});

test.describe('[Enforcement - Feature flag OFF - Caseworker] HDPI-10187 @nightly', async () => {
  test.use({ storageState: undefined });

  test.beforeEach(async ({ page, context }) => {
    await context.clearCookies();
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');
  });

  test(
    'Caseworker: submitting Enter breathing space from the XUI trigger URL returns an error when enforcement is off @enforcement @regression',
    {
      annotation: [
        { type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-10187' },
        { type: 'ac', description: 'Submitting enterBreathingSpace returns an error. breathing_space table check is out of scope.' },
      ],
    },
    async () => {
      await test.step('Enter breathing space is hidden from Next step', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.createFlagsEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enterBreathingSpaceEvent,
          shouldBeAvailable: false,
        });
      });

      await test.step('Submitting Enter breathing space returns an error', async () => {
        await performAction('navigateToUrl', eventTriggerUrl(caseSummary.enforcementEventIds.enterBreathingSpace));
        await performCaseManagementAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
        await performAction('clickButton', enterBreathingSpacecheckYourAnswers.submitButton);
        await performValidation('errorMessage', {
          header: caseSummary.callbackErrorsHeader,
          message: caseSummary.enforcementNotAvailableError,
        });
      });

      await test.step('No breathing space details are shown on the case', async () => {
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('elementNotToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
      });
    }
  );
});
