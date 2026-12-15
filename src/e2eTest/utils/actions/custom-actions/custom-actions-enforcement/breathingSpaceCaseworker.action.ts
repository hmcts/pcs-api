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
    await this.validateLiftEventAvailability(true);
    await this.openLiftBreathingSpace();
    await this.validateLiftBreathingSpacePage(page, enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText);
    await performAction('clickButton', liftBreathingSpace.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await this.reloadCaseSummaryPage();
    await this.validateLiftEventAvailability(true);
    await this.validateBreathingSpaceSummaryDetails();
    await this.openLiftBreathingSpace();
    cyaStore.clearStore();
    await performAction('clickButton', liftBreathingSpace.saveAndContinueButton);
    await this.validateLiftBreathingSpaceConfirmation(page, data);
    await performAction('clickButton', liftBreathingSpaceConfirm.closeAndReturnToCaseDetailsButton);
    await this.reloadCaseSummaryPage();
    await this.validateLiftEventAvailability(false);
    await this.validateBreathingSpaceSummaryRemoved();
  }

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

  private async reloadCaseSummaryPage(): Promise<void> {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction(
      'navigateToUrl',
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
    );
    await performValidation('mainHeader', caseSummary.mainHeader);
  }

  private async validateLiftBreathingSpacePage(page: Page, typeDisplay: string): Promise<void> 
    await expect(page).toHaveURL(liftBreathingSpace.liftPageUrlHidden);
    await performValidation('mainHeader', liftBreathingSpace.mainHeader);
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.caseNumberLabel}${caseInfo.fid}`,
    });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${liftBreathingSpace.propertyAddressLabel}${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`,
    });
    await performValidation('text', { elementType: 'subHeader', text: liftBreathingSpace.whichTypeOfBreathingSpaceQuestion });
    await performValidation('text', { elementType: 'paragraph', text: typeDisplay });
    await performValidation('elementNotToBeVisible', liftBreathingSpace.typeOfBreathingSpaceHiddenLabel);
    const main = page.locator('main');
    for (const role of ['textbox', 'radio', 'checkbox', 'combobox'] as const) {
      await expect(main.getByRole(role), `Lift breathing space screen should have no editable ${role}`).toHaveCount(0);
    }

    const previous = main.getByRole('button', { name: liftBreathingSpace.previousButton, exact: true });
    await expect(previous).toBeVisible();
    await expect(previous).toBeDisabled();

    await expect(main.getByRole('button', { name: liftBreathingSpace.saveAndContinueButton, exact: true })).toBeVisible();
    await expect(main.getByRole('button', { name: liftBreathingSpace.cancelLink, exact: true })).toBeVisible();
  }
  private async validateLiftBreathingSpaceConfirmation(page: Page, data: actionRecord): Promise<void> {
    await expect(page).toHaveURL(liftBreathingSpaceConfirm.confirmPageUrlHidden);
    const panel = page.locator('.govuk-panel--confirmation').first();
    await expect(panel).toContainText(liftBreathingSpaceConfirm.panelTitle);
    await expect(panel).toContainText(`${liftBreathingSpaceConfirm.caseNumberPrefix}${caseInfo.fid}`);
    const panelAddress = [addressInfo.buildingStreet, addressInfo.addressLine2, addressInfo.townCity, addressInfo.engOrWalPostcode]
      .filter((part) => part && String(part).trim())
      .join(', ');
    await expect(panel).toContainText(panelAddress);
    await expect(panel).toContainText(
      `${String(data.claimantName)}${liftBreathingSpaceConfirm.partiesJoiner}${String(data.firstDefendant)}`
    );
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
