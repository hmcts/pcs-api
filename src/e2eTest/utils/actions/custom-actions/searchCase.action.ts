import { expect, Page } from '@playwright/test';
import { performAction } from '../../controller';
import { actionData, actionRecord, IAction } from '@utils/interfaces';
import { caseList, home } from '@data/page-data';
import { waitForPageRedirectionTimeout } from 'playwright.config';
import {caseInfo} from "@utils/actions/custom-actions/createCaseAPI.action";

export class SearchCaseAction implements IAction {
  async execute(page: Page, action: string, fieldName: string | actionRecord, caseData: string): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['searchCaseFromFindCase', () => this.searchCaseFromFindCase(page, fieldName)],
      ['searchCase', () => this.searchCase(page, fieldName)],
      ['filterCaseFromCaseList', () => this.filterCaseFromCaseList(page, fieldName)]
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  async searchCaseFromFindCase(page: Page, caseNumber: actionData): Promise<void> {
    await performAction('clickButton', home.findCaseTab);
    await performAction('select', caseList.jurisdictionLabel, caseList.possessionsJurisdiction);
    await performAction('select', caseList.caseTypeLabel, caseList.caseType.civilPossessions);
    await performAction('inputText', caseList.caseNumberLabel, caseNumber);
    await performAction('clickButton', caseList.apply);
    await performAction('clickButton', caseNumber);
  }

  private async filterCaseFromCaseList(page: Page, caseState: actionData) {
    await performAction('clickButton', home.caseListTab)
    await performAction('select', caseList.jurisdictionLabel, caseList.possessionsJurisdiction);
    await performAction('select', caseList.caseTypeLabel, caseList.caseType.civilPossessions);
    await this.selectCaseState(page, String(caseState));
    await performAction('clickButton', caseList.apply);
    await page.waitForTimeout(waitForPageRedirectionTimeout);
  }

  /** The case list State filter is a button that opens a panel of checkboxes, not a <select>. */
  private async selectCaseState(page: Page, caseState: string): Promise<void> {
    const trigger = page.locator('#wb-case-state');
    const options = page.locator('#wb-case-state-options');
    // It stays disabled until the case type's states have loaded.
    await expect(trigger).toBeEnabled();
    const unselectAll = page.locator('#wb-case-state-unselect-all');
    if (await unselectAll.isEnabled()) {
      await unselectAll.click();
    }
    if (!(await options.isVisible())) {
      await trigger.click();
    }
    if (caseState !== caseList.stateAny) {
      await options.getByRole('checkbox', { name: caseState, exact: true }).check();
    }
    await expect(trigger).toContainText(caseState);
    await page.keyboard.press('Escape');
  }

  async searchCase(page: Page, caseNumber: actionData): Promise<void> {
    await performAction('inputText', home.caseReferenceSearchLabel, caseNumber);
    await page.getByText(home.findButton, {exact: true}).click();
  }
}
