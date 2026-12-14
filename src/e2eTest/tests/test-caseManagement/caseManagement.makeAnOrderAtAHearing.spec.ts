import { createCaseApiData, manageHearingApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor } from '@utils/controller';
import test, { expect, Page } from '@playwright/test';
import { waitForClaimIssuance } from '@utils/common/claimIssuance.utils';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, user } from '@data/page-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { initializeCMExecutor, performAction } from '@utils/controller-caseManagement';
import { makeAnOrder } from '@data/page-data-figma/page-data-caseManagement-figma';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';

test.use({ storageState: undefined });

/** A week after the hearing the payload lists, so the case has two hearings, earliest first. */
function aWeekLater(hearingDate: string): string {
  const date = new Date(`${hearingDate}Z`);
  date.setUTCDate(date.getUTCDate() + 7);
  return `${date.toISOString().slice(0, 10)}T00:00:00`;
}

/** The labels of the hearings the judge can make the order at, earliest first. */
async function hearingChoices(page: Page): Promise<string[]> {
  const labels = await page.locator('label[for^="made-at"]').allTextContents();
  return labels.map(label => label.trim()).filter(label => label.startsWith(makeAnOrder.atAHearingLabelPrefix));
}

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.MAKE_AN_ORDER);
  const submitPayload = submitCaseApiData.submitCasePayloadCaseFileView();
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitPayload });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
  await performAction('updatePaymentAPI');
  await waitForClaimIssuance(1 + submitPayload.additionalDefendants.length);
  for (const hearingDate of [
    manageHearingApiData.AddHearingPayload.hearing_Date,
    aWeekLater(manageHearingApiData.AddHearingPayload.hearing_Date),
  ]) {
    await performAction('manageHearingAPI', {
      data: { ...manageHearingApiData.AddHearingPayload, hearing_Date: hearingDate },
      email: user.hearingCenterAdmin.email,
      password: user.hearingCenterAdmin.password,
    });
  }
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.judicialJudgeUser);
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToSummaryPage');
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Case management - Make an order at a hearing @nightly', async () => {
  test('Case management - As a Judicial user, a hearing an order has been made at lists it, and warns of a further order',
    {
      tag: ['@CM', '@regression'],
    },
    async ({ page }) => {
      let hearings: string[] = [];

      await test.step('Given the judge starts an order, which offers both hearings', async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await expect(page.getByRole('heading', { level: 1, name: makeAnOrder.mainHeader })).toBeVisible();
        hearings = await hearingChoices(page);
        expect(hearings).toHaveLength(2);
      });

      await test.step('When the judge makes a free form order of the court\'s own initiative at the first hearing', async () => {
        await page.getByLabel(hearings[0], { exact: true }).check();
        for (const row of await page.locator('[data-attendance-row]:visible').all()) {
          await row.getByLabel(makeAnOrder.notPresentAttendance, { exact: true }).check();
        }
        await page.getByRole('tab', { name: makeAnOrder.freeFormTab }).click();
        await page.getByLabel(makeAnOrder.ownInitiativeRadioOption, { exact: true }).check();
        await expect(page.locator('#order-editor')).toContainText(makeAnOrder.ownInitiativeStatement);
      });

      await test.step('And sends it to a caseworker for review', async () => {
        await page.getByRole('button', { name: makeAnOrder.sendForReviewButton }).click();
        await expect(page.getByRole('heading', { name: makeAnOrder.sentForReviewPanelTitle })).toBeVisible();
      });

      await test.step('Then the next order lists the order under its hearing, and warns when it is chosen', async () => {
        await performAction('navigateToSummaryPage');
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await expect(page.getByRole('heading', { level: 1, name: makeAnOrder.mainHeader })).toBeVisible();
        expect(await hearingChoices(page)).toEqual(hearings);
        const firstHearing = page.getByLabel(hearings[0], { exact: true });
        await expect(page.locator('#made-at-2-item-hint')).toContainText(makeAnOrder.freeFormOrderSentForReviewPrefix);
        await expect(page.locator('#made-at-3-item-hint')).toHaveCount(0);
        await firstHearing.check();
        await expect(page.locator('#conditional-made-at-2')).toBeVisible();
        await expect(page.locator('#conditional-made-at-2')).toContainText(makeAnOrder.furtherOrderWarning);
      });
    });
});
