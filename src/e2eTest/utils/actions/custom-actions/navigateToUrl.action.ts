import { IAction } from '@utils/interfaces/action.interface';
import { Page, test } from '@playwright/test';
import {LONG_TIMEOUT, SHORT_TIMEOUT} from '../../../playwright.config';

export class NavigateToUrlAction implements IAction {
  async execute(page: Page, action: string, url: string): Promise<void> {
    await test.step(`Navigate to Manage Case URL: ${url}`, async () => {
      await this.gotoUnlessBlocked(page, url);
    });
  }

  /**
   * The AAT front door intermittently answers with a bare "The request is blocked." page instead of
   * the app. Wait a little longer each time and try again; fail clearly if the block does not clear.
   */
  private async gotoUnlessBlocked(page: Page, url: string, maxRetries = 3): Promise<void> {
    const blocked = page.getByRole('heading', { name: 'The request is blocked.' });
    await page.goto(url, { waitUntil: 'domcontentloaded', timeout: LONG_TIMEOUT });
    for (let attempt = 0; ; attempt++) {
      if (!(await blocked.isVisible())) return;
      if (attempt >= maxRetries) {
        throw new Error(`"The request is blocked." still shown after ${maxRetries} retries at ${url}`);
      }
      const delay = SHORT_TIMEOUT * (attempt + 1);
      console.warn(`[navigateToUrl] "The request is blocked." at ${url} — retrying in ${delay / 1000}s (${attempt + 1}/${maxRetries})`);
      await page.waitForTimeout(delay);
      // Not goto: for the same URL with a #hash it would not request the page again.
      await page.reload({ waitUntil: 'domcontentloaded', timeout: LONG_TIMEOUT });
    }
  }
}
