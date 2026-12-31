import { expect, Page } from '@playwright/test';
import { performAction } from '../../controller';
import { actionData, actionRecord, IAction } from '@utils/interfaces';
import { caseList, home } from '@data/page-data';
import { LONG_TIMEOUT, SHORT_TIMEOUT, waitForPageRedirectionTimeout } from 'playwright.config';
import {caseInfo} from "@utils/actions/custom-actions/createCaseAPI.action";
import { getCurrentShortDate } from '@utils/common/string.utils';
import { casePageLabels, caseTabLabel } from '@utils/common/language.utils';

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
    const { caseList, home } = await casePageLabels(page);
    await performAction('clickButton', home.caseListTab)
    await performAction('select', caseList.jurisdictionLabel, caseList.possessionsJurisdiction);
    await performAction('select', caseList.caseTypeLabel, caseList.caseType.civilPossessions);
    await this.selectCaseState(page, String(caseState));
    // The list shows only the first 10,000 cases, oldest first, so limit it to today's to reach a new case.
    await page
      .getByRole('textbox', { name: caseList.lastModifiedDateFromLabel, exact: true })
      .fill(getCurrentShortDate());
    await performAction('clickButton', caseList.apply);
    await page.waitForTimeout(waitForPageRedirectionTimeout);
  }

  /** State is a multi-select: a button that opens a panel of checkboxes. Accepts a state label or state id. */
  private async selectCaseState(page: Page, caseState: string): Promise<void> {
    const { caseList } = await casePageLabels(page);
    const trigger = page.getByRole('button', { name: caseList.stateLabel, exact: true });
    const panel = page.getByRole('group', { name: 'State options' });
    const option = panel
      .getByRole('checkbox', { name: caseState, exact: true })
      // In Welsh the options load in English and are translated a moment later.
      .or(panel.getByRole('checkbox', { name: await caseTabLabel(page, caseState), exact: true }))
      .or(panel.locator(`[id="wb-case-state-${caseState}"]`));

    // The options reload after the case type changes, which can close the panel or clear the choice.
    await expect(async () => {
      if ((await trigger.getAttribute('aria-expanded')) !== 'true') {
        await trigger.click({ timeout: SHORT_TIMEOUT });
      }
      await option.check({ timeout: SHORT_TIMEOUT });
      await trigger.click({ timeout: SHORT_TIMEOUT });
      await expect(panel).toBeHidden({ timeout: SHORT_TIMEOUT });
      await expect(trigger).not.toHaveText(caseList.stateAny, { timeout: SHORT_TIMEOUT });
    }).toPass({ timeout: LONG_TIMEOUT });
  }

  async searchCase(page: Page, caseNumber: actionData): Promise<void> {
    await performAction('inputText', home.caseReferenceSearchLabel, caseNumber);
    await page.getByText(home.findButton, {exact: true}).click();
  }
}
