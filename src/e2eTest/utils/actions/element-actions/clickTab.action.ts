import { Page } from '@playwright/test';
import { IAction } from '../../interfaces/action.interface';
import { waitForSpinner } from '@utils/common/locator.utils';
import { reloadUntilVisibleIfWelsh } from '@utils/common/welsh.utils';

export class ClickTabAction implements IAction {
  async execute(page: Page, action: string, tabName: string): Promise<void> {
    // Every tab switch re-fetches the case, so the previous switch's spinner is often still up.
    await waitForSpinner(page);

    const locator = page.getByRole('tab', { name: tabName })
      .or(page.getByRole('link', { name: tabName }));

    // Welsh runs: menus can render in English first and pick up their Welsh text later.
    await reloadUntilVisibleIfWelsh(page, locator);
    await locator.first().waitFor({ state: 'visible' });
    await locator.first().click();
  }
}
