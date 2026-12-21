import { Locator, Page } from '@playwright/test';
import { IAction, actionRecord } from '@utils/interfaces/action.interface';
import { SelectAction } from '@utils/actions/element-actions/select.action';
import { ClickButtonAction } from '@utils/actions/element-actions/clickButton.action';
import { caseSummary } from '@data/index.selector.enforcement';
import { pageHeading } from '@utils/common/locator.utils';
import { actionRetries, LONG_TIMEOUT, MEDIUM_TIMEOUT } from 'playwright.config';

type Outcome = 'launched' | 'error' | 'pending';

const POLL_INTERVAL = 250;

/**
 * Selects a next-step event, clicks Go, and confirms the event actually launched.
 *
 * Deliberately imports **no** controller. Each action family imports its own
 * (`@utils/controller`, `-enforcement`, `-genApps`, `-caseManagement`), so an action that
 * imported one could not be registered in the others' registries without a circular dependency.
 * Driving SelectAction and ClickButtonAction directly avoids that, so this can be registered
 * everywhere and the remaining unverified select-then-Go sites can adopt it.
 */
export class SelectEventAndGoAction implements IAction {
  private readonly select = new SelectAction();
  private readonly clickButton = new ClickButtonAction();

  async execute(page: Page, action: string, event: actionRecord): Promise<void> {
    const eventType = String(event.eventType);
    const nextPage = event.nextPage as string | undefined;
    // eventList and goButton let a caller name the labels for a session in another language (default: the selected language)
    const eventList = (event.eventList as string | undefined) ?? caseSummary.nextStepEventList;
    const goLabel = (event.goButton as string | undefined) ?? caseSummary.go;
    const goButton = page.getByRole('button', { name: goLabel, exact: true });
    // Not .alert-message: XUI's "Case … has been updated" success banner uses it too.
    const errorSummary = page.locator('.govuk-error-summary, .error-summary').filter({ visible: true }).first();
    const target = nextPage ? pageHeading(page, nextPage) : undefined;

    await this.select.execute(page, 'select', eventList, eventType);

    for (let attempt = 1; attempt <= actionRetries; attempt++) {
      // Only re-click while Go is still there: a slow launch has already left the case page.
      if (await goButton.isVisible()) {
        await this.clickButton.execute(page, 'clickButton', goLabel, '');
      }
      const timeout = attempt === 1 ? LONG_TIMEOUT : MEDIUM_TIMEOUT;
      const outcome = await this.waitForOutcome(page, goButton, errorSummary, target, timeout);
      if (outcome === 'launched') {
        return;
      }
      if (outcome === 'error') {
        throw new Error(`Event "${eventType}" was refused after Go: ${await this.errorText(errorSummary)}`);
      }
    }
    const heading = await pageHeading(page).innerText().catch(() => '<no heading>');
    throw new Error(`Event "${eventType}" never launched after ${actionRetries} attempts `
      + `— page shows "${heading}"${nextPage ? `, wanted "${nextPage}"` : ''}`);
  }

  /**
   * Launched means the case page's Go button has gone, or the target heading is already visible.
   * A heading detaching is not enough: the case page only has a "Summary" heading on the Summary
   * tab, so on any other tab there is nothing to detach. The target alone is not enough either:
   * callers' nextPage is not always the event page's h1 (Amend representative's details shows the
   * event name, not "Contact details").
   */
  private async waitForOutcome(
    page: Page,
    goButton: Locator,
    errorSummary: Locator,
    target: Locator | undefined,
    timeout: number,
  ): Promise<Outcome> {
    const deadline = Date.now() + timeout;
    do {
      if (await errorSummary.isVisible()) {
        return 'error';
      }
      const launched = (target && await target.isVisible()) || !(await goButton.isVisible());
      if (launched) {
        return 'launched';
      }
      await page.waitForTimeout(POLL_INTERVAL);
    } while (Date.now() < deadline);
    return 'pending';
  }

  private async errorText(errorSummary: Locator): Promise<string> {
    const text = await errorSummary.innerText().catch(() => '');
    return text.replace(/\s+/g, ' ').trim().slice(0, 300) || '<no error text>';
  }
}
