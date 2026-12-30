import { BrowserContext, expect, Page } from '@playwright/test';
import { LONG_TIMEOUT, MEDIUM_TIMEOUT } from 'playwright.config';

/**
 * Ends the current user's session and opens a fresh sign-in page for the next one.
 *
 * Clearing cookies alone is not enough. Manage Case keeps showing "Sign out" until its next
 * request, so a login straight afterwards looks as if it has already succeeded. It then signs out
 * in the background, and clearing cookies again while the IDAM sign-in form is open makes IDAM
 * refuse the form with "Access to this resource is forbidden".
 */
export async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await page.evaluate(() => {
    try {
      localStorage.clear();
      sessionStorage.clear();
    } catch {
      // Ignore if storage is not accessible
    }
  }).catch(() => undefined);
  // Manage Case occasionally loads blank instead of redirecting to sign in, so start again if it does.
  await expect(async () => {
    // Leave the page before clearing cookies, so it cannot send requests that set new ones.
    await page.goto('about:blank');
    await context.clearCookies();
    await page.goto(process.env.MANAGE_CASE_BASE_URL as string);
    await expect(page.locator('#email:visible')).toBeVisible({ timeout: MEDIUM_TIMEOUT });
  }).toPass({ timeout: 2 * LONG_TIMEOUT });
}
