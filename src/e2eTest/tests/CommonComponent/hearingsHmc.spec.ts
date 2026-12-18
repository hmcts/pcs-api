import { test } from '@utils/test-fixtures';
import { initializeExecutor, performAction, performValidation } from '@utils/controller';
import { caseInfo } from '@utils/actions/custom-actions';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { hearingCreateEditSummary, hearingsTab } from '@data/page-data-figma';
import { staff } from '@data/user-data/staff.user.data';
import { judicial } from '@data/user-data/judicial.user.data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';

const HEARING_JOURNEY_TIMEOUT = 10 * 60 * 1000;
const SUBMIT_BLOCKED_REASON = 'Hearing request fails on the final Submit request page: HMC needs entity_role_code_key on every party '
  + '(CLAI for the claimant, DEFE for defendants). This value has to be set in the DB by hand and cannot be automated, '
  + 'so the test is skipped until pcs-api sets it.';
const PARTY_COUNT_NOTE = 'The attendance page lists the claimant and each defendant on the submitted case';
const hearingManagerControls = [hearingsTab.requestAHearingDynamicButton, hearingsTab.cancelDynamicButton];
const submittedCase = submitCaseApiData.submitCasePayload();
const partyCount = 1 + submittedCase.additionalDefendants.length;

test.use({ storageState: undefined });

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.HMC_INTEGRATION);
  await test.step('Given an issued Social Landlord rent arrears claim', async () => {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
    await performAction('updatePaymentAPI');
  });
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Common Component Hearings - HMC] @CC @hmc', {
  annotation: [
    { type: 'issue', description: 'HDPI-10359' },
    { type: 'scope', description: 'ExUI Hearings tab through HMC: role-based access and the request, amend and cancel journeys up to the HMC boundary' },
    { type: 'note', description: 'ExUI pre-fills the request from pcs-api /serviceHearingValues, so the summary checks cover the PCS defaults' },
  ],
}, () => {

  for (const viewOnlyUser of [
    { role: 'Judge', email: judicial.possession_Salaried_Judge_email1 },
    { role: 'WLU Team Leader', email: staff.pcs_wlu_team_leader_email },
    { role: 'WLU Administrator', email: staff.pcs_wlu_administrator_email },
  ]) {
    test(`${viewOnlyUser.role} can view the Hearings tab but cannot request, edit or cancel a hearing`, {
      annotation: [
        { type: 'ac', description: 'HDPI-10359 AC-01 View' },
      ],
    }, async ({ page }) => {
      await test.step(`When the ${viewOnlyUser.role} opens the Hearings tab`, async () => {
        await performAction('login', { email: viewOnlyUser.email, password: process.env.IDAM_PCS_USER_PASSWORD });
        await dismissCookieBanner(page, 'analytics');
        await performAction('openHearingsTab');
      });
      await test.step('Then no Request a hearing or Cancel option is shown', async () => {
        await performValidation('buttonNotToBeVisible', '', hearingManagerControls);
      });
    });
  }

  for (const hearingManager of [
    { role: 'Hearing Centre Team Leader', email: staff.pcs_hearing_centre_team_leader_email },
    { role: 'Hearing Centre Administrator', email: staff.pcs_hearing_centre_administrator_email },
    { role: 'CTSC Team Leader', email: staff.pcs_ctsc_team_leader_email },
    { role: 'CTSC Administrator', email: staff.pcs_ctsc_admin_email },
  ]) {
    test(`${hearingManager.role} can see the Request a hearing button on the Hearings tab`, {
      annotation: [
        { type: 'ac', description: 'HDPI-10359 AC-02 Request (only hearing managers see Request a hearing)' },
        { type: 'note', description: 'Cancel is not checked here: it only shows once a hearing exists on the case' },
      ],
    }, async ({ page }) => {
      await test.step(`When the ${hearingManager.role} opens the Hearings tab`, async () => {
        await performAction('login', { email: hearingManager.email, password: process.env.IDAM_PCS_USER_PASSWORD });
        await dismissCookieBanner(page, 'analytics');
        await performAction('openHearingsTab');
      });
      await test.step('Then the Request a hearing button is shown', async () => {
        await performValidation('buttonToBeVisible', hearingsTab.requestAHearingDynamicButton);
      });
    });
  }

  test.skip('Hearing Centre Team Leader requests a hearing with the PCS defaults, then amends it', {
    annotation: [
      { type: 'skip', description: SUBMIT_BLOCKED_REASON },
      { type: 'ac', description: 'HDPI-10359 AC-02 Request, AC-03 Amend' },
      { type: 'note', description: PARTY_COUNT_NOTE },
      { type: 'note', description: 'HMC moves UPDATE REQUESTED to UPDATE SUBMITTED once List Assist acknowledges it, without a user action, so either status is accepted after the amend' },
    ],
  }, async ({ page }) => {
    test.setTimeout(HEARING_JOURNEY_TIMEOUT);
    await test.step('Given the Hearing Centre Team Leader is on the Hearings tab', async () => {
      await performAction('login', { email: staff.pcs_hearing_centre_team_leader_email, password: process.env.IDAM_PCS_USER_PASSWORD });
      await dismissCookieBanner(page, 'analytics');
      await performAction('openHearingsTab');
      await performValidation('buttonToBeVisible', hearingsTab.requestAHearingDynamicButton);
    });
    await test.step('When they request a hearing keeping the pre-filled values', async () => {
      await performAction('requestHearing', { priority: hearingCreateEditSummary.standardPriorityDynamic, partyCount });
    });
    await test.step('Then the hearing is Waiting to be listed', async () => {
      await performAction('openHearingsTab');
      await performValidation('hearingStatus', '', [hearingsTab.waitingToBeListedStatusDynamic]);
    });
    await test.step('When they change the length of the hearing', async () => {
      await performAction('amendHearingDuration');
    });
    await test.step('Then the hearing shows the update is requested', async () => {
      await performAction('openHearingsTab');
      await performValidation('hearingStatus', '', [hearingsTab.updateRequestedStatusDynamic, hearingsTab.updateSubmittedStatusDynamic]);
    });
  });

  test.skip('Hearing Centre Team Leader cancels a hearing that is waiting to be listed', {
    annotation: [
      { type: 'skip', description: SUBMIT_BLOCKED_REASON },
      { type: 'ac', description: 'HDPI-10359 AC-04 Cancel' },
      { type: 'note', description: PARTY_COUNT_NOTE },
      { type: 'note', description: 'CANCELLATION_REQUESTED and CANCELLATION_SUBMITTED both display as CANCELLATION REQUESTED; List Assist can complete it to CANCELLED without a user action, so either status is accepted' },
    ],
  }, async ({ page }) => {
    test.setTimeout(HEARING_JOURNEY_TIMEOUT);
    await test.step('Given a hearing is waiting to be listed', async () => {
      await performAction('login', { email: staff.pcs_hearing_centre_team_leader_email, password: process.env.IDAM_PCS_USER_PASSWORD });
      await dismissCookieBanner(page, 'analytics');
      await performAction('openHearingsTab');
      await performAction('requestHearing', { priority: hearingCreateEditSummary.standardPriorityDynamic, partyCount });
      await performAction('openHearingsTab');
      await performValidation('hearingStatus', '', [hearingsTab.waitingToBeListedStatusDynamic]);
    });
    await test.step('When they cancel it with a reason', async () => {
      await performAction('cancelHearing');
    });
    await test.step('Then the hearing shows the cancellation is requested', async () => {
      await performAction('openHearingsTab');
      await performValidation('hearingStatus', '', [hearingsTab.cancellationRequestedStatusDynamic, hearingsTab.cancelledStatusDynamic]);
    });
  });

  test.skip('A case with an active Urgent case flag gets an Urgent hearing request', {
    annotation: [
      { type: 'skip', description: SUBMIT_BLOCKED_REASON },
      { type: 'ac', description: 'HDPI-10359 AC-02 Request (Urgent priority from case flag CF0007)' },
      { type: 'note', description: PARTY_COUNT_NOTE },
    ],
  }, async ({ page }) => {
    test.setTimeout(HEARING_JOURNEY_TIMEOUT);
    await test.step('Given the case has an active Urgent case flag', async () => {
      await performAction('login', { email: staff.pcs_hearing_centre_team_leader_email, password: process.env.IDAM_PCS_USER_PASSWORD });
      await dismissCookieBanner(page, 'analytics');
      await performAction('navigateToCaseSummary', 'yes');
      await performAction('canCreateCaseLevelFlag', 'yes');
    });
    await test.step('When a hearing is requested, the priority is pre-filled as Urgent', async () => {
      await performAction('openHearingsTab');
      await performAction('requestHearing', { priority: hearingCreateEditSummary.urgentPriorityDynamic, partyCount });
    });
    await test.step('Then the hearing is Waiting to be listed', async () => {
      await performAction('openHearingsTab');
      await performValidation('hearingStatus', '', [hearingsTab.waitingToBeListedStatusDynamic]);
    });
  });
});
