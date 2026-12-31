import { Page } from '@playwright/test';
import { IAction } from '../../interfaces/action.interface';
import { waitForSpinner } from '@utils/common/locator.utils';

export class ClickTabAction implements IAction {
  async execute(page: Page, action: string, tabName: string): Promise<void> {
    // Every tab switch re-fetches the case, so the previous switch's spinner is often still up.
    await waitForSpinner(page);

    const locator = page.getByRole('tab', { name: tabName })
      // XUI gives the first tab an English aria-label even in Welsh, so match its visible text too.
      .or(page.getByRole('tab').filter({ hasText: tabName }))
      .or(page.getByRole('link', { name: tabName }));

    await locator.first().waitFor({ state: 'visible' });
    await locator.first().click();
  }
}
