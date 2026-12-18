import { BrowserContext, Page } from '@playwright/test';
import { test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { initializeCMExecutor, performAction as performCMAction } from '@utils/controller-caseManagement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { dismissCookieBanner } from '@config/cookie-banner';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { createCaseApiData, enterBreathingSpaceApiData, submitCaseApiData } from '@data/api-data';
import { home, user } from '@data/page-data';
import { caseSummary, enforcementApplication, nameAndAddressForEviction } from '@data/index.selector.enforcement';
import {
  enterBreathingSpace,
  enterBreathingSpacecheckYourAnswers,
} from '@data/page-data-figma/page-data-caseManagement-figma';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { liftBreathingSpace } from '@data/page-data-figma/page-data-enforcement-figma/liftBreathingSpace.page.data';
import { liftBreathingSpaceConfirm } from '@data/page-data-figma/page-data-enforcement-figma/liftBreathingSpaceConfirm.page.data';

const caseSummaryUrl = () =>
  `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;

test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  initializeCMExecutor(page);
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
  // Login and cookie consent are handled globally via storageState in global-setup.config.ts
  await performAction('navigateToUrl', caseSummaryUrl());
  await performValidation('mainHeader', caseSummary.mainHeader);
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

test.describe('[Enforcement - Breathing Space Caseworker] HDPI-6354 / HDPI-6345 @nightly', async () => {
  test(
    'Caseworker enters breathing space, claimant cannot enforce, caseworker lifts it and claimant can enforce again',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6354` },
        { type: 'ac', description: 'HDPI-6354: AC01, AC04, AC05, AC06, AC07. AC03 in its own test. AC02 not automated: out of scope. State changes out of scope (DB check). AC08 out of scope (accessibility).' },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6345` },
        { type: 'ac', description: 'HDPI-6345: AC01, AC02, AC03, AC04 (Standard), AC05 (Previous disabled - agreed with BA), AC06. AC08 not automated: Chrome only locally. AC09 out of scope for automation (manual WAVE check done).' },
      ],
    },
    async ({ page, context }) => {
      await test.step('Given the claimant can Enforce the order before breathing space (AC04 baseline)', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: true,
        });
      });

      await test.step('And the caseworker logs in and opens the case', async () => {
        CYAStore.getInstance().clearAll();
        await clearBrowserSession(page, context);
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await dismissCookieBanner(page, 'additional');
        await performAction('login', user.hearingCenterAdmin);
        await dismissCookieBanner(page, 'analytics');
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performCMAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
      });

      await test.step('And Enter breathing space is offered and Lift breathing space is not', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enterBreathingSpaceEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: false,
        });
      });

      await test.step('When the caseworker selects the Enter breathing space event', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enterBreathingSpaceEvent,
          nextPage: enterBreathingSpace.mainHeader,
        });
        await performCMAction('validateEnterBreathingSpacePage');
      });

      await test.step('And the caseworker validates the reference number and start date error messages', async () => {
        await performCMAction('validateReferenceNumberLengthError');
        await performCMAction('validateFutureStartDateError');
      });

      await test.step('And the caseworker enters the breathing space details and checks their answers', async () => {
        await performCMAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
        await performCMAction('validateCheckYourAnswersPage', {
          ...enterBreathingSpacecheckYourAnswers.happyPathConfig,
          referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber,
        });
      });

      await test.step('And the caseworker goes back with Previous, amends the reference number and submits', async () => {
        await performCMAction('clickPreviousAndValidateAnswersRetained');
        await performCMAction('submitCheckYourAnswers');
      });

      await test.step('Then the confirmation shows the case number and property address (AC01)', async () => {
        await performAction('validateBreathingSpaceConfirmation');
      });

      await test.step('And Close and Return goes back to the previous case page with the update banner (AC05)', async () => {
        await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
        await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
      });

      await test.step('And the Summary tab shows the breathing space details (AC06)', async () => {
        await performAction('validateBreathingSpaceSummaryDetails', {
          referenceNumber: enterBreathingSpacecheckYourAnswers.changeConfig.updatedReferenceNumber,
        });
      });

      await test.step('And Lift breathing space is offered and Enter breathing space is not (AC07)', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enterBreathingSpaceEvent,
          shouldBeAvailable: false,
        });
      });

      await test.step('When the claimant logs back in and opens the case', async () => {
        await clearBrowserSession(page, context);
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await dismissCookieBanner(page, 'additional');
        await performAction('login', { email: user.localAuthorityOrg1Usr1.email, password: process.env.IDAM_PCS_USER_PASSWORD });
        await dismissCookieBanner(page, 'analytics');
      });

      await test.step('Then Enforce the order is not available to the claimant during breathing space (HDPI-6354 AC04)', async () => {
        // Load the case list first so the case page is fetched again, not just re-shown from the same document.
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.confirmEvictionEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: false,
        });
      });

      await test.step('When the caseworker logs back in and opens the case', async () => {
        CYAStore.getInstance().clearAll();
        await clearBrowserSession(page, context);
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await dismissCookieBanner(page, 'additional');
        await performAction('login', user.hearingCenterAdmin);
        await dismissCookieBanner(page, 'analytics');
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
      });

      await test.step('Then Lift breathing space is offered and Enter breathing space is not (HDPI-6345 AC01)', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enterBreathingSpaceEvent,
          shouldBeAvailable: false,
        });
      });

      await test.step('When the caseworker selects the Lift breathing space event (HDPI-6345 AC02)', async () => {
        await performAction('selectEventAndGo', {
          eventType: enterBreathingSpaceCaseworker.liftEvent,
          nextPage: liftBreathingSpace.mainHeader,
        });
      });

      await test.step('Then the Lift breathing space screen shows the case details and the Standard type, read-only (HDPI-6345 AC03 - AC05)', async () => {
        await performAction('validateLiftBreathingSpacePage', {
          typeOfBreathingSpace: enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText,
        });
      });

      await test.step('When the caseworker selects Save and continue', async () => {
        await performAction('reTryOnCallBackError', liftBreathingSpace.saveAndContinueButton, liftBreathingSpaceConfirm.mainHeader);
      });

      await test.step('And the Breathing space will be lifted screen is shown (HDPI-6345 AC06)', async () => {
        await performAction('validateLiftBreathingSpaceConfirmation');
        await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
      });

      await test.step('Then the case is no longer in breathing space', async () => {
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enterBreathingSpaceEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: false,
        });
        await performAction('clickTab', home.caseSummary);
        await performValidation('elementNotToBeVisible', '', [
          enterBreathingSpaceCaseworker.breathingSpaceDetailsSection,
          enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
        ]);
      });

      await test.step('When the claimant logs back in and opens the case', async () => {
        await clearBrowserSession(page, context);
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await dismissCookieBanner(page, 'additional');
        await performAction('login', { email: user.localAuthorityOrg1Usr1.email, password: process.env.IDAM_PCS_USER_PASSWORD });
        await dismissCookieBanner(page, 'analytics');
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
      });

      await test.step('Then Enforce the order is available to the claimant again', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: true,
        });
      });
    }
  );

  test('Caseworker enters breathing space while the claimant has a draft enforcement application',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6354` },
        { type: 'ac', description: 'AC03 (UI part). The REQUESTED_FOR_DELETION state change is out of scope (DB check).' },
      ],
    },
    async () => {
      await test.step('Given the claimant has a draft warrant of possession application', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplication.mainHeader,
        });
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.warrantOfPossessionRadioOption,
          nextPage: nameAndAddressForEviction.mainHeader,
        });
        await performAction('clickButton', nameAndAddressForEviction.cancelLink);
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.resumeDraftApplicationEvent,
          shouldBeAvailable: true,
        });
      });

      await test.step('When the caseworker puts the case into breathing space', async () => {
        await performAction('enterBreathingSpaceAPI', {
          data: enterBreathingSpaceApiData.mentalHealthCrisisMoratoriumPayload,
          email: user.hearingCenterAdmin.email,
          password: user.hearingCenterAdmin.password,
        });
      });

      await test.step('Then Enforce the order is not available to the claimant (AC03)', async () => {
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.confirmEvictionEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: false,
        });
      });
    }
  );
});

test.describe('[Enforcement - Lift Breathing Space Caseworker] HDPI-6345 @nightly', async () => {
  test.beforeEach(async ({ page, context }) => {
    await test.step('Given the caseworker logs in and opens the case', async () => {
      CYAStore.getInstance().clearAll();
      await clearBrowserSession(page, context);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', user.hearingCenterAdmin);
      await dismissCookieBanner(page, 'analytics');
      await performAction('navigateToUrl', caseSummaryUrl());
      await performValidation('mainHeader', caseSummary.mainHeader);
    });
  });

  test('Caseworker lifts a Mental Health Crisis Moratorium breathing space',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6345` },
        { type: 'ac', description: 'AC04 (Mental Health Crisis Moratorium), AC06' },
      ],
    },
    async () => {
      await test.step('And the case is in a Mental Health Crisis Moratorium breathing space', async () => {
        await performAction('enterBreathingSpaceAPI', {
          data: enterBreathingSpaceApiData.mentalHealthCrisisMoratoriumPayload,
          email: user.hearingCenterAdmin.email,
          password: user.hearingCenterAdmin.password,
        });
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
      });

      await test.step('When the caseworker selects the Lift breathing space event', async () => {
        await performAction('selectEventAndGo', {
          eventType: enterBreathingSpaceCaseworker.liftEvent,
          nextPage: liftBreathingSpace.mainHeader,
        });
      });

      await test.step('Then the Lift breathing space screen shows "Mental Health Crisis Moratorium" (AC04)', async () => {
        await performAction('validateLiftBreathingSpacePage', {
          typeOfBreathingSpace: enterBreathingSpace.mentalHealthRadioOption,
        });
      });

      await test.step('When the caseworker selects Save and continue', async () => {
        await performAction('reTryOnCallBackError', liftBreathingSpace.saveAndContinueButton, liftBreathingSpaceConfirm.mainHeader);
      });

      await test.step('And the Breathing space will be lifted screen is shown (AC06)', async () => {
        await performAction('validateLiftBreathingSpaceConfirmation');
        await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
      });

      await test.step('Then Lift breathing space is no longer offered', async () => {
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: false,
        });
      });
    });

  test('Caseworker cancels Lift breathing space when no type was recorded',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6345` },
        { type: 'ac', description: 'AC04 (Not provided), AC07. AC07 enforcement state checked indirectly (breathing space still active after Cancel).' },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6354` },
        { type: 'ac', description: 'AC06 (Not provided on the Summary tab)' },
      ],
    },
    async () => {
      await test.step('And the case is in breathing space with no type recorded', async () => {
        await performAction('enterBreathingSpaceAPI', {
          data: enterBreathingSpaceApiData.typeNotProvidedPayload,
          email: user.hearingCenterAdmin.email,
          password: user.hearingCenterAdmin.password,
        });
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
      });

      await test.step('When the caseworker selects the Lift breathing space event', async () => {
        await performAction('selectEventAndGo', {
          eventType: enterBreathingSpaceCaseworker.liftEvent,
          nextPage: liftBreathingSpace.mainHeader,
        });
      });

      await test.step('Then the Lift breathing space screen shows "Not provided" (AC04)', async () => {
        await performAction('validateLiftBreathingSpacePage', {
          typeOfBreathingSpace: liftBreathingSpace.notProvidedTypeDynamic,
        });
      });

      await test.step('When the caseworker selects Cancel, they are returned to the case (AC07)', async () => {
        await performAction('clickButton', liftBreathingSpace.cancelLink);
        await performValidation('mainHeader', caseSummary.mainHeader);
      });

      await test.step('And the breathing space has not been lifted (AC07)', async () => {
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: enterBreathingSpaceCaseworker.liftEvent,
          shouldBeAvailable: true,
        });
        await performAction('clickTab', home.caseSummary);
        await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.referenceNumber,
          enterBreathingSpaceApiData.typeNotProvidedPayload.breathingSpace_ReferenceNumber);
      });

      await test.step('And the Summary tab shows "Not provided" for the type and expected end date (HDPI-6354 AC06)', async () => {
        await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.type,
          liftBreathingSpace.notProvidedTypeDynamic);
        await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
          liftBreathingSpace.notProvidedTypeDynamic);
      });
    });
});

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    try {
      localStorage.clear();
      sessionStorage.clear();
    } catch {
      // Ignore if storage is not accessible
    }
  });
}
