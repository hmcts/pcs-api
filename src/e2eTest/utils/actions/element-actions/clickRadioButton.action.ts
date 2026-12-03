import { expect, Page } from '@playwright/test';
import { actionRecord, IAction } from '@utils/interfaces/action.interface';
import { anyOf, waitForInteractive } from '@utils/common/locator.utils';
import { actionRetries } from '../../../playwright.config';

export class ClickRadioButtonAction implements IAction {
  async execute(page: Page, action: string, params: actionRecord): Promise<void> {
    const idx = params.index !== undefined ? Number(params.index) : 0;
    const question = params.question as string;
    const option = params.option as string;
    const last = params?.nth as string
    const isAttendanceRow = Boolean(question) && await page.locator('[data-attendance-row]').count() > 0;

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

    // count() below never retries, so wait for a settled DOM first. Only the
    // question-scoped patterns are waited on: pattern 3 ignores `question`, so it would
    // be satisfied by the previous page's Yes/No labels.
    if (question) {
      await waitForInteractive(
        anyOf(
          this.radioPattern6(page, question, option, idx),
          this.radioPattern1(page, question, option, idx),
          this.radioPattern2(page, question, option, idx),
          this.radioPattern4(page, question, option, idx),
        ),
      );
    } else {
      // Callers that pass only an option: pattern 3 is the sole available signal.
      await waitForInteractive(this.radioPattern3(page, question, option, idx));
    }

    for (const getLocator of patterns) {
      const locator = getLocator();
      if (await this.clickWithRetry(locator.filter({ visible: true }).first())) {
        return;
      }
    }
    throw new Error(`The radio button with question: "${question}" and option: "${option}" is not found`);
  }

  private async clickWithRetry(locator: any): Promise<boolean> {
    if ((await locator.count()) !== 1) {
      return false;
    }

    let attempt = 0;
    let radioIsChecked = false;

    do {
      attempt++;
      await locator.click({ timeout: 2000, force: attempt > 1 });
      await new Promise(resolve => setTimeout(resolve, 500));
      radioIsChecked = await locator.isChecked();
    } while (!radioIsChecked && attempt < actionRetries);
    expect(radioIsChecked, radioIsChecked
      ? `Radio was checked after ${attempt} ${attempt === 1 ? "attempt" : "attempts"}`
      : `Radio was not checked after ${actionRetries} attempts`).toBe(true);
    return radioIsChecked;
  }

  private radioPattern1(page: Page, question: string, option: string, idx: number, nth?: string) {
    const legend = page.locator(`legend:has-text("${question}")`);
    return (nth === 'last' ? legend.last() : legend.nth(idx))
      .locator('..')
      .getByRole('radio', { name: option as string, exact: true });
  }

  private radioPattern2(page: Page, question: string, option: string, idx: number,nth?: string) {
    return page.locator(`//span[text()="${question}"]/ancestor::fieldset[1]//child::label[text()="${option}"]/preceding-sibling::input[@type='radio']`);
  }

  private radioPattern4(page: Page, question: string, option: string, idx: number, nth?: string) {
    const fieldset = page.locator(`fieldset:has-text("${question}")`);

    return (nth === 'last' ? fieldset.last() : fieldset.nth(idx))
      .locator('label', { hasText: option })
      .locator('input[type="radio"]');;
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

