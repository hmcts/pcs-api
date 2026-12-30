import { expect, Page } from '@playwright/test';
import { performAction } from '@utils/controller';
import { reviewSupport } from '@data/page-data-figma/page-data-common-component/reviewSupport.page.data';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { pageHeading } from '@utils/common/locator.utils';
import { MEDIUM_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';

/**
 * Opens the case from the "Notice of change successful" page. The new representative's access takes
 * a few seconds to reach CCD, and until then Manage Case shows "No results found" for the case, so
 * open it again until it loads.
 */
export async function viewCaseAfterNoticeOfChange(page: Page): Promise<void> {
  const caseParties = pageHeading(page, reviewSupport.casePartiesHeader);
  const caseUrl = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Case%20Parties`;

  await performAction('clickLink', reviewSupport.viewThisCase);
  await expect(async () => {
    const isOpen = await caseParties.waitFor({ timeout: MEDIUM_TIMEOUT }).then(() => true, () => false);
    if (!isOpen) {
      await page.goto(caseUrl);
      await expect(caseParties).toBeVisible({ timeout: MEDIUM_TIMEOUT });
    }
  }).toPass({ timeout: 2 * VERY_LONG_TIMEOUT });
}
