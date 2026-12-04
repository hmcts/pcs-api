/**
 * HDPI-6354 – Enter Breathing Space caseworker helpers.
 * Called directly from enforcement.breathingspace.caseworker.spec.ts.
 * Not registered in the shared enforcement action registry (no shared file changes).
 */
import { expect, Page } from '@playwright/test';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { home, user } from '@data/page-data';
import { enterBreathingSpace } from '@data/page-data-figma/page-data-caseManagement-figma/enterBreathingSpace.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { caseSummary } from '@data/index.selector.enforcement';
import { dismissCookieBanner } from '@config/cookie-banner';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { performAction, performValidation } from '@utils/controller-enforcement';
import { cyaStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { InputDateAction } from '@utils/actions/element-actions/inputDate.action';
import { pageHeading } from '@utils/common/locator.utils';
import { actionRetries, LONG_TIMEOUT, MEDIUM_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';

export type BreathingSpaceTypeKey = 'mentalHealthCrisisMoratorium' | 'standard';

export type BreathingSpaceFormConfig = {
  referenceNumber?: string;
  startDate?: string;
  targetType?: BreathingSpaceTypeKey;
  expectedEndDate?: string;
};

const propertyAddress = () => {
  const address = createCaseApiData.createCasePayload.propertyAddress;
  return {
    line: `${address.AddressLine1}, ${address.PostTown}, ${address.PostCode}`,
    buildingStreet: address.AddressLine1,
    townCity: address.PostTown,
    postcode: address.PostCode,
  };
};

const inputDateAction = new InputDateAction();

async function inputDate(page: Page, label: string, value: string): Promise<void> {
  await inputDateAction.execute(page, 'inputDate', label, value);
}

/**
 * Same claim-creation sequence as enforcement.spec.ts / enforcement.confirmEviction.spec.ts:
 * createCaseAPI → submitCaseAPI → updatePaymentAPI (LA bearer token from global setup).
 */
export async function createPaidPossessionClaim(): Promise<string> {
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
  return caseInfo.id;
}

/** Open the created case as the already-authenticated LA user (storageState), matching enforcement specs. */
export async function openCreatedCaseAsLocalAuthority(page: Page): Promise<void> {
  await performAction(
    'navigateToUrl',
    `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
  );
  await expect(async () => {
    await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Summary`);
  }).toPass({ timeout: VERY_LONG_TIMEOUT });
  await performValidation('mainHeader', home.caseSummary);
  await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
  await performValidation('text', {
    elementType: 'paragraph',
    text: `Property address: ${propertyAddress().line}`,
  });
}

export async function loginAsHearingCentreTeamLeader(page: Page): Promise<void> {
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', enterBreathingSpaceCaseworker.caseworker);
  await dismissCookieBanner(page, 'analytics');
}

export async function searchAndOpenCreatedCase(page: Page): Promise<void> {
  // Header Find stays on My work for this caseworker. Open the known case directly,
  // matching navigateToSummaryPage / HDPI-3317.
  await openCreatedCaseSummary(page);
  await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
  await performValidation('text', {
    elementType: 'paragraph',
    text: `Property address: ${propertyAddress().line}`,
  });
}

export async function openCreatedCaseSummary(page: Page): Promise<void> {
  await performAction(
    'navigateToUrl',
    `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
  );
  await expect(async () => {
    await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Summary`);
  }).toPass({ timeout: VERY_LONG_TIMEOUT });
  await performValidation('mainHeader', home.caseSummary);
}

export async function signOutCurrentUser(page: Page): Promise<void> {
  await performAction('clickButton', home.signOutButton);
  await expect(async () => {
    await expect(page.locator('input#email')).toBeVisible({ timeout: SHORT_TIMEOUT });
  }).toPass({ timeout: LONG_TIMEOUT });
}

/**
 * ExUI claimant-side user for Enforce the order checks after Breathing Space.
 * Uses the Local Authority creator (same user as enforcement.spec.ts storageState).
 */
export async function loginAsExUiClaimantUser(page: Page): Promise<void> {
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', {
    email: user.localAuthorityOrg1Usr1.email,
    password: user.localAuthorityOrg1Usr1.password,
  });
  await dismissCookieBanner(page, 'analytics');
}

/**
 * Launch Enter Breathing Space from the created case.
 *
 * Latest failure (error-context.md): Summary was open, "Enter breathing space" was
 * selected, GET /event-triggers/enterBreathingSpace returned 200, and the page stayed
 * on the case Summary with Go still visible. A single Go click did not route to
 * /trigger/enterBreathingSpace/. Reloading re-initialises the ExUI case view after
 * Find → Summary navigation. Go is then retried only while it remains, matching
 * SelectEventAndGoAction, until the event form heading is shown.
 */
export async function selectEnterBreathingSpaceEvent(page: Page): Promise<void> {
  await openCreatedCaseSummary(page);
  await page.reload({ waitUntil: 'load' });
  if (/\/login|\/sign-in|idam/i.test(page.url())) {
    throw new Error('Case page reload redirected to login; the caseworker session was not retained.');
  }
  await openCreatedCaseSummary(page);

  const nextStep = page.getByLabel(caseSummary.nextStepEventList, { exact: true });
  await expect(nextStep).toBeVisible({ timeout: LONG_TIMEOUT });
  await expect(nextStep).toBeEnabled();
  await expect(
    nextStep.getByRole('option', { name: caseSummary.enterBreathingSpaceEvent, exact: true })
  ).toHaveCount(1);

  await nextStep.selectOption({ label: caseSummary.enterBreathingSpaceEvent });
  await expect(nextStep.locator('option:checked')).toHaveText(caseSummary.enterBreathingSpaceEvent);

  const goButton = page.getByRole('button', { name: caseSummary.go, exact: true });
  await expect(goButton).toBeVisible();
  await expect(goButton).toBeEnabled();

  const eventTriggerPromise = page.waitForResponse(
    (response) =>
      response.url().includes(`/event-triggers/${enterBreathingSpaceCaseworker.enterEventId}`) &&
      response.request().method() === 'GET',
    { timeout: VERY_LONG_TIMEOUT }
  );

  const formHeading = pageHeading(page, enterBreathingSpace.mainHeader);
  const errorSummary = page.locator('.govuk-error-summary, .error-summary').filter({ visible: true }).first();

  for (let attempt = 1; attempt <= actionRetries; attempt++) {
    if (await goButton.isVisible().catch(() => false)) {
      await goButton.click();
    }
    const opened = await formHeading
      .waitFor({ state: 'visible', timeout: attempt === 1 ? LONG_TIMEOUT : MEDIUM_TIMEOUT })
      .then(() => true)
      .catch(() => false);
    if (opened) {
      break;
    }
    if (await errorSummary.isVisible().catch(() => false)) {
      const text = (await errorSummary.innerText().catch(() => '')).replace(/\s+/g, ' ').trim();
      throw new Error(`Enter breathing space was refused after Go: ${text || '<no error text>'}`);
    }
    if (attempt === actionRetries) {
      throw new Error(
        'Enter breathing space did not open. GET event-triggers may have succeeded, but the page stayed on the case view with Go still available.'
      );
    }
  }

  const eventTriggerResponse = await eventTriggerPromise;
  expect(
    eventTriggerResponse.status(),
    'Enter breathing space event-triggers request should succeed'
  ).toBe(200);

  await expect(page).toHaveURL(new RegExp(`/trigger/${enterBreathingSpaceCaseworker.enterEventId}(?:/|\\?|#|$)`));
  await performValidation('mainHeader', enterBreathingSpace.mainHeader);
}

export async function assertEnterBreathingSpaceFormContent(page: Page): Promise<void> {
  const address = propertyAddress();
  await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
  await performValidation('text', {
    elementType: 'paragraph',
    text: `Property address: ${address.line}`,
  });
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

export async function selectBreathingSpaceType(page: Page, type: BreathingSpaceTypeKey): Promise<void> {
  const question = enterBreathingSpace.whichTypeOfBreathingSpace;
  if (type === 'mentalHealthCrisisMoratorium') {
    await performAction('clickRadioButton', {
      question,
      option: enterBreathingSpace.mentalHealthRadioOption,
    });
  } else {
    await performAction('clickRadioButton', {
      question,
      option: enterBreathingSpace.standardBreathingSpaceRadioOption,
    });
  }
}

export async function fillBreathingSpaceForm(page: Page, config: BreathingSpaceFormConfig): Promise<void> {
  await performValidation('mainHeader', enterBreathingSpace.mainHeader);

  // Submit validates every captured answer. Drop the case-search box and the
  // earlier invalid reference, then capture only the values this submission shows.
  // Same reset Case Management uses before re-checking Breathing Space answers.
  cyaStore.clearStore();

  if (config.referenceNumber) {
    await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, config.referenceNumber);
  }
  if (config.startDate) {
    await inputDate(page, enterBreathingSpace.whenDidBreathingSpaceStartQuestion, config.startDate);
    cyaStore.captureAnswer(
      'inputDate',
      enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
      config.startDate
    );
  }
  if (config.targetType) {
    await selectBreathingSpaceType(page, config.targetType);
  }
  if (config.targetType === 'standard' && config.expectedEndDate) {
    await inputDate(page, enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel, config.expectedEndDate);
    cyaStore.captureAnswer(
      'inputDate',
      enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel,
      config.expectedEndDate
    );
  }
}

/**
 * Continue from the Breathing Space form to Check your answers.
 *
 * Root cause of prior timeout: a single Continue click + wait for CYA text failed when the CCD
 * mid-event validate callback stalled or failed transiently while the form page stayed visible
 * with no stable error summary. Event h1 remains "Enter breathing space", so h1-based navigation
 * waits (used by other enforcement journeys) cannot be used.
 *
 * Fix: mirror reTryOnCallBackError — retry Continue until CYA text is visible and no callback
 * error summary remains. Only click while CYA is not yet shown (CYA has Submit, not Continue).
 */
export async function continueToCheckYourAnswers(page: Page): Promise<void> {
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

export async function assertCheckYourAnswers(
  page: Page,
  config: {
    referenceNumber?: string;
    startDateDisplay?: string;
    typeDisplayText: string;
    expectedEndDateDisplay?: string;
  }
): Promise<void> {
  const address = propertyAddress();
  await performValidation('mainHeader', enterBreathingSpace.mainHeader);
  await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
  await performValidation('text', {
    elementType: 'paragraph',
    text: `Property address: ${address.line}`,
  });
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

export async function submitBreathingSpaceAndAssertConfirmation(page: Page): Promise<void> {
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

  // Confirmation markdown renders this as <h3 class="govuk-heading-s"> (not a span).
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

export async function closeAndReturnToCaseDetails(): Promise<void> {
  await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
  await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
  await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
}

export async function assertBreathingSpaceSummaryDetails(expected: {
  referenceNumber: string;
  startDate: string;
  type: string;
  expectedEndDate: string;
}): Promise<void> {
  await performAction('clickTab', home.caseSummary);
  await performValidation('mainHeader', home.caseSummary);
  await performValidation('elementToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
  await performValidation(
    'formLabelValue',
    enterBreathingSpaceCaseworker.summaryLabels.referenceNumber,
    expected.referenceNumber
  );
  await performValidation(
    'formLabelValue',
    enterBreathingSpaceCaseworker.summaryLabels.startDate,
    expected.startDate
  );
  await performValidation('formLabelValue', enterBreathingSpaceCaseworker.summaryLabels.type, expected.type);
  await performValidation(
    'formLabelValue',
    enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
    expected.expectedEndDate
  );
}

export async function getNextStepEventOptions(page: Page): Promise<string[]> {
  const select = page.getByLabel(caseSummary.nextStepEventList, { exact: true });
  await expect(select).toBeVisible({ timeout: LONG_TIMEOUT });
  const options = await select.locator('option').allTextContents();
  return options.map((option) => option.trim()).filter(Boolean);
}

export async function assertEventAvailability(
  page: Page,
  expectations: { available?: string[]; unavailable?: string[] }
): Promise<void> {
  const options = await getNextStepEventOptions(page);
  for (const eventName of expectations.available ?? []) {
    expect(options, `Expected "${eventName}" available. Options: ${options.join(', ')}`).toContain(eventName);
  }
  for (const eventName of expectations.unavailable ?? []) {
    expect(options, `Expected "${eventName}" unavailable. Options: ${options.join(', ')}`).not.toContain(eventName);
  }
}

export async function refreshCaseAndAssertEventAvailability(
  page: Page,
  expectations: { available?: string[]; unavailable?: string[] }
): Promise<void> {
  await openCreatedCaseSummary(page);
  await assertEventAvailability(page, expectations);
}

/**
 * Invalid-input checks on the same form instance. Does not submit the event.
 * After this helper the form still has invalid data — caller must overwrite with valid values.
 */
export async function triggerInvalidBreathingSpaceDetailsAndAssertErrors(page: Page): Promise<void> {
  // 1) Invalid date is caught client-side before the validate API call.
  await inputDate(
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
  await inputDate(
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
  // Message appears in both the error summary (li) and the inline field error — assert each scoped locator.
  await expect(
    page.locator('li.ccd-error-summary-li').getByText(
      enterBreathingSpaceCaseworker.invalidDetails.referenceNumberMaxLengthDetail
    )
  ).toBeVisible();
  await expect(
    page.locator('#caseEditForm').getByText(
      enterBreathingSpaceCaseworker.invalidDetails.referenceNumberMaxLengthDetail
    )
  ).toBeVisible();
  await expect(page.getByText(enterBreathingSpaceCaseworker.eventCouldNotBeCreatedHeader)).toBeVisible();
}

export { propertyAddress };
