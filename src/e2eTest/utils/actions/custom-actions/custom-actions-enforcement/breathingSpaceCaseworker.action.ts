import { expect, Page } from '@playwright/test';
import { createCaseApiData } from '@data/api-data';
import { caseSummary as englishCaseSummary, user } from '@data/page-data';
import { home } from '@data/index.selector.commonComponent';
import { caseSummary, enterBreathingSpaceCaseworker } from '@data/index.selector.enforcement';
import {
  enterBreathingSpace,
  enterBreathingSpacecheckYourAnswers,
} from '@data/page-data/page-data-caseManagement';
import { enterBreathingSpaceCaseworker as englishEnterBreathingSpaceCaseworker } from '@data/page-data/page-data-enforcement/enterBreathingSpaceCaseworker.page.data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { addressInfo } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import {
  initializeCMExecutor,
  performAction as performCaseManagementAction,
} from '@utils/controller-caseManagement';
import { IAction, actionData, actionRecord } from '@utils/interfaces/action.interface';
import { switchToWelshIfEnabled } from '@utils/common/welsh.utils';
import { cyaStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';

/**
 * HDPI-6354: breathing-space-specific steps only.
 * Everything generic (login, navigation, event selection, the Enter breathing space form, check your answers,
 * Previous, submit) reuses existing framework actions.
 */
export class BreathingSpaceCaseworkerAction implements IAction {
  async execute(page: Page, action: string, _fieldName?: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['enterBreathingSpaceAsCaseworkerInNewSession', () => this.enterBreathingSpaceAsCaseworkerInNewSession(page)],
      ['validateBreathingSpaceConfirmation', () => this.validateBreathingSpaceConfirmation(page)],
      ['validateBreathingSpaceSummaryDetails', () => this.validateBreathingSpaceSummaryDetails()],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  /**
   * Runs the caseworker Enter breathing space journey in a separate, signed-out browser context, so the
   * shared LA storageState used by the calling spec is never signed out. All executors are switched to the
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
    this.switchExecutors(caseworkerPage);
    try {
      await this.enterBreathingSpaceAsCaseworker(caseworkerPage);
    } finally {
      await caseworkerContext.close();
      this.switchExecutors(page);
    }
  }

  private switchExecutors(page: Page): void {
    initializeExecutor(page);
    initializeEnforcementExecutor(page);
    initializeCMExecutor(page);
  }

  private async enterBreathingSpaceAsCaseworker(page: Page): Promise<void> {
    // Start the caseworker journey with an empty Check your answers store: answers recorded earlier in the
    // calling test (e.g. the claimant's enforcement application) must not be checked on the breathing space CYA page.
    cyaStore.clearStore();

    // The caseworker completes the form in English even in Welsh runs: the shared caseManagement steps and
    // page data have no Welsh version. The case page is switched to Welsh afterwards.
    // Login and case navigation: existing framework actions (same caseworker as the caseManagement breathing space spec).
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');
    // The reused caseManagement checks read the property address stored by getAddressInfo
    // (the caseManagement breathing space spec calls it in its beforeEach).
    await performCaseManagementAction('getAddressInfo', { data: createCaseApiData.createCasePayload });

    await performValidation('dropdownOption', englishCaseSummary.nextStepEventList, {
      text: englishCaseSummary.enterBreathingSpaceEvent,
      shouldBeAvailable: true,
    });
    await performValidation('dropdownOption', englishCaseSummary.nextStepEventList, {
      text: englishEnterBreathingSpaceCaseworker.liftEvent,
      shouldBeAvailable: false,
    });

    // Enter breathing space form, check your answers, Previous and submit: existing caseManagement actions.
    await performAction('selectEventAndGo', {
      eventType: englishCaseSummary.enterBreathingSpaceEvent,
      nextPage: enterBreathingSpace.mainHeader,
      nextStepLabel: englishCaseSummary.nextStepEventList,
      goLabel: englishCaseSummary.go,
    });
    await performCaseManagementAction('validateEnterBreathingSpacePage');
    await performCaseManagementAction('validateReferenceNumberLengthError');
    await performCaseManagementAction('validateFutureStartDateError');
    await performCaseManagementAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
    await performCaseManagementAction('validateCheckYourAnswersPage', {
      ...enterBreathingSpacecheckYourAnswers.happyPathConfig,
      referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber,
    });
    await performCaseManagementAction('clickPreviousAndValidateAnswersRetained');
    await performCaseManagementAction('submitCheckYourAnswers');

    // AC01
    await this.validateBreathingSpaceConfirmation(page);

    // AC05: "Close and Return to case details" returns to the previously opened case tab (standard ExUI),
    // so no specific tab is asserted; the update banner and case number confirm the user is back on the case.
    await performAction('clickButton', englishEnterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
    await performValidation('bannerAlert', englishEnterBreathingSpaceCaseworker.caseUpdatedBannerPattern);

    await switchToWelshIfEnabled(page);

    // AC06
    await this.validateBreathingSpaceSummaryDetails();

    // AC07
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: enterBreathingSpaceCaseworker.liftEvent,
      shouldBeAvailable: true,
    });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.enterBreathingSpaceEvent,
      shouldBeAvailable: false,
    });
  }

  /** AC01: the confirmation panel shows the case number and the possession property address. */
  private async validateBreathingSpaceConfirmation(page: Page): Promise<void> {
    const confirmationPanel = page.locator('.govuk-panel--confirmation, .govuk-panel').first();
    await expect(confirmationPanel).toContainText(enterBreathingSpacecheckYourAnswers.confirmationHeader);
    await expect(confirmationPanel).toContainText(caseInfo.fid);
    await expect(confirmationPanel).toContainText(addressInfo.buildingStreet);
    await expect(confirmationPanel).toContainText(addressInfo.townCity);
    await expect(confirmationPanel).toContainText(addressInfo.engOrWalPostcode);
  }

  /** AC06: the Summary tab shows the breathing space details that were submitted. */
  private async validateBreathingSpaceSummaryDetails(): Promise<void> {
    const submitted = enterBreathingSpacecheckYourAnswers;
    const labels = enterBreathingSpaceCaseworker.summaryLabels;
    await performAction('clickTab', home.caseSummary);
    await performValidation('elementToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
    // Previous step changed the reference to changeConfig.updatedReferenceNumber.
    await performValidation('formLabelValue', labels.referenceNumber, submitted.changeConfig.updatedReferenceNumber);
    await performValidation('formLabelValue', labels.startDate, this.toSummaryDate(submitted.happyPathConfig.startDateDisplay));
    await performValidation('formLabelValue', labels.type, submitted.happyPathConfig.typeDisplayText);
    await performValidation(
      'formLabelValue',
      labels.expectedEndDate,
      this.toSummaryDate(submitted.happyPathConfig.expectedEndDateDisplay)
    );
  }

  /** Check your answers shows dates as "1 Feb 2026"; the Summary tab shows dd/MM/yyyy. */
  private toSummaryDate(displayDate: string): string {
    const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const [day, month, year] = displayDate.trim().split(/\s+/);
    const monthNumber = months.indexOf(month) + 1;
    if (!monthNumber || !day || !year) {
      throw new Error(`Unexpected display date "${displayDate}"`);
    }
    return `${day.padStart(2, '0')}/${String(monthNumber).padStart(2, '0')}/${year}`;
  }
}
