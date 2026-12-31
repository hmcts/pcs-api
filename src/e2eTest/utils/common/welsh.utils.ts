import { Locator, Page } from '@playwright/test';
import { home } from '@data/page-data-cy';

const LANGUAGE_COOKIE = 'exui-preferred-language';

/**
 * Switches Manage Case to Welsh when RUN_E2E_IN_WELSH=true; does nothing otherwise.
 * Clicks the "Cymraeg" link where it is shown. Staff and judicial users have no link on AAT,
 * so for them it sets the cookie the link sets and reloads the page.
 */
export async function switchToWelshIfEnabled(page: Page): Promise<void> {
  if (process.env.RUN_E2E_IN_WELSH?.toLowerCase() !== 'true') {
    return;
  }
  const cymraegLink = page.getByRole('link', { name: home.cymraegLink, exact: true })
    .or(page.getByRole('button', { name: home.cymraegLink, exact: true }))
    .first();
  if (await cymraegLink.isVisible().catch(() => false)) {
    await cymraegLink.click();
  } else {
    await page.context().addCookies([{ name: LANGUAGE_COOKIE, value: 'cy', domain: new URL(page.url()).hostname, path: '/' }]);
    await page.reload();
  }
  await page.waitForLoadState('networkidle').catch(() => undefined);
  // Links such as the "Chwilio" (Search) menu item can still read "[Translation in progress]" here.
  await reloadWhileTranslationInProgress(page);
}

/**
 * In Welsh runs, reloads Manage Case after the session is cleared, so the old Welsh page
 * does not send the next login to IDAM in Welsh (the login steps expect English IDAM pages).
 * Does nothing in English runs.
 */
export async function reloadAfterSessionClearIfWelsh(page: Page): Promise<void> {
  if (process.env.RUN_E2E_IN_WELSH?.toLowerCase() !== 'true') {
    return;
  }
  await page.goto(String(process.env.MANAGE_CASE_BASE_URL));
}

const TRANSLATION_IN_PROGRESS = '[Translation in progress]';
const EVENT_WAIT_MS = 60000;

/**
 * In Welsh runs, waits for AAT's "[Translation in progress]" placeholders to clear. Manage Case does not
 * refresh them once shown, so on normal pages the page is reloaded if they are still there after the wait,
 * up to maxReloads times. Inside a case event (URL contains /trigger/) a reload restarts the event, so
 * there it only waits, for up to EVENT_WAIT_MS. Does nothing in English runs.
 */
export async function reloadWhileTranslationInProgress(page: Page, maxReloads = 2): Promise<void> {
  if (process.env.RUN_E2E_IN_WELSH?.toLowerCase() !== 'true') {
    return;
  }
  const placeholder = page.getByText(TRANSLATION_IN_PROGRESS).first();
  await page.waitForLoadState('networkidle', { timeout: 10000 }).catch(() => undefined);
  if (page.url().includes('/trigger/')) {
    const cleared = await placeholder.waitFor({ state: 'hidden', timeout: EVENT_WAIT_MS }).then(() => true, () => false);
    if (!cleared) {
      console.log(`[welsh] "${TRANSLATION_IN_PROGRESS}" still shown inside the event at ${page.url()} after ${EVENT_WAIT_MS / 1000}s`);
    }
    return;
  }
  for (let reloads = 0; ; reloads++) {
    const cleared = await placeholder.waitFor({ state: 'hidden', timeout: 10000 }).then(() => true, () => false);
    if (cleared || reloads >= maxReloads) {
      return;
    }
    console.log(`[welsh] "${TRANSLATION_IN_PROGRESS}" still shown at ${page.url()}, reloading (${reloads + 1}/${maxReloads})`);
    await page.reload({ waitUntil: 'domcontentloaded' });
    await page.waitForLoadState('networkidle', { timeout: 10000 }).catch(() => undefined);
  }
}

/**
 * In Welsh runs, clears the cookies after a sign-out so the next user's login gets the English IDAM pages
 * the login steps expect (the Welsh language cookie would otherwise carry over). Does nothing in English runs.
 */
export async function clearCookiesAfterSignOutIfWelsh(page: Page): Promise<void> {
  if (process.env.RUN_E2E_IN_WELSH?.toLowerCase() !== 'true') {
    return;
  }
  await page.context().clearCookies();
}

/**
 * In Welsh runs, reloads the page (up to maxReloads times) until the given element is visible. Some
 * Manage Case menus render in English first and pick up their Welsh text later, with no placeholder
 * to wait for. Does nothing in English runs.
 */
export async function reloadUntilVisibleIfWelsh(page: Page, locator: Locator, maxReloads = 2): Promise<void> {
  if (process.env.RUN_E2E_IN_WELSH?.toLowerCase() !== 'true') {
    return;
  }
  for (let reloads = 0; ; reloads++) {
    const visible = await locator.first().waitFor({ state: 'visible', timeout: 10000 }).then(() => true, () => false);
    if (visible || reloads >= maxReloads) {
      return;
    }
    console.log(`[welsh] element not shown in Welsh yet at ${page.url()}, reloading (${reloads + 1}/${maxReloads})`);
    await page.reload({ waitUntil: 'domcontentloaded' });
  }
}
