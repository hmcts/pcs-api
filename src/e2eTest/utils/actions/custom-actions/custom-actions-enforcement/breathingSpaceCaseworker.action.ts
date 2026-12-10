import { expect, Page } from '@playwright/test';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { home, user } from '@data/page-data';
import { enterBreathingSpace } from '@data/page-data-figma/page-data-caseManagement-figma/enterBreathingSpace.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { caseSummary, enforcementApplication } from '@data/index.selector.enforcement';
import { dismissCookieBanner } from '@config/cookie-banner';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { initializeExecutor } from '@utils/controller';
import { IAction, actionData, actionRecord } from '@utils/interfaces/action.interface';
import { cyaStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { InputDateAction } from '@utils/actions/element-actions/inputDate.action';
import { LONG_TIMEOUT, MEDIUM_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';

export type BreathingSpaceTypeKey = 'mentalHealthCrisisMoratorium' | 'standard';

export type BreathingSpaceFormConfig = {
  referenceNumber?: string;
  startDate?: string;
  targetType?: BreathingSpaceTypeKey;
  expectedEndDate?: string;
};

export type BreathingSpaceCheckYourAnswersConfig = {
  referenceNumber?: string;
  startDateDisplay?: string;
  typeDisplayText: string;
  expectedEndDateDisplay?: string;
};

export type BreathingSpaceSummaryConfig = {
  referenceNumber: string;
  startDate: string;
  type: string;
  expectedEndDate: string;
};

export type EventAvailabilityConfig = {
  available?: string[];
  unavailable?: string[];
};

const asConfig = <T>(value: actionData | actionRecord | undefined): T => (value ?? {}) as unknown as T;

export const propertyAddress = () => {
  const address = createCaseApiData.createCasePayload.propertyAddress;
  return {
    line: `${address.AddressLine1}, ${address.PostTown}, ${address.PostCode}`,
    buildingStreet: address.AddressLine1,
    townCity: address.PostTown,
    postcode: address.PostCode,
  };
};

/**
 * HDPI-6354: caseworker Enter breathing space journey on a Local Authority-created case.
 * Registered in ActionEnforcementRegistry; call through performAction('<actionName>', config).
 */
export class BreathingSpaceCaseworkerAction implements IAction {
  private readonly inputDateAction = new InputDateAction();

  async execute(page: Page, action: string, fieldName?: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['createPaidPossessionClaim', () => this.createPaidPossessionClaim()],
      ['loginAsExUiClaimantUser', () => this.loginAsExUiClaimantUser(page)],
      ['loginAsHearingCentreTeamLeader', () => this.loginAsHearingCentreTeamLeader(page)],
      ['openCreatedCaseAsLocalAuthority', () => this.openCreatedCaseAsLocalAuthority(page)],
      ['openCreatedCaseSummary', () => this.openCreatedCaseSummary(page)],
      ['searchAndOpenCreatedCase', () => this.searchAndOpenCreatedCase(page)],
      ['signOutCurrentUser', () => this.signOutCurrentUser(page)],
      ['selectEnterBreathingSpaceEvent', () => this.selectEnterBreathingSpaceEvent(page)],
      ['assertEnterBreathingSpaceFormContent', () => this.assertEnterBreathingSpaceFormContent(page)],
      ['triggerInvalidBreathingSpaceDetailsAndAssertErrors', () => this.triggerInvalidBreathingSpaceDetailsAndAssertErrors(page)],
      ['fillBreathingSpaceForm', () => this.fillBreathingSpaceForm(page, asConfig<BreathingSpaceFormConfig>(fieldName))],
      ['continueToCheckYourAnswers', () => this.continueToCheckYourAnswers(page)],
      ['assertCheckYourAnswers', () => this.assertCheckYourAnswers(page, asConfig<BreathingSpaceCheckYourAnswersConfig>(fieldName))],
      ['submitBreathingSpaceAndAssertConfirmation', () => this.submitBreathingSpaceAndAssertConfirmation(page)],
      ['closeAndReturnToCaseDetails', () => this.closeAndReturnToCaseDetails()],
      ['assertBreathingSpaceSummaryDetails', () => this.assertBreathingSpaceSummaryDetails(asConfig<BreathingSpaceSummaryConfig>(fieldName))],
      ['assertEventAvailability', () => this.assertEventAvailability(page, asConfig<EventAvailabilityConfig>(fieldName))],
      ['refreshCaseAndAssertEventAvailability', () => this.refreshCaseAndAssertEventAvailability(page, asConfig<EventAvailabilityConfig>(fieldName))],
      ['cancelEnforcementApplication', () => this.cancelEnforcementApplication()],
      ['enterBreathingSpaceAsCaseworkerInNewSession', () => this.enterBreathingSpaceAsCaseworkerInNewSession(page)],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async inputDate(page: Page, label: string, value: string): Promise<void> {
    await this.inputDateAction.execute(page, 'inputDate', label, value);
  }

  private async createPaidPossessionClaim(): Promise<void> {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
    await performAction('getDefendantDetails', {
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
      payLoad: submitCaseApiData.submitCasePayload(),
    });
    await performAction('updatePaymentAPI');

    if (!caseInfo.id || !process.env.CASE_NUMBER) {
      throw new Error('HDPI-6354 prerequisite failed: case number was not captured after claim creation.');
    }
  }

  private async openCreatedCaseSummary(page: Page): Promise<void> {
    const caseSummaryUrl = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;
    const alreadyOnCase = page.url().split('#')[0] === caseSummaryUrl.split('#')[0];
    await performAction('navigateToUrl', caseSummaryUrl);
    if (alreadyOnCase) {
      // Same address apart from the #tab is a same-document navigation: the case is not fetched again,
      // so the Next step events would be stale (e.g. after another user changed the case). Reload it.
      await page.reload({ waitUntil: 'domcontentloaded' });
    }
    await expect(async () => {
      await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Summary`);
    }).toPass({ timeout: VERY_LONG_TIMEOUT });
    await performValidation('mainHeader', home.caseSummary);
  }

  private async validateCaseHeader(): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${propertyAddress().line}`,
    });
  }

  private async openCreatedCaseAsLocalAuthority(page: Page): Promise<void> {
    await this.openCreatedCaseSummary(page);
    await this.validateCaseHeader();
  }

  private async searchAndOpenCreatedCase(page: Page): Promise<void> {
    await this.openCreatedCaseSummary(page);
    await this.validateCaseHeader();
  }

  private async loginAsHearingCentreTeamLeader(page: Page): Promise<void> {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', enterBreathingSpaceCaseworker.caseworker);
    await dismissCookieBanner(page, 'analytics');
  }

  private async loginAsExUiClaimantUser(page: Page): Promise<void> {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', {
      email: user.localAuthorityOrg1Usr1.email,
      password: user.localAuthorityOrg1Usr1.password,
    });
    await dismissCookieBanner(page, 'analytics');
  }

  private async signOutCurrentUser(page: Page): Promise<void> {
    await performAction('clickButton', home.signOutButton);
    await expect(async () => {
      await expect(page.locator('input#email')).toBeVisible({ timeout: SHORT_TIMEOUT });
    }).toPass({ timeout: LONG_TIMEOUT });
  }

  private async selectEnterBreathingSpaceEvent(page: Page): Promise<void> {
    await this.openCreatedCaseSummary(page);

    const eventTriggerPromise = page.waitForResponse(
      (response) =>
        response.url().includes(`/event-triggers/${enterBreathingSpaceCaseworker.enterEventId}`) &&
        response.request().method() === 'GET',
      { timeout: VERY_LONG_TIMEOUT }
    );

    // Framework action: selects the event, clicks Go, retries and fails fast on an error summary.
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enterBreathingSpaceEvent,
      nextPage: enterBreathingSpace.mainHeader,
    });

    const eventTriggerResponse = await eventTriggerPromise;
    expect(
      eventTriggerResponse.status(),
      'Enter breathing space event-triggers request should succeed'
    ).toBe(200);

    await expect(page).toHaveURL(new RegExp(`/trigger/${enterBreathingSpaceCaseworker.enterEventId}(?:/|\\?|#|$)`));
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
  }

  private async assertEnterBreathingSpaceFormContent(page: Page): Promise<void> {
    await this.validateCaseHeader();
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.referenceNumberTextLabel });
    await performValidation('text', {
      elementType: 'inlineText',
      text: enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
    });
    await performValidation('text', {
      elementType: 'inlineText',
      text: enterBreathingSpace.youShouldEnterStartDateHintText,
    });
    await performValidation('text', {
      elementType: 'inlineText',
      text: enterBreathingSpace.whichTypeOfBreathingSpace,
    });
    await performValidation('text', {
      elementType: 'inlineText',
      text: enterBreathingSpace.standardBreathingSpaceHintText,
    });
    await performValidation('elementToBeVisible', enterBreathingSpace.mentalHealthRadioOption);
    await performValidation('elementToBeVisible', enterBreathingSpace.standardBreathingSpaceRadioOption);
    await expect(page.getByRole('button', { name: enterBreathingSpace.continueButton, exact: true })).toBeVisible();
  }

  private async selectBreathingSpaceType(type: BreathingSpaceTypeKey): Promise<void> {
    await performAction('clickRadioButton', {
      question: enterBreathingSpace.whichTypeOfBreathingSpace,
      option:
        type === 'mentalHealthCrisisMoratorium'
          ? enterBreathingSpace.mentalHealthRadioOption
          : enterBreathingSpace.standardBreathingSpaceRadioOption,
    });
  }

  private async fillBreathingSpaceForm(page: Page, config: BreathingSpaceFormConfig): Promise<void> {
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);

    cyaStore.clearStore();

    if (config.referenceNumber) {
      await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, config.referenceNumber);
    }
    if (config.startDate) {
      await this.inputDate(page, enterBreathingSpace.whenDidBreathingSpaceStartQuestion, config.startDate);
      cyaStore.captureAnswer('inputDate', enterBreathingSpace.whenDidBreathingSpaceStartQuestion, config.startDate);
    }
    if (config.targetType) {
      await this.selectBreathingSpaceType(config.targetType);
    }
    if (config.targetType === 'standard' && config.expectedEndDate) {
      await this.inputDate(page, enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel, config.expectedEndDate);
      cyaStore.captureAnswer(
        'inputDate',
        enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel,
        config.expectedEndDate
      );
    }
  }

  private async continueToCheckYourAnswers(page: Page): Promise<void> {
    const checkYourAnswers = page.getByText(enterBreathingSpaceCaseworker.checkYourAnswersHeader, { exact: true });
    const continueButton = page.getByRole('button', { name: enterBreathingSpace.continueButton, exact: true });
    const errorSummary = page.locator(
      'h3.error-summary-heading:text-is("The event could not be created"), h3.error-summary-heading:text-is("Errors"), h2#error-summary-title:text-is("There is a problem"), h3#edit-case-event_error-summary-heading'
    );

    await expect(async () => {
      if (!(await checkYourAnswers.first().isVisible().catch(() => false))) {
        await expect(continueButton).toBeVisible({ timeout: SHORT_TIMEOUT });
        const validatePromise = page.waitForResponse(
          (response) =>
            response.url().includes('/validate') &&
            response.url().includes('/case-types/') &&
            response.request().method() === 'POST',
          { timeout: LONG_TIMEOUT }
        );
        await continueButton.click();
        const validateResponse = await validatePromise;
        expect(
          validateResponse.status(),
          `Enter breathing space mid-event validate should succeed; got ${validateResponse.status()}`
        ).toBeLessThan(400);
      }

      await expect(
        errorSummary,
        'Unexpected callback/validation error after Continue on Enter breathing space'
      ).toHaveCount(0, { timeout: SHORT_TIMEOUT });
      await expect(checkYourAnswers.first()).toBeVisible({ timeout: SHORT_TIMEOUT });
    }).toPass({
      timeout: MEDIUM_TIMEOUT + MEDIUM_TIMEOUT,
    });
  }

  private async assertCheckYourAnswers(page: Page, config: BreathingSpaceCheckYourAnswersConfig): Promise<void> {
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await this.validateCaseHeader();
    await performValidation('text', {
      elementType: 'paragraph',
      text: enterBreathingSpaceCaseworker.checkYourAnswersHeader,
    });
    await performValidation('text', {
      elementType: 'paragraph',
      text: enterBreathingSpaceCaseworker.checkInfoText,
    });
    if (config.referenceNumber) {
      await performValidation('text', { elementType: 'paragraph', text: config.referenceNumber });
    }
    if (config.startDateDisplay) {
      await performValidation('text', { elementType: 'paragraph', text: config.startDateDisplay });
    }
    await performValidation('text', { elementType: 'inlineText', text: config.typeDisplayText });
    await expect(page.getByRole('link', { name: enterBreathingSpaceCaseworker.changeLink }).first()).toBeVisible();
    await expect(
      page.getByRole('button', { name: enterBreathingSpaceCaseworker.submitButton, exact: true })
    ).toBeVisible();
    await expect(
      page.getByRole('button', { name: enterBreathingSpaceCaseworker.previousButton, exact: true })
    ).toBeVisible();
    if (config.expectedEndDateDisplay) {
      await performValidation('text', { elementType: 'paragraph', text: config.expectedEndDateDisplay });
    }
  }

  private async submitBreathingSpaceAndAssertConfirmation(page: Page): Promise<void> {
    const address = propertyAddress();
    const submitResponsePromise = page.waitForResponse(
      (response) =>
        response.url().includes(`/cases/${process.env.CASE_NUMBER}/events`) &&
        response.request().method() === 'POST'
    );

    await performAction('clickButton', enterBreathingSpaceCaseworker.submitButton);

    const submitResponse = await submitResponsePromise;
    expect(submitResponse.status(), 'Enter breathing space event submit should return 201').toBe(201);

    const confirmationPanel = page.locator('.govuk-panel--confirmation, .govuk-panel').first();
    await expect(confirmationPanel).toContainText(enterBreathingSpaceCaseworker.confirmationHeader);
    const panelText = (await confirmationPanel.innerText()).replace(/\s+/g, ' ');
    expect(panelText.replace(/-/g, '')).toContain(caseInfo.id);
    expect(panelText).toContain(address.buildingStreet);
    expect(panelText).toContain(address.townCity);
    expect(panelText).toContain(address.postcode);

    await performValidation('text', {
      elementType: 'subHeader',
      text: enterBreathingSpaceCaseworker.whatHappensNextHeader,
    });
    await performValidation('text', {
      elementType: 'paragraph',
      text: enterBreathingSpaceCaseworker.whatHappensNextText,
    });
    await expect(
      page.getByRole('button', {
        name: enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton,
        exact: true,
      })
    ).toBeVisible();
  }

  private async closeAndReturnToCaseDetails(): Promise<void> {
    await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
    await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
    await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
  }

  private async assertBreathingSpaceSummaryDetails(expected: BreathingSpaceSummaryConfig): Promise<void> {
    await performAction('clickTab', home.caseSummary);
    await performValidation('mainHeader', home.caseSummary);
    await performValidation('elementToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
    await performValidation(
      'formLabelValue',
      enterBreathingSpaceCaseworker.summaryLabels.referenceNumber,
      expected.referenceNumber
    );
    await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.startDate, expected.startDate);
    await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.type, expected.type);
    await performValidation(
      'formLabelValue',
      enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
      expected.expectedEndDate
    );
  }

  private async getNextStepEventOptions(page: Page): Promise<string[]> {
    const select = page.getByLabel(caseSummary.nextStepEventList, { exact: true });
    await expect(select).toBeVisible({ timeout: LONG_TIMEOUT });
    const options = await select.locator('option').allTextContents();
    return options.map((option) => option.trim()).filter(Boolean);
  }

  private async assertEventAvailability(page: Page, expectations: EventAvailabilityConfig): Promise<void> {
    const options = await this.getNextStepEventOptions(page);
    for (const eventName of expectations.available ?? []) {
      expect(options, `Expected "${eventName}" available. Options: ${options.join(', ')}`).toContain(eventName);
    }
    for (const eventName of expectations.unavailable ?? []) {
      expect(options, `Expected "${eventName}" unavailable. Options: ${options.join(', ')}`).not.toContain(eventName);
    }
  }

  private async refreshCaseAndAssertEventAvailability(page: Page, expectations: EventAvailabilityConfig): Promise<void> {
    await this.openCreatedCaseSummary(page);
    await this.assertEventAvailability(page, expectations);
  }

  /**
   * Invalid-input checks on the same form instance. Does not submit the event.
   * After this action the form still has invalid data: the caller must overwrite it with valid values.
   */
  private async triggerInvalidBreathingSpaceDetailsAndAssertErrors(page: Page): Promise<void> {
    // 1) Invalid date is caught client-side before the validate API call.
    await this.inputDate(
      page,
      enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
      enterBreathingSpaceCaseworker.invalidDetails.invalidStartDate
    );
    await performAction('clickButton', enterBreathingSpace.continueButton);
    await expect(page.getByRole('alert', { name: enterBreathingSpaceCaseworker.thereIsAProblemHeader })).toBeVisible();
    await performValidation('text', {
      elementType: 'subHeading',
      text: enterBreathingSpaceCaseworker.thereIsAProblemHeader,
    });
    await expect(page.getByText(enterBreathingSpaceCaseworker.invalidDetails.invalidStartDateFieldError)).toBeVisible();

    // 2) With a valid past date, an over-long reference triggers server-side validate (422).
    await this.inputDate(
      page,
      enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
      enterBreathingSpaceCaseworker.populatedConfig.startDate
    );
    await performAction(
      'inputText',
      enterBreathingSpace.referenceNumberTextLabel,
      enterBreathingSpaceCaseworker.invalidDetails.referenceNumberTooLong
    );
    const validateResponsePromise = page.waitForResponse(
      (response) =>
        response.url().includes('/validate') &&
        response.url().includes('/case-types/') &&
        response.request().method() === 'POST'
    );
    await performAction('clickButton', enterBreathingSpace.continueButton);
    const validateResponse = await validateResponsePromise;
    expect(validateResponse.status()).toBe(422);
    const body = await validateResponse.json();
    expect(String(body.message)).toContain(enterBreathingSpaceCaseworker.caseDataValidationFailed);
    // Message appears in both the error summary (li) and the inline field error: assert each scoped locator.
    await expect(
      page.locator('li.ccd-error-summary-li').getByText(enterBreathingSpaceCaseworker.invalidDetails.referenceNumberMaxLengthDetail)
    ).toBeVisible();
    await expect(
      page.locator('#caseEditForm').getByText(enterBreathingSpaceCaseworker.invalidDetails.referenceNumberMaxLengthDetail)
    ).toBeVisible();
    await expect(page.getByText(enterBreathingSpaceCaseworker.eventCouldNotBeCreatedHeader)).toBeVisible();
  }

  /** Leaves the open Enforce the order application without submitting it, so the draft is kept. */
  private async cancelEnforcementApplication(): Promise<void> {
    await performAction('clickButton', enforcementApplication.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
  }

  /**
   * Runs the caseworker Enter breathing space journey in a separate browser context.
   * Used by specs on the shared LA storageState: the LA user is never signed out, so other
   * tests running in parallel keep a valid session. Both executors are switched to the
   * caseworker page and restored to the original page afterwards.
   */
  private async enterBreathingSpaceAsCaseworkerInNewSession(page: Page): Promise<void> {
    const browser = page.context().browser();
    if (!browser) {
      throw new Error('enterBreathingSpaceAsCaseworkerInNewSession: no browser available to open a caseworker session.');
    }
    // Inside Playwright Test, browser.newContext() inherits the config's `use` options, including the
    // shared LA storageState. Pass an explicitly empty state so the caseworker starts signed out.
    const caseworkerContext = await browser.newContext({
      viewport: page.viewportSize(),
      storageState: { cookies: [], origins: [] },
    });
    const caseworkerPage = await caseworkerContext.newPage();
    initializeExecutor(caseworkerPage);
    initializeEnforcementExecutor(caseworkerPage);
    try {
      await this.enterBreathingSpaceAsCaseworker(caseworkerPage);
    } finally {
      await caseworkerContext.close();
      initializeExecutor(page);
      initializeEnforcementExecutor(page);
    }
  }

  /** Same steps and checks as the caseworker parts of enforcement.breathingspace.caseworker.spec.ts. */
  private async enterBreathingSpaceAsCaseworker(page: Page): Promise<void> {
    const populated = enterBreathingSpaceCaseworker.populatedConfig;
    const checkYourAnswersConfig: BreathingSpaceCheckYourAnswersConfig = {
      referenceNumber: populated.referenceNumber,
      startDateDisplay: populated.startDateCyaDisplay,
      typeDisplayText: populated.typeDisplayText,
    };

    await this.loginAsHearingCentreTeamLeader(page);
    await this.searchAndOpenCreatedCase(page);
    await this.assertEventAvailability(page, {
      available: [caseSummary.enterBreathingSpaceEvent],
      unavailable: [enterBreathingSpaceCaseworker.liftEvent],
    });

    await this.selectEnterBreathingSpaceEvent(page);
    await this.assertEnterBreathingSpaceFormContent(page);
    await this.triggerInvalidBreathingSpaceDetailsAndAssertErrors(page);
    await this.fillBreathingSpaceForm(page, {
      referenceNumber: populated.referenceNumber,
      startDate: populated.startDate,
      targetType: populated.targetType,
    });
    await this.continueToCheckYourAnswers(page);
    await this.assertCheckYourAnswers(page, checkYourAnswersConfig);

    await performAction('clickButton', enterBreathingSpaceCaseworker.previousButton);
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await performValidation(
      'validateInputTextValues',
      { textLabel: enterBreathingSpace.referenceNumberTextLabel },
      { expected: populated.referenceNumber }
    );
    await performValidation('radioButtonChecked', enterBreathingSpace.mentalHealthRadioOption, true);
    await this.continueToCheckYourAnswers(page);
    await this.assertCheckYourAnswers(page, checkYourAnswersConfig);

    // AC01
    await this.submitBreathingSpaceAndAssertConfirmation(page);

    // AC05: "Close and Return to case details" returns to the previously opened case tab (standard ExUI),
    // so no specific tab is asserted; the update banner and case number confirm the user is back on the case.
    await this.closeAndReturnToCaseDetails();

    // AC06
    await this.assertBreathingSpaceSummaryDetails({
      referenceNumber: populated.referenceNumber,
      startDate: populated.startDateSummary,
      type: populated.typeDisplayText,
      expectedEndDate: enterBreathingSpaceCaseworker.notProvided,
    });

    // AC07
    const afterSubmission: EventAvailabilityConfig = {
      available: [enterBreathingSpaceCaseworker.liftEvent],
      unavailable: [caseSummary.enterBreathingSpaceEvent],
    };
    await this.assertEventAvailability(page, afterSubmission);
    await this.refreshCaseAndAssertEventAvailability(page, afterSubmission);
  }
}
