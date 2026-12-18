import { expect, Page } from '@playwright/test';
import { actionRecord, IAction } from '@utils/interfaces/action.interface';
import { anyOf, waitForInteractive, waitForSpinner } from '@utils/common/locator.utils';
import { actionRetries, MEDIUM_TIMEOUT } from '../../../playwright.config';

export class ClickRadioButtonAction implements IAction {
  async execute(page: Page, action: string, params: actionRecord): Promise<void> {
    const idx = params.index !== undefined ? Number(params.index) : 0;
    const question = params.question as string;
    const option = params.option as string;
    const last = params?.nth as string
    const isAttendanceRow = Boolean(question) && await page.locator('[data-attendance-row]').count() > 0;

    // The overlay persists ~2.9s, longer than clickWithRetry's 2s per-click timeout.
    await waitForSpinner(page);

    const patterns = [
      ...(isAttendanceRow
        ? [() => this.radioPattern6(page, question, option, idx)]
        : []),
      () => this.radioPattern1(page, question, option, idx,last),
      () => this.radioPattern2(page, question, option, idx,last),
      () => this.radioPattern4(page, question, option, idx,last),
      () => this.radioPattern3(page, question, option, idx,last),
      () => this.radioPattern5(page, question, option, idx,last),
    ];

    // count() does not poll. Only the question-scoped patterns are waited on; pattern 3 ignores it.
    if (question) {
      await waitForInteractive(
        anyOf(
          this.radioPattern6(page, question, option, idx),
          this.radioPattern1(page, question, option, idx),
          this.radioPattern2(page, question, option, idx),
          this.radioPattern4(page, question, option, idx),
        ),
        MEDIUM_TIMEOUT,
      );
    } else {
      // Callers that pass only an option: pattern 3 is the sole available signal.
      await waitForInteractive(this.radioPattern3(page, question, option, idx));
    }

    const resolved: string[] = [];
    let foundButUncheckable = false;
    for (const [index, getLocator] of patterns.entries()) {
      const locator = getLocator().filter({ visible: true }).first();
      const count = await locator.count();
      resolved.push(`pattern${index + 1}=${count}`);
      if (count !== 1) {
        continue;
      }
      if (await this.clickWithRetry(locator)) {
        return;
      }
      foundButUncheckable = true;
    }
    const cause = foundButUncheckable
      ? `was found but could not be checked after ${actionRetries} attempts`
      : 'is not found';
    throw new Error(`The radio button with question: "${question}" and option: "${option}" ${cause} `
      + `(index ${idx}; matches per pattern: ${resolved.join(', ')})`);
  }

  /**
   * Returns false rather than throwing, so the caller can try its remaining patterns.
   */
  private async clickWithRetry(locator: any): Promise<boolean> {
    let attempt = 0;
    let radioIsChecked = false;

    do {
      attempt++;
      // Caught so a failed click costs one attempt, not the loop; the retry adds force:true.
      const clicked = await locator
        .click({ timeout: 2000, force: attempt > 1 })
        .then(() => true)
        .catch(() => false);
      if (!clicked) {
        continue;
      }
      radioIsChecked = await expect(locator)
        .toBeChecked({ timeout: 500 })
        .then(() => true)
        .catch(() => false);
    } while (!radioIsChecked && attempt < actionRetries);

    return radioIsChecked;
  }

  private radioPattern1(page: Page, question: string, option: string, idx: number, nth?: string) {
    const legend = page.locator(`legend:has-text("${question}")`);
    return (nth === 'last' ? legend.last() : legend.nth(idx))
      .locator('..')
      .getByRole('radio', { name: option as string, exact: true });
  }

  // Indexed: unindexed, this matches every party's radio and the count guard discards it.
  private radioPattern2(page: Page, question: string, option: string, idx: number, nth?: string) {
    return page.locator(`//span[text()="${question}"]/ancestor::fieldset[1]//child::label[text()="${option}"]/preceding-sibling::input[@type='radio']`)
      .nth(idx);
  }

  // Innermost matching fieldset only: `fieldset:has-text(q)` also matches every ANCESTOR.
  private radioPattern4(page: Page, question: string, option: string, idx: number, nth?: string) {
    const fieldset =  page.locator(`fieldset:has-text("${question}"):not(:has(fieldset:has-text("${question}")))`)
      .nth(idx)
      .locator('label', { hasText: option })
      .locator('input[type="radio"]');;
      return (nth === 'last' ? fieldset.last() : fieldset.nth(idx))
  }

  private radioPattern3(page: Page, question: string, option: string, idx: number,nth?: string) {
    return page.locator(`label >> text=${option}`);
  }

  private radioPattern5(page: Page, question: string, option: string, idx: number,nth?: string) {
    return page.getByLabel(option, { exact: true });
  }

  private radioPattern6(page: Page, question: string, option: string, idx: number,nth?: string) {
    const rows = page.locator('[data-attendance-row]')
    .filter({ has: page.getByText(question, { exact: true }) });
    return (nth === 'last' ? rows.last() : rows.nth(idx))
    .locator('.govuk-radios__item')
    .filter({ has: page.locator('label').getByText(option, { exact: true }) })
    .locator('input[type="radio"]');

  }
}

