import { expect, Page, test } from '@playwright/test';
import { AxeUtils } from '@hmcts/playwright-common';

import { IAction, actionData, actionRecord } from '@utils/interfaces';
import { waitForSpinner } from '@utils/common/locator.utils';
import { performAction, performValidation } from '@utils/controller-caseManagement';
import { axe_Exclusions } from '@config/axe_exclusions.config';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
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
 * The make order and review pages are pcs-frontend pages that XUI hands over to. Steps go through the shared
 * actions and validations; Playwright is used directly only where none fits: the order document's hidden field,
 * waiting for the Work Allocation task, typing in the order editor and the read-only case header.
 */
export class OrderReviewAction implements IAction {
  async execute(page: Page, action: string, fieldName?: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['judgeSendsFreeFormOrderForReview', () => this.judgeSendsFreeFormOrderForReview(page, fieldName as actionRecord)],
      ['openOrderReviewTask', () => this.openOrderReviewTask(page)],
      ['validateReviewCaseDetails', () => this.validateReviewCaseDetails(page, fieldName as actionRecord)],
      ['validateJudgesOrderAndWarnings', () => this.validateJudgesOrderAndWarnings(fieldName as actionRecord)],
      ['editOrderWording', () => this.editOrderWording(page, fieldName as actionRecord)],
      ['restoreJudgesWording', () => this.restoreJudgesWording(fieldName as actionRecord)],
      ['continueToRecordAndIssue', () => this.continueToRecordAndIssue(page)],
      ['returnOrderToJudge', () => this.returnOrderToJudge(page, fieldName as actionRecord)],
      ['validateOrderReferredToJudge', () => this.validateOrderReferredToJudge()],
      ['validateReturnToJudgeErrors', () => this.validateReturnToJudgeErrors()],
      ['cancelOrderReview', () => this.cancelOrderReview(page)],
      ['validateOrderReviewTaskStillOpen', () => this.validateOrderReviewTaskStillOpen()],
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
    await performValidation('mainHeader', makeAnOrder.mainHeader);
    await performAction('clickTab', makeAnOrder.freeFormTab);
    await performAction('check', makeAnOrder.staffMessageCheckbox);
    await performAction('inputText', makeAnOrder.messageForCourtStaffLabel, order.staffMessage);
    // Last, as a change to the form's answers regenerates the order document.
    await this.writeAfterOrderedThat(page, order.addedWording as string);
    await performAction('clickButton', makeAnOrder.sendOrderForReviewButton);
    await performValidation('mainHeader', orderSentForReview.mainHeader);
  }

  /**
   * Adds a paragraph after "IT IS ORDERED THAT:" in the document the make order page submits, as the judge writing
   * in the order preview does. pcs-frontend's behaviour tests edit the order the same way
   * (src/test/behaviour/harness.ts, writeInPreview); the page sends whatever the field holds when the form submits.
   * The field is hidden, so no shared action can fill it.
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
   * a short while after the judge sends the order, so the case is reloaded until the task appears.
   */
  private async openOrderReviewTask(page: Page): Promise<void> {
    await expect(async () => {
      await page.reload();
      await waitForSpinner(page);
      await performAction('clickTab', confirmOrderReviewTask.tasksTab);
      await performValidation('text', { elementType: 'link', text: confirmOrderReviewTask.reviewOrderLink });
    }).toPass({ timeout: TASK_CREATION_TIMEOUT, intervals: [10_000] });

    // The task is assigned to the caseworker already on some runs, so Assign to me only shows on the others.
    if (await page.getByRole('link', { name: confirmOrderReviewTask.assignToMeLink, exact: true }).isVisible()) {
      await performAction('clickLink', confirmOrderReviewTask.assignToMeLink);
      await waitForSpinner(page);
      await performAction('clickTab', confirmOrderReviewTask.tasksTab);
    }

    // The task links open in a new tab; open the review in this one, so the test keeps driving the same page.
    await page.getByRole('link', { name: confirmOrderReviewTask.reviewOrderLink, exact: true })
      .evaluate(link => link.removeAttribute('target'));
    await performAction('clickLink', confirmOrderReviewTask.reviewOrderLink);
    await page.waitForURL(/\/confirm-order-review\/review/, { timeout: VERY_LONG_TIMEOUT });
    await performValidation('mainHeader', reviewTheOrder.mainHeader);
  }

  /** The case number, then the property address, then the claimant vs defendant, none of which can be changed. */
  private async validateReviewCaseDetails(page: Page, expected: actionRecord): Promise<void> {
    await performValidation('text', { elementType: 'inlineText', text: reviewTheOrder.captionText });
    await performValidation('text', {
      elementType: 'inlineText',
      text: `${reviewTheOrder.caseReferenceLabel} ${expected.caseReference}`,
    });

    // The address and the parties' names are formatted by pcs-frontend, so these are checked by what they contain.
    const header = page.locator('#confirm-order-review-form');
    const details = header.locator('.pcs-review-header__case > span');
    await expect(details).toHaveCount(3);
    await expect(details.nth(1)).toContainText(expected.addressLine1 as string);
    await expect(details.nth(1)).toContainText(expected.postcode as string);
    await expect(details.nth(2)).toContainText(reviewTheOrder.caseNameSeparator);
    await expect(header.locator('input, textarea, select, [contenteditable="true"]')).toHaveCount(0);
  }

  /** The judge's order in the editor, the custom order warning, what the judge changed and their message to staff. */
  private async validateJudgesOrderAndWarnings(order: actionRecord): Promise<void> {
    await performValidation('text', { elementType: 'warningText', text: reviewTheOrder.freeFormWarningText });
    await performValidation('text', { elementType: 'subHeading', text: reviewTheOrder.judgeEditsBannerTitle });
    await performValidation('text', { elementType: 'listItem', text: reviewTheOrder.judgeAddedWordingText });
    await performValidation('text', { elementType: 'subHeading', text: reviewTheOrder.messageFromTheJudgeHeader });
    await performValidation('text', { elementType: 'paragraph', text: order.staffMessage });
    await performValidation('text', { elementType: 'subHeading', text: reviewTheOrder.orderToIssueHeader });
    await performValidation('text', { elementType: 'paragraph', text: order.addedWording });
  }

  /**
   * Types at the end of the judge's added paragraph, as a caseworker correcting the wording before issue. The editor
   * is a rich text editor, so this types with the keyboard rather than filling a field.
   */
  private async editOrderWording(page: Page, edit: actionRecord): Promise<void> {
    await page.locator('#order-editor').getByText(edit.paragraph as string).click();
    await page.keyboard.press('End');
    await page.keyboard.type(edit.text as string);
    await performValidation('text', { elementType: 'paragraph', text: `${edit.paragraph}${edit.text}` });
  }

  /** An exact match on the judge's paragraph also shows the caseworker's edit to it has gone. */
  private async restoreJudgesWording(wording: actionRecord): Promise<void> {
    await performAction('clickButton', reviewTheOrder.restoreJudgesWordingButton);
    await performValidation('text', { elementType: 'paragraph', text: wording.judgesWording });
  }

  private async continueToRecordAndIssue(page: Page): Promise<void> {
    await performAction('clickButton', reviewTheOrder.continueButton);
    await page.waitForURL(/\/confirm-order-review\/record/, { timeout: VERY_LONG_TIMEOUT });
    await performValidation('mainHeader', recordAndIssue.mainHeader);
  }

  /** Return to Judge refuses the order without a query: first with the box unticked, then ticked with no query. */
  private async validateReturnToJudgeErrors(): Promise<void> {
    await performAction('clickButton', reviewTheOrder.returnToJudgeButton);
    await performValidation('errorMessage', {
      header: reviewTheOrder.thereIsAProblemErrorHeader,
      message: reviewTheOrder.selectSendQueryErrorMessage,
    });

    await performAction('check', reviewTheOrder.sendQueryToJudgeCheckbox);
    await performAction('clickButton', reviewTheOrder.returnToJudgeButton);
    await performValidation('errorMessage', {
      header: reviewTheOrder.thereIsAProblemErrorHeader,
      message: reviewTheOrder.enterYourQueryErrorMessage,
    });
  }

  private async returnOrderToJudge(page: Page, query: actionRecord): Promise<void> {
    await performAction('check', reviewTheOrder.sendQueryToJudgeCheckbox);
    await performAction('inputText', reviewTheOrder.yourQueryForTheJudgeLabel, query.text);
    await performAction('clickButton', reviewTheOrder.returnToJudgeButton);
    await page.waitForURL(/\/confirm-order-review\/confirmed/, { timeout: VERY_LONG_TIMEOUT });
  }

  private async validateOrderReferredToJudge(): Promise<void> {
    await performValidation('mainHeader', orderReferredToJudge.mainHeader);
    await performValidation('text', { elementType: 'link', text: orderReferredToJudge.closeAndReturnLink });
  }

  /** Cancel leaves the review without returning or issuing the order, back on the case in XUI. */
  private async cancelOrderReview(page: Page): Promise<void> {
    await performAction('clickLink', reviewTheOrder.cancelLink);
    await page.waitForURL(/\/cases\/case-details\//, { timeout: VERY_LONG_TIMEOUT });
    await waitForSpinner(page);
  }

  /** The task to review the order is still on the case, as the order was neither returned nor issued. */
  private async validateOrderReviewTaskStillOpen(): Promise<void> {
    await performAction('clickTab', confirmOrderReviewTask.tasksTab);
    await performValidation('text', { elementType: 'link', text: confirmOrderReviewTask.reviewOrderLink });
  }

  private async auditReviewPageAccessibility(page: Page): Promise<void> {
    await test.step('Running Accessibility Scan on Review the order', async () => {
      await new AxeUtils(page).audit({ exclude: axe_Exclusions });
    });
  }
}
