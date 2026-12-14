import { expect, Page } from '@playwright/test';
import { createCaseApiData } from '@data/api-data';
import { home, user } from '@data/page-data';
import { caseSummary } from '@data/index.selector.enforcement';
import {
  enterBreathingSpace,
  enterBreathingSpacecheckYourAnswers,
} from '@data/page-data-figma/page-data-caseManagement-figma';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import { liftBreathingSpace } from '@data/page-data-figma/page-data-enforcement-figma/liftBreathingSpace.page.data';
import { liftBreathingSpaceConfirm } from '@data/page-data-figma/page-data-enforcement-figma/liftBreathingSpaceConfirm.page.data';
import { getCaseTypeId } from '@utils/common/caseType.utils';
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
      ['liftBreathingSpaceAsCaseworkerInNewSession', () => this.liftBreathingSpaceAsCaseworkerInNewSession(page, _fieldName as actionRecord)],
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

    // Login and case navigation: existing framework actions (same caseworker as the caseManagement breathing space spec).
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');
    // The reused caseManagement checks read the property address stored by getAddressInfo
    // (the caseManagement breathing space spec calls it in its beforeEach).
    await performCaseManagementAction('getAddressInfo', { data: createCaseApiData.createCasePayload });

    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.enterBreathingSpaceEvent,
      shouldBeAvailable: true,
    });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: enterBreathingSpaceCaseworker.liftEvent,
      shouldBeAvailable: false,
    });

    // Enter breathing space form, check your answers, Previous and submit: existing caseManagement actions.
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enterBreathingSpaceEvent,
      nextPage: enterBreathingSpace.mainHeader,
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
    await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
    await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);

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

  // ---------- HDPI-6345: Lift breathing space (continues the Enter breathing space flow above) ----------

  /**
   * Runs the caseworker Lift breathing space journey in a separate, signed-out browser context (same pattern as
   * enterBreathingSpaceAsCaseworkerInNewSession), so the shared LA storageState used by the calling spec is never
   * signed out. Expects the case to be in breathing space already (enterBreathingSpaceAsCaseworkerInNewSession).
   */
  private async liftBreathingSpaceAsCaseworkerInNewSession(page: Page, data: actionRecord): Promise<void> {
    const browser = page.context().browser();
    if (!browser) {
      throw new Error('liftBreathingSpaceAsCaseworkerInNewSession: no browser available to open a caseworker session.');
    }
    const caseworkerContext = await browser.newContext({
      viewport: page.viewportSize(),
      storageState: { cookies: [], origins: [] },
    });
    const caseworkerPage = await caseworkerContext.newPage();
    this.switchExecutors(caseworkerPage);
    try {
      await this.liftBreathingSpaceAsCaseworker(caseworkerPage, data);
    } finally {
      await caseworkerContext.close();
      this.switchExecutors(page);
    }
  }

  private async liftBreathingSpaceAsCaseworker(page: Page, data: actionRecord): Promise<void> {
    cyaStore.clearStore();
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');

    // AC01: Lift breathing space is offered while the case is in breathing space
    await this.validateLiftEventAvailability(true);

    // AC02 - AC05: Lift breathing space screen (type entered by the Enter breathing space flow)
    await this.openLiftBreathingSpace();
    await this.validateLiftBreathingSpacePage(page, enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText);

    // AC07: Cancel returns to the case, nothing is saved, the case is still in breathing space
    await performAction('clickButton', liftBreathingSpace.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await this.reloadCaseSummaryPage();
    await this.validateLiftEventAvailability(true);
    await this.validateBreathingSpaceSummaryDetails();

    // AC06: Save and continue lifts breathing space and shows "Breathing space will be lifted"
    await this.openLiftBreathingSpace();
    cyaStore.clearStore();
    await performAction('clickButton', liftBreathingSpace.saveAndContinueButton);
    await this.validateLiftBreathingSpaceConfirmation(page, data);

    // Extra (HDPI-6347 behaviour): after closing, the case is no longer in breathing space
    await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
    await this.reloadCaseSummaryPage();
    await this.validateLiftEventAvailability(false);
    await this.validateBreathingSpaceSummaryRemoved();
  }

  /**
   * In breathing space: Lift is offered and Enter is not; otherwise the reverse.
   * The event that is offered is checked first, so the Next step list has loaded before checking the other is absent.
   */
  private async validateLiftEventAvailability(inBreathingSpace: boolean): Promise<void> {
    const offered = inBreathingSpace ? enterBreathingSpaceCaseworker.liftEvent : caseSummary.enterBreathingSpaceEvent;
    const notOffered = inBreathingSpace ? caseSummary.enterBreathingSpaceEvent : enterBreathingSpaceCaseworker.liftEvent;
    await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: offered, shouldBeAvailable: true });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: notOffered, shouldBeAvailable: false });
  }

  private async openLiftBreathingSpace(): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: enterBreathingSpaceCaseworker.liftEvent,
      nextPage: liftBreathingSpace.mainHeader,
    });
  }

  /**
   * Full reload of the case Summary. A same-page #tab navigation does not fetch the case again, so the
   * case list is loaded first, then the case.
   */
  private async reloadCaseSummaryPage(): Promise<void> {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction(
      'navigateToUrl',
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
    );
    await performValidation('mainHeader', caseSummary.mainHeader);
  }

  /** AC02 - AC05: the Lift breathing space screen. */
  private async validateLiftBreathingSpacePage(page: Page, typeDisplay: string): Promise<void> {
    // AC02: the Lift breathing space screen is open
    await expect(page).toHaveURL(liftBreathingSpace.liftPageUrlHidden);
    await performValidation('mainHeader', liftBreathingSpace.mainHeader);

    // AC03: case number and property address from the case data
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.caseNumberLabel}${caseInfo.fid}`,
    });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.propertyAddressLabel}${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`,
    });

    // AC04: breathing space type from the case data; the never-shown CCD field label stays hidden
    await performValidation('text', { elementType: 'subHeader', text: liftBreathingSpace.whichTypeOfBreathingSpaceQuestion });
    await performValidation('text', { elementType: 'paragraph', text: typeDisplay });
    await performValidation('elementNotToBeVisible', liftBreathingSpace.typeOfBreathingSpaceHiddenLabel);

    // AC03 / AC04: nothing on the screen can be edited. Scoped to <main> so the XUI header search box is excluded.
    const main = page.locator('main');
    for (const role of ['textbox', 'radio', 'checkbox', 'combobox'] as const) {
      await expect(main.getByRole(role), `Lift breathing space screen should have no editable ${role}`).toHaveCount(0);
    }

    // AC05: TODO HDPI-6345 AC05 - the AC says Previous must not be displayed; the app shows it disabled
    // (standard ExUI first page). Interim assertion until the BA confirms hidden vs disabled.
    const previous = main.getByRole('button', { name: liftBreathingSpace.previousButton, exact: true });
    await expect(previous).toBeVisible();
    await expect(previous).toBeDisabled();

    await expect(main.getByRole('button', { name: liftBreathingSpace.saveAndContinueButton, exact: true })).toBeVisible();
    // ExUI renders Cancel as a button styled as a link.
    await expect(main.getByRole('button', { name: liftBreathingSpace.cancelLink, exact: true })).toBeVisible();
  }

  /** AC06: the confirmation screen after Save and continue. */
  private async validateLiftBreathingSpaceConfirmation(page: Page, data: actionRecord): Promise<void> {
    await expect(page).toHaveURL(liftBreathingSpaceConfirm.confirmPageUrlHidden);
    const panel = page.locator('.govuk-panel--confirmation').first();
    await expect(panel).toContainText(liftBreathingSpaceConfirm.panelTitle);
    await expect(panel).toContainText(`${liftBreathingSpaceConfirm.caseNumberPrefix}${caseInfo.fid}`);
    // The confirmation panel uses the medium address format, which includes address line 2 when present
    // (the Lift screen header uses the short format without it).
    const panelAddress = [addressInfo.buildingStreet, addressInfo.addressLine2, addressInfo.townCity, addressInfo.engOrWalPostcode]
      .filter((part) => part && String(part).trim())
      .join(', ');
    await expect(panel).toContainText(panelAddress);
    // Extra (HDPI-6347 content): "<claimant> vs <first defendant>..."
    await expect(panel).toContainText(
      `${String(data.claimantName)}${liftBreathingSpaceConfirm.partiesJoiner}${String(data.firstDefendant)}`
    );
    await performValidation('text', { elementType: 'subHeader', text: liftBreathingSpaceConfirm.whatHappensNextHeader });
    await performValidation('text', { elementType: 'paragraph', text: liftBreathingSpaceConfirm.whatHappensNextParagraph });
  }

  /** After the lift, the Summary tab no longer shows breathing space details. */
  private async validateBreathingSpaceSummaryRemoved(): Promise<void> {
    await performAction('clickTab', home.caseSummary);
    await performValidation('mainHeader', caseSummary.mainHeader);
    // Only labels unique to the breathing space section are checked ("Type", "Start date" and
    // "Reference number" can appear in other Summary sections).
    await performValidation('elementNotToBeVisible', '', [
      enterBreathingSpaceCaseworker.breathingSpaceDetailsSection,
      enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
    ]);
  }
}
