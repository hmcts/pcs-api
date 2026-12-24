import { expect, Page } from '@playwright/test';
import { IAction } from '../../interfaces/action.interface';
import { MEDIUM_TIMEOUT } from '../../../playwright.config';

export class ClickLinkAndVerifyNewTabTitleAction implements IAction {
  async execute(page: Page, action: string, fieldName: string, header: string): Promise<void> {
    const link = page.locator(`a:text-is("${fieldName}")`);
    await link.waitFor({state: 'visible'});
    const originalPage = page;
    const [newPage] = await Promise.all([
      page.waitForEvent('popup'),
      link.click()
    ]);
    await newPage.waitForLoadState('domcontentloaded');
    // Wait for the expected text: in Welsh, ExUI first renders the English heading and translates it about a second later
    let newPageTitle = '';
    let newPageHeader = '';
    await expect.poll(async () => {
      newPageTitle = await newPage.title();
      newPageHeader = await newPage.locator('h1').first().innerText().catch(() => '');
      return newPageTitle.includes(header) || newPageHeader.includes(header);
    }, { timeout: MEDIUM_TIMEOUT }).toBe(true).catch(() => {
      throw new Error(
        `Title validation failed. Expected to contain: "${header}", Actual title: "${newPageTitle}", , Actual header: "${newPageHeader}"`
      );
    });
    await newPage.close();
    await originalPage.bringToFront();
  }
}
