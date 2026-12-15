import { expect, Page, test } from '@playwright/test';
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

  private async enterBreathingSpaceAsCaseworkerInNewSession(page: Page): Promise<void> {
    const browser = page.context().browser();
    if (!browser) {
      throw new Error('enterBreathingSpaceAsCaseworkerInNewSession: no browser available to open a caseworker session.');
    }
   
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
    cyaStore.clearStore();
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.hearingCenterAdmin);
    await dismissCookieBanner(page, 'analytics');
    await performCaseManagementAction('navigateToSummaryPage');
    await performCaseManagementAction('getAddressInfo', { data: createCaseApiData.createCasePayload });

    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.enterBreathingSpaceEvent,
      shouldBeAvailable: true,
    });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: enterBreathingSpaceCaseworker.liftEvent,
      shouldBeAvailable: false,
    });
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
    await this.validateBreathingSpaceConfirmation(page);
    await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
    await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
    await this.validateBreathingSpaceSummaryDetails();
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: enterBreathingSpaceCaseworker.liftEvent,
      shouldBeAvailable: true,
    });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.enterBreathingSpaceEvent,
      shouldBeAvailable: false,
    });
  }
  private async validateBreathingSpaceConfirmation(page: Page): Promise<void> {
    const confirmationPanel = page.locator('.govuk-panel--confirmation, .govuk-panel').first();
    await expect(confirmationPanel).toContainText(enterBreathingSpacecheckYourAnswers.confirmationHeader);
    await expect(confirmationPanel).toContainText(caseInfo.fid);
    await expect(confirmationPanel).toContainText(addressInfo.buildingStreet);
    await expect(confirmationPanel).toContainText(addressInfo.townCity);
    await expect(confirmationPanel).toContainText(addressInfo.engOrWalPostcode);
  }
  private async validateBreathingSpaceSummaryDetails(): Promise<void> {
    const submitted = enterBreathingSpacecheckYourAnswers;
    const labels = enterBreathingSpaceCaseworker.summaryLabels;
    await performAction('clickTab', home.caseSummary);
    await performValidation('elementToBeVisible', enterBreathingSpaceCaseworker.breathingSpaceDetailsSection);
    await performValidation('formLabelValue', labels.referenceNumber, submitted.changeConfig.updatedReferenceNumber);
    await performValidation('formLabelValue', labels.startDate, this.toSummaryDate(submitted.happyPathConfig.startDateDisplay));
    await performValidation('formLabelValue', labels.type, submitted.happyPathConfig.typeDisplayText);
    await performValidation(
      'formLabelValue',
      labels.expectedEndDate,
      this.toSummaryDate(submitted.happyPathConfig.expectedEndDateDisplay)
    );
  }
  private toSummaryDate(displayDate: string): string {
    const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const [day, month, year] = displayDate.trim().split(/\s+/);
    const monthNumber = months.indexOf(month) + 1;
    if (!monthNumber || !day || !year) {
      throw new Error(`Unexpected display date "${displayDate}"`);
    }
    return `${day.padStart(2, '0')}/${String(monthNumber).padStart(2, '0')}/${year}`;
  }

  private async liftBreathingSpaceAsCaseworkerInNewSession(page: Page, data: actionRecord): Promise<void> {
    const browser = page.context().browser();
    if (!browser) {
      throw new Error('liftBreathingSpaceAsCaseworkerInNewSession: no browser available to open a caseworker session.');
    }
    // Direct Playwright: a separate signed-out context, so the shared LA login used by the spec is never signed out.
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
    await test.step('Given the caseworker is logged in and viewing the case', async () => {
      cyaStore.clearStore();
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', user.hearingCenterAdmin);
      await dismissCookieBanner(page, 'analytics');
      await performCaseManagementAction('navigateToSummaryPage');
    });

    await test.step('AC01: Lift breathing space is available in Next step', async () => {
      await this.validateLiftEventAvailability(true);
    });

    await test.step('AC02 - AC05: Lift breathing space screen shows case details and type, read-only', async () => {
      await this.openLiftBreathingSpace();
      await this.validateLiftBreathingSpacePage(page, enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText);
    });

    await test.step('AC07: Cancel returns to the case and nothing is saved', async () => {
      await performAction('clickButton', liftBreathingSpace.cancelLink);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await this.reloadCaseSummaryPage();
      await this.validateLiftEventAvailability(true);
      await this.validateBreathingSpaceSummaryDetails();
    });

    await test.step('AC06: Save and continue shows "Breathing space will be lifted"', async () => {
      await this.openLiftBreathingSpace();
      cyaStore.clearStore();
      await performAction('clickButton', liftBreathingSpace.saveAndContinueButton);
      await this.validateLiftBreathingSpaceConfirmation(data);
    });

    await test.step('Then the case is no longer in breathing space', async () => {
      await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
      await this.reloadCaseSummaryPage();
      await this.validateLiftEventAvailability(false);
      await this.validateBreathingSpaceSummaryRemoved();
    });

    await test.step('AC04: Lift breathing space screen shows "Mental Health Crisis Moratorium"', async () => {
      await this.enterBreathingSpaceForLift(
        liftBreathingSpace.mentalHealthCrisisMoratoriumReferenceInput,
        'mentalHealthCrisisMoratorium'
      );
      await this.validateLiftEventAvailability(true);
      await this.openLiftBreathingSpace();
      await this.validateLiftBreathingSpacePage(page, enterBreathingSpace.mentalHealthRadioOption);
      await performAction('clickButton', liftBreathingSpace.saveAndContinueButton);
      await performValidation('text', { elementType: 'inlineText', text: liftBreathingSpaceConfirm.panelTitle });
      await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
      await this.reloadCaseSummaryPage();
      await this.validateLiftEventAvailability(false);
    });

    await test.step('AC04: Lift breathing space screen shows "Not provided" when no type was recorded', async () => {
      await this.enterBreathingSpaceForLift(liftBreathingSpace.notProvidedReferenceInput);
      await this.validateLiftEventAvailability(true);
      await this.openLiftBreathingSpace();
      await this.validateLiftBreathingSpacePage(page, liftBreathingSpace.notProvidedTypeDynamic);
      await performAction('clickButton', liftBreathingSpace.cancelLink);
      await performValidation('mainHeader', caseSummary.mainHeader);
    });
  }

  private async validateLiftEventAvailability(inBreathingSpace: boolean): Promise<void> {
    const offered = inBreathingSpace ? enterBreathingSpaceCaseworker.liftEvent : caseSummary.enterBreathingSpaceEvent;
    const notOffered = inBreathingSpace ? caseSummary.enterBreathingSpaceEvent : enterBreathingSpaceCaseworker.liftEvent;
    await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: offered, shouldBeAvailable: true });
    await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: notOffered, shouldBeAvailable: false });
  }

  private async enterBreathingSpaceForLift(referenceNumber: string, type?: string): Promise<void> {
    cyaStore.clearStore();
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enterBreathingSpaceEvent,
      nextPage: enterBreathingSpace.mainHeader,
    });
    // Same field order as the HDPI-6354 happy path (date, type, then reference): the reference is filled last so the
    // date field has lost focus before Continue, otherwise the first Continue click is used up by the date blur.
    await performCaseManagementAction(
      'inputDate',
      enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
      liftBreathingSpace.breathingSpaceStartDateInput
    );
    if (type) {
      await performCaseManagementAction('selectBreathingSpaceType', { type });
    }
    await performCaseManagementAction('inputText', enterBreathingSpace.referenceNumberTextLabel, referenceNumber);
    await performCaseManagementAction('clickButton', enterBreathingSpace.continueButton);
    await performCaseManagementAction('submitCheckYourAnswers');
    await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
    cyaStore.clearStore();
    await this.reloadCaseSummaryPage();
  }

  private async openLiftBreathingSpace(): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: enterBreathingSpaceCaseworker.liftEvent,
      nextPage: liftBreathingSpace.mainHeader,
    });
  }

  private async reloadCaseSummaryPage(): Promise<void> {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction(
      'navigateToUrl',
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
    );
    await performValidation('mainHeader', caseSummary.mainHeader);
  }

  private async validateLiftBreathingSpacePage(page: Page, typeDisplay: string): Promise<void> {
    await performValidation('mainHeader', liftBreathingSpace.mainHeader);
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.caseNumberLabelDynamic}${caseInfo.fid}`,
    });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.propertyAddressLabelDynamic}${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`,
    });
    await performValidation('text', { elementType: 'subHeader', text: liftBreathingSpace.whichTypeOfBreathingSpaceQuestion });
    await performValidation('text', { elementType: 'paragraph', text: typeDisplay });
    await performValidation('elementNotToBeVisible', liftBreathingSpace.typeOfBreathingSpaceHiddenLabel);

    // Direct Playwright: no shared validation counts form controls; AC03/AC04 need the screen to have none (read-only).
    const main = page.locator('main');
    for (const role of ['textbox', 'radio', 'checkbox', 'combobox'] as const) {
      await expect(main.getByRole(role)).toHaveCount(0);
    }
    // Direct Playwright: no shared validation checks a disabled button. AC05 interim (TODO HDPI-6345): the AC says
    // Previous must not be displayed; the app shows it disabled (standard ExUI first page) until the BA confirms.
    await expect(main.getByRole('button', { name: liftBreathingSpace.previousButton, exact: true })).toBeDisabled();
  }

  private async validateLiftBreathingSpaceConfirmation(data: actionRecord): Promise<void> {
    const defendants = (data.defendants as string[]) ?? [];
    const defendantNames = defendants.length > 2
      ? `${defendants[0]}, ${defendants[1]}${liftBreathingSpaceConfirm.andOthersDynamic}`
      : defendants.join(', ');
    const panelAddress = [addressInfo.buildingStreet, addressInfo.addressLine2, addressInfo.townCity, addressInfo.engOrWalPostcode]
      .filter((part) => part && String(part).trim())
      .join(', ');
    await performValidation('text', { elementType: 'inlineText', text: liftBreathingSpaceConfirm.panelTitle });
    await performValidation('text', {
      elementType: 'inlineText',
      text: `${liftBreathingSpaceConfirm.caseNumberPrefixDynamic}${caseInfo.fid}`,
    });
    await performValidation('text', { elementType: 'inlineText', text: panelAddress });
    await performValidation('text', {
      elementType: 'inlineText',
      text: `${String(data.claimantName)}${liftBreathingSpaceConfirm.partiesJoinerDynamic}${defendantNames}`,
    });
    await performValidation('text', { elementType: 'subHeader', text: liftBreathingSpaceConfirm.whatHappensNextHeader });
    await performValidation('text', { elementType: 'paragraph', text: liftBreathingSpaceConfirm.whatHappensNextParagraph });
  }

  private async validateBreathingSpaceSummaryRemoved(): Promise<void> {
    await performAction('clickTab', home.caseSummary);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performValidation('elementNotToBeVisible', '', [
      enterBreathingSpaceCaseworker.breathingSpaceDetailsSection,
      enterBreathingSpaceCaseworker.summaryLabels.expectedEndDate,
    ]);
  }
}
