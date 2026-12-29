import { IdamUtils } from '@hmcts/playwright-common';
import { expect, Page } from '@playwright/test';
import { v4 as uuidv4 } from 'uuid';
import { performAction } from '../../controller';
import { IAction, actionData, actionRecord } from '../../interfaces/action.interface';
import { signInOrCreateAnAccount } from '@data/page-data/signInOrCreateAnAccount.page.data';
import { LONG_TIMEOUT } from 'playwright.config';

/** Azure Front Door refused the request, so the sign-in page or Manage Case never loaded. */
class RequestBlockedError extends Error {}

export class LoginAction implements IAction {
  async execute(page: Page, action: string, userType: string | actionRecord, roles?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['createUserAndLogin', () => this.createUserAndLogin(userType as string, roles as string[], page)],
      ['createUser', () => this.createUser(userType as string, roles as string[])],
      ['login', () => this.login(userType, page)],
      ['generateCitizenAccessToken', () => this.generateCitizenAccessToken()]
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async login(user: string | actionRecord, page: Page) {
    const userEmail = !user || typeof user === 'string' ? process.env.IDAM_PCS_USER_EMAIL : user.email;
    const userPassword = !user || typeof user === 'string' ? process.env.IDAM_PCS_USER_PASSWORD : user.password;
    if (!userEmail || !userPassword) {
      throw new Error('Login failed: missing credentials');
    }
    // No upfront wait for #email: manage-case's /auth/login can itself return "Internal Server Error",
    // and submitCredentials refreshes past that before the IDAM sign-in page appears.
    try {
      await this.submitCredentials(page, String(userEmail), String(userPassword));
    } catch (error) {
      if (error instanceof RequestBlockedError) throw error;
      const heading = await page.locator('h1').first().innerText().catch(() => '<no heading>');
      const errorText = await page.locator('.govuk-error-summary, .error-summary, #errorSummary')
        .first().innerText().catch(() => '');
      console.warn(`[login] "Sign out" never appeared for ${userEmail} — url ${page.url()}, `
        + `heading "${heading}"${errorText ? `, error: ${errorText.replace(/\s+/g, ' ').slice(0, 300)}` : ''}`);
      throw error;
    }
  }

  /**
   * Works through the sign-in pages until "Sign out" is visible. If IDAM shows a bare
   * "Internal Server Error" page at any step, refresh the screen and carry on from whichever
   * page loads. If Azure Front Door blocks the request, fail straight away with its reference;
   * there is no retry, because more requests could prolong a rate limit.
   */
  private async submitCredentials(page: Page, userEmail: string, userPassword: string, maxRefreshes = 3): Promise<void> {
    const serverError = page.getByText('Internal Server Error').first();
    // The password page keeps a hidden #email input for autofill, so only match a visible one.
    const emailInput = page.locator('#email:visible');
    const pwdHeader = page.getByLabel('Enter your password', { exact: true });
    const signOut = page.getByText('Sign out', { exact: true }).first();
    const requestBlocked = page.getByRole('heading', { name: 'The request is blocked.', exact: true });
    let refreshes = 0;

    while (true) {
      await expect(signOut.or(serverError).or(requestBlocked).or(pwdHeader).or(emailInput).first()).toBeVisible({ timeout: LONG_TIMEOUT });

      if (await signOut.isVisible()) return;

      if (await requestBlocked.isVisible()) {
        const bodyText = await page.locator('body').innerText().catch(() => '');
        const reference = bodyText.match(/\d{8}T\d{6}Z-\S+/)?.[0] ?? 'not shown';
        // Leave out the query string: on /oauth2/callback it holds the sign-in code.
        const { origin, pathname } = new URL(page.url());
        throw new RequestBlockedError(
          `Login failed for ${userEmail}: blocked by Azure Front Door at ${origin}${pathname} (reference: ${reference})`
        );
      }

      if (await serverError.isVisible()) {
        if (refreshes >= maxRefreshes) {
          throw new Error(`Login failed: "Internal Server Error" still shown after ${maxRefreshes} refreshes at ${page.url()}`);
        }
        refreshes++;
        console.warn(`[login] "Internal Server Error" at ${page.url()} — refreshing (${refreshes}/${maxRefreshes})`);
        await page.reload({ waitUntil: 'domcontentloaded' });
        continue;
      }

      const onPasswordPage = await pwdHeader.isVisible();
      if (onPasswordPage) {
        await performAction('inputText', signInOrCreateAnAccount.passwordLabel, userPassword);
      } else {
        await performAction('inputText', signInOrCreateAnAccount.emailAddressLabel, userEmail);
      }
      await performAction('clickButton', signInOrCreateAnAccount.continueButton);
      // Wait for the page we just submitted to go away before working out where we've landed.
      await expect(onPasswordPage ? pwdHeader : emailInput).toBeHidden({ timeout: LONG_TIMEOUT });
    }
  }

  private async createUserAndLogin(userType: string, roles: string[], page:Page): Promise<void> {
    const token = await this.getTemporaryUserCreationToken();
    const password = process.env.IDAM_PCS_USER_PASSWORD as string;
    const uniqueId = uuidv4();
    const email = process.env.IDAM_PCS_USER_EMAIL = `TEST_PCS_USER.${userType}.${uniqueId}@test.test`;
    const forename = 'fn_' + uniqueId.split('-')[0];
    const surname = 'sn_' + uniqueId.split('-')[1];
    await new IdamUtils().createUser({
      bearerToken: token,
      password,
      user: {
        email,
        forename,
        surname,
        roleNames: roles
      }
    });
    await this.login(userType, page);
  }

  private async createUser(userType: string, roles: string[]): Promise<void> {
    const token = await this.getTemporaryUserCreationToken();
    const password = process.env.IDAM_PCS_USER_PASSWORD as string;
    const uniqueId = uuidv4();
    process.env.IDAM_PCS_USER_EMAIL = `TEST_PCS_USER.${userType}.${uniqueId}@test.test`;
    await new IdamUtils().createUser({
      bearerToken: token,
      password,
      user: {
        email: process.env.IDAM_PCS_USER_EMAIL,
        forename: `fn_${uniqueId.split('-')[0]}`,
        surname: `sn_${uniqueId.split('-')[1]}`,
        roleNames: roles,
      },
    });
  }

  private async generateCitizenAccessToken(): Promise<void> {
    process.env.CITIZEN_ACCESS_TOKEN = await new IdamUtils().generateIdamToken({
      username: process.env.IDAM_PCS_USER_EMAIL as string,
      password: process.env.IDAM_PCS_USER_PASSWORD as string,
      grantType: 'password',
      clientId: 'pcs-frontend',
      clientSecret: process.env.PCS_FRONTEND_IDAM_SECRET as string,
      scope: 'profile openid roles',
    });
  }

  private async getTemporaryUserCreationToken(): Promise<string> {
    if (process.env.CREATE_USER_BEARER_TOKEN) {
      return process.env.CREATE_USER_BEARER_TOKEN;
    }

    const systemPassword = process.env.IDAM_SYSTEM_PASSWORD ?? process.env.IDAM_SYSTEM_USER_PASSWORD;
    if (!process.env.IDAM_SYSTEM_USERNAME || !systemPassword) {
      throw new Error(
        'Temporary user creation requires IDAM_SYSTEM_USERNAME and IDAM_SYSTEM_PASSWORD (or IDAM_SYSTEM_USER_PASSWORD)'
      );
    }

    return new IdamUtils().generateIdamToken({
      username: process.env.IDAM_SYSTEM_USERNAME,
      password: systemPassword,
      grantType: 'password',
      clientId: 'pcs-frontend',
      clientSecret: process.env.PCS_FRONTEND_IDAM_SECRET as string,
      scope: 'profile openid roles',
    });
  }
}
