import { expect, Locator, Page, test } from '@playwright/test';
import { AxeUtils } from '@hmcts/playwright-common';

import { IAction, actionData, actionRecord } from '@utils/interfaces';
import { waitForSpinner } from '@utils/common/locator.utils';
import { axe_Exclusions } from '@config/axe_exclusions.config';
import { LONG_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';
import {
  confirmOrderReviewTask,
  makeAnOrder,
  orderReferredToJudge,
  orderSentForReview,
  recordAndIssue,
  reviewTheOrder,
} from '@data/page-data-figma/page-data-caseManagement-figma';

/** How long Work Allocation can take to create the caseworker's task after the judge sends the order. */
const TASK_CREATION_TIMEOUT = 5 * 60 * 1000;

/**
 * A judge's order sent to a caseworker for review, and the caseworker's review of it (HDPI-8399).
 * The make order and review pages are pcs-frontend pages that XUI hands over to, so these actions use Playwright
 * directly against the frontend's markup rather than the CCD event page actions.
 */
export class OrderReviewAction implements IAction {
  async execute(page: Page, action: string, fieldName?: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['judgeSendsFreeFormOrderForReview', () => this.judgeSendsFreeFormOrderForReview(page, fieldName as actionRecord)],
      ['openOrderReviewTask', () => this.openOrderReviewTask(page)],
      ['validateReviewCaseDetails', () => this.validateReviewCaseDetails(page, fieldName as actionRecord)],
      ['validateJudgesOrderAndWarnings', () => this.validateJudgesOrderAndWarnings(page, fieldName as actionRecord)],
      ['editOrderWording', () => this.editOrderWording(page, fieldName as actionRecord)],
      ['restoreJudgesWording', () => this.restoreJudgesWording(page, fieldName as actionRecord)],
      ['continueToRecordAndIssue', () => this.continueToRecordAndIssue(page)],
      ['returnOrderToJudge', () => this.returnOrderToJudge(page, fieldName as actionRecord)],
      ['validateOrderReferredToJudge', () => this.validateOrderReferredToJudge(page)],
      ['validateReturnToJudgeErrors', () => this.validateReturnToJudgeErrors(page)],
      ['cancelOrderReview', () => this.cancelOrderReview(page)],
      ['validateOrderReviewTaskStillOpen', () => this.validateOrderReviewTaskStillOpen(page)],
      ['auditReviewPageAccessibility', () => this.auditReviewPageAccessibility(page)],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) {
      throw new Error(`No action found for '${action}'`);
    }
    await actionToPerform();
  }

  /**
   * From the judge's "Make an order" page: a free form order with a message for court staff and a paragraph the
   * judge wrote after "IT IS ORDERED THAT:", sent to a caseworker for review.
   */
  private async judgeSendsFreeFormOrderForReview(page: Page, order: actionRecord): Promise<void> {
    await expect(page.getByRole('heading', { level: 1, name: makeAnOrder.mainHeader })).toBeVisible({
      timeout: VERY_LONG_TIMEOUT,
    });
    await page.locator('a.govuk-tabs__tab', { hasText: makeAnOrder.freeFormTab }).click();
    await page.getByRole('checkbox', { name: makeAnOrder.staffMessageCheckbox, exact: true }).check();
    await page.getByLabel(makeAnOrder.messageForCourtStaffLabel, { exact: true }).fill(order.staffMessage as string);
    // Last, as a change to the form's answers regenerates the order document.
    await this.writeAfterOrderedThat(page, order.addedWording as string);
    await page.getByRole('button', { name: makeAnOrder.sendOrderForReviewButton, exact: true }).click();
    await expect(page.getByRole('heading', { level: 1, name: orderSentForReview.mainHeader })).toBeVisible({
      timeout: VERY_LONG_TIMEOUT,
    });
  }

  /**
   * Adds a paragraph after "IT IS ORDERED THAT:" in the document the make order page submits, as the judge writing
   * in the order preview does. pcs-frontend's behaviour tests edit the order the same way
   * (src/test/behaviour/harness.ts, writeInPreview); the page sends whatever the field holds when the form submits.
   */
  private async writeAfterOrderedThat(page: Page, text: string): Promise<void> {
    await page.locator('#order-document').evaluate((field: HTMLTextAreaElement, paragraph: string) => {
      const snapshot = JSON.parse(field.value);
      const content: { attrs?: { id?: string | null } }[] = snapshot.current.content;
      const orderedThat = content.findIndex(node => node.attrs?.id === 'paragraph:ordered-that');
      if (orderedThat === -1) {
        throw new Error('The order preview has no "IT IS ORDERED THAT:"');
      }
      content.splice(orderedThat + 1, 0, {
        type: 'paragraph',
        attrs: { id: null },
        content: [{ type: 'text', text: paragraph }],
      } as { attrs: { id: null } });
      field.value = JSON.stringify(snapshot);
    }, text);
  }

  /**
   * Opens the caseworker's "Confirm order review" task from the case's Tasks tab. Work Allocation creates the task
   * a short while after the judge sends the order, so the tab is reloaded until it appears.
   */
  private async openOrderReviewTask(page: Page): Promise<void> {
    const reviewLink = page.getByRole('link', { name: confirmOrderReviewTask.reviewOrderLink });
    await expect(async () => {
      await page.reload();
      await waitForSpinner(page);
      await page.getByRole('tab', { name: confirmOrderReviewTask.tasksTab, exact: true }).click();
      await expect(reviewLink.first()).toBeVisible({ timeout: SHORT_TIMEOUT * 2 });
    }).toPass({ timeout: TASK_CREATION_TIMEOUT, intervals: [10_000] });

    const assignToMe = page.getByRole('link', { name: confirmOrderReviewTask.assignToMeLink, exact: true });
    if (await assignToMe.first().isVisible()) {
      await assignToMe.first().click();
      await waitForSpinner(page);
      await page.getByRole('tab', { name: confirmOrderReviewTask.tasksTab, exact: true }).click();
    }

    // Open the review in this tab, so the test keeps driving the same page.
    await reviewLink.first().evaluate(link => link.removeAttribute('target'));
    await reviewLink.first().click();
    await page.waitForURL(/\/confirm-order-review\/review/, { timeout: VERY_LONG_TIMEOUT });
    await expect(page.getByRole('heading', { level: 1, name: reviewTheOrder.mainHeader })).toBeVisible();
  }

  /** The case number, then the property address, then the claimant vs defendant, none of which can be changed. */
  private async validateReviewCaseDetails(page: Page, expected: actionRecord): Promise<void> {
    const header = page.locator('#confirm-order-review-form');
    await expect(header.locator('.govuk-caption-m')).toHaveText(reviewTheOrder.captionText);

    const details = header.locator('.pcs-review-header__case > span');
    await expect(details).toHaveCount(3);
    await expect(details.nth(0)).toHaveText(`${reviewTheOrder.caseReferenceLabel} ${expected.caseReference}`, {
      useInnerText: true,
    });
    await expect(details.nth(1)).toContainText(expected.addressLine1 as string);
    await expect(details.nth(1)).toContainText(expected.postcode as string);
    await expect(details.nth(2)).toContainText(reviewTheOrder.caseNameSeparator);

    await expect(header.locator('input, textarea, select, [contenteditable="true"]')).toHaveCount(0);
  }

  /** The judge's order in the editor, the custom order warning, what the judge changed and their message to staff. */
  private async validateJudgesOrderAndWarnings(page: Page, order: actionRecord): Promise<void> {
    await expect(page.locator('#free-form-warning')).toContainText(reviewTheOrder.freeFormWarningText);

    const edits = page.locator('#judge-edits');
    await expect(edits).toContainText(reviewTheOrder.judgeEditsBannerTitle);
    await expect(edits).toContainText(reviewTheOrder.judgeAddedWordingText);

    const message = page.locator('#judge-message');
    await expect(message).toContainText(reviewTheOrder.messageFromTheJudgeHeader);
    await expect(message).toContainText(order.staffMessage as string);

    // Docweave marks the clause the judge added as its editor shows it.
    await expect(page.getByRole('heading', { name: reviewTheOrder.orderToIssueHeader })).toBeVisible();
    await expect(this.editor(page).locator('.docweave-clause--inserted')).toContainText(order.addedWording as string);
  }

  /** Types at the end of the judge's added paragraph, as a caseworker correcting the wording before issue. */
  private async editOrderWording(page: Page, edit: actionRecord): Promise<void> {
    const paragraph = this.editor(page).getByText(edit.paragraph as string);
    await paragraph.click();
    await page.keyboard.press('End');
    await page.keyboard.type(edit.text as string);
    await expect(this.editor(page)).toContainText(`${edit.paragraph}${edit.text}`);
  }

  private async restoreJudgesWording(page: Page, wording: actionRecord): Promise<void> {
    await page.getByRole('button', { name: reviewTheOrder.restoreJudgesWordingButton, exact: true }).click();
    await expect(this.editor(page)).not.toContainText(wording.caseworkerEdit as string);
    await expect(this.editor(page)).toContainText(wording.judgesWording as string);
  }

  private async continueToRecordAndIssue(page: Page): Promise<void> {
    await page.getByRole('button', { name: reviewTheOrder.continueButton, exact: true }).click();
    await page.waitForURL(/\/confirm-order-review\/record/, { timeout: VERY_LONG_TIMEOUT });
    await expect(page.getByRole('heading', { level: 1, name: recordAndIssue.mainHeader })).toBeVisible();
  }

  /** Return to Judge refuses the order without a query: first with the box unticked, then ticked with no query. */
  private async validateReturnToJudgeErrors(page: Page): Promise<void> {
    await page.getByRole('button', { name: reviewTheOrder.returnToJudgeButton, exact: true }).click();
    await this.expectError(page, reviewTheOrder.selectSendQueryErrorMessage);

    await page.getByRole('checkbox', { name: reviewTheOrder.sendQueryToJudgeCheckbox, exact: true }).check();
    await page.getByRole('button', { name: reviewTheOrder.returnToJudgeButton, exact: true }).click();
    await this.expectError(page, reviewTheOrder.enterYourQueryErrorMessage);
  }

  private async returnOrderToJudge(page: Page, query: actionRecord): Promise<void> {
    const sendQuery = page.getByRole('checkbox', { name: reviewTheOrder.sendQueryToJudgeCheckbox, exact: true });
    await sendQuery.check();
    await page.getByLabel(reviewTheOrder.yourQueryForTheJudgeLabel, { exact: true }).fill(query.text as string);
    await page.getByRole('button', { name: reviewTheOrder.returnToJudgeButton, exact: true }).click();
    await page.waitForURL(/\/confirm-order-review\/confirmed/, { timeout: VERY_LONG_TIMEOUT });
  }

  private async validateOrderReferredToJudge(page: Page): Promise<void> {
    await expect(page.locator('.govuk-panel__title')).toHaveText(orderReferredToJudge.mainHeader);
    await expect(page.getByRole('link', { name: orderReferredToJudge.closeAndReturnLink })).toBeVisible();
  }

  /** Cancel leaves the review without returning or issuing the order, back on the case in XUI. */
  private async cancelOrderReview(page: Page): Promise<void> {
    await page.getByRole('link', { name: reviewTheOrder.cancelLink, exact: true }).click();
    await page.waitForURL(/\/cases\/case-details\//, { timeout: VERY_LONG_TIMEOUT });
    await waitForSpinner(page);
  }

  /** The task to review the order is still on the case, as the order was neither returned nor issued. */
  private async validateOrderReviewTaskStillOpen(page: Page): Promise<void> {
    await page.getByRole('tab', { name: confirmOrderReviewTask.tasksTab, exact: true }).click();
    await expect(page.getByRole('link', { name: confirmOrderReviewTask.reviewOrderLink }).first()).toBeVisible({
      timeout: LONG_TIMEOUT,
    });
  }

  private async auditReviewPageAccessibility(page: Page): Promise<void> {
    await test.step('Running Accessibility Scan on Review the order', async () => {
      await new AxeUtils(page).audit({ exclude: axe_Exclusions });
    });
  }

  private editor(page: Page): Locator {
    return page.locator('#order-editor');
  }

  private async expectError(page: Page, message: string): Promise<void> {
    const summary = page.locator('.govuk-error-summary');
    await expect(summary).toContainText(reviewTheOrder.thereIsAProblemErrorHeader);
    await expect(summary.getByRole('link', { name: message, exact: true })).toBeVisible();
    await expect(page.locator('.govuk-error-message', { hasText: message })).toBeVisible();
  }
}
