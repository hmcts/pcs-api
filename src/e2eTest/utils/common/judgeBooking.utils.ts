import { Page, expect } from '@playwright/test';

import { workAccess } from '@data/page-data-figma/page-data-common-component/workAccess.page.data';
import { caseList } from '@data/page-data-figma/caseList.page.data';
import { LONG_TIMEOUT, MEDIUM_TIMEOUT, SHORT_TIMEOUT } from '../../playwright.config';
import { pageHeading } from './locator.utils';

function viewTasksRadio(page: Page) {
  return page.getByRole('radio', { name: workAccess.viewTasksAndCasesOption, exact: true });
}

/**
 * After a judicial login XUI shows either the "Work access" booking page or goes straight
 * to the case list. Waits for whichever arrives instead of asserting one of them, then
 * reports true when the booking page was skipped.
 */
export async function isJudgeBookingSkipped(page: Page): Promise<boolean> {
  const radio = viewTasksRadio(page);
  const caseListHeading = pageHeading(page, caseList.mainHeader);

  await expect(radio.or(caseListHeading).first()).toBeVisible({ timeout: LONG_TIMEOUT });

  return !(await radio.isVisible());
}

/** Completes the "Work access" booking page when it is shown. No-op otherwise. */
export async function completeJudgeBooking(page: Page): Promise<void> {
  if (await isJudgeBookingSkipped(page)) {
    return;
  }
  const radio = viewTasksRadio(page);
  // The booking page re-renders after its radios first appear, discarding an early check and click.
  await expect(async () => {
    await radio.check({ timeout: SHORT_TIMEOUT });
    await page.getByRole('button', { name: workAccess.continueButton, exact: true }).click({ timeout: SHORT_TIMEOUT });
    await expect(radio).toBeHidden({ timeout: MEDIUM_TIMEOUT });
  }).toPass({ timeout: LONG_TIMEOUT * 2 });
}
