import { Page } from '@playwright/test';
import { createCaseApiData, enforceWarrantApiData, submitCaseApiData } from '@data/api-data';
import { test } from '@utils/test-fixtures';
import { initializeExecutor, performAction as performBaseAction } from '@utils/controller';
import { initializeCMExecutor, performAction } from '@utils/controller-caseManagement';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, user } from '@data/page-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { addBailiffNote } from '@data/page-data-figma/page-data-caseManagement-figma';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { expect } from '@playwright/test';
import { VERY_LONG_TIMEOUT } from '../../playwright.config';

/*
 * HDPI-7593: a bailiff adds notes about the enforcement, and reads them on the Risk assessment tab.
 * The event is only offered while the warrant is in a bailiff state, so setup enters breathing space, which moves
 * a paid warrant from CASE_PROGRESSION to BREATHING_SPACE. Skips when assess-risk-level-enabled is off.
 */

test.use({ storageState: undefined });

const caseSummaryUrl = () =>
  `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;

async function openCaseSummaryAs(page: Page, caseUser: typeof user.bailiffAdmin): Promise<void> {
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', caseUser);
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToUrl', caseSummaryUrl());
  await expect(async () => {
    await page.waitForURL(caseSummaryUrl(), { waitUntil: 'domcontentloaded' });
  }).toPass({ timeout: VERY_LONG_TIMEOUT });
  await page.waitForLoadState();
  await page.locator('.spinner-container').waitFor({ state: 'detached' });
}

// Adds a note and returns when it was submitted, for the "Date added" check.
async function addNote(noteText: string): Promise<{ text: string; addedFrom: Date; addedTo: Date }> {
  await performAction('selectAnEvent', { eventType: caseSummary.addBailiffNote });
  const addedFrom = new Date();
  await performAction('addBailiffNote', { noteText });
  const addedTo = new Date();
  await performAction('confirmAddBailiffNote', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
  return { text: noteText, addedFrom, addedTo };
}

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfFlagOff', LD_FLAGS.ASSESS_RISK_LEVEL);
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadCaseFileView() });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
  await performAction('updatePaymentAPI');
  await performAction('enforceCaseAPI', { data: enforceWarrantApiData.enforceCasePayloadYesJourney });
  await performAction('updatePaymentAPI');
  await performAction('enterBreathingSpaceAPI');
  await performAction('fetchCurrentUserAPI', { email: user.bailiffAdmin.email });
  await openCaseSummaryAs(page, user.bailiffAdmin);
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Bailiff management - Bailiff adds a bailiff note @nightly', async () => {
  test('Bailiff management - Bailiff adds bailiff notes and sees them on the Risk assessment tab',
    {
      tag: ['@BM', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-7593' },
        { type: 'ac', description: 'HDPI-7593 AC01-AC06, AC08-AC11' },
      ],
    },
    async () => {
      const addedBy = String(process.env.Display_NAME);
      await test.step(`Given the user selects the "${caseSummary.addBailiffNote}" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.addBailiffNote });
      });
      await test.step('Then the Add bailiff note screen shows the case details, the eviction details and an empty note', async () => {
        await performAction('validateAddBailiffNoteOnLoad', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
      });
      await test.step('And the user sees an error when the note is empty or longer than 6,800 characters', async () => {
        await performAction('errorValidationAddBailiffNote', addBailiffNote.errorValidation);
      });
      let firstNote: { text: string; addedFrom: Date; addedTo: Date };
      await test.step('When the user submits a note with special characters, the confirmation is shown and Close returns to the case summary', async () => {
        const addedFrom = new Date();
        await performAction('addBailiffNote', { noteText: addBailiffNote.noteWithSpecialCharactersInput });
        const addedTo = new Date();
        await performAction('confirmAddBailiffNote', { submitPayload: submitCaseApiData.submitCasePayloadCaseFileView() });
        firstNote = { text: addBailiffNote.noteWithSpecialCharactersInput, addedFrom, addedTo };
      });
      await test.step('Then the Risk assessment tab shows the note as Bailiff Note 1, with no option to edit or delete it', async () => {
        await performAction('validateBailiffNotes', { notes: [firstNote], addedBy });
      });
      await test.step('When the user adds a second note, the tab lists the notes newest first and numbers them in the order added', async () => {
        const secondNote = await addNote(addBailiffNote.secondNoteInput);
        await performAction('validateBailiffNotes', { notes: [secondNote, firstNote], addedBy });
      });
    });

  test('Bailiff management - Bailiff cancels adding a bailiff note, and an external user cannot see bailiff notes',
    {
      tag: ['@BM'],
      annotation: [
        { type: 'issue', description: 'HDPI-7593' },
        { type: 'ac', description: 'HDPI-7593 AC07, AC12' },
      ],
    },
    async ({ page }) => {
      await test.step(`Given the user selects the "${caseSummary.addBailiffNote}" event and enters a note`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.addBailiffNote });
        await performAction('inputText', addBailiffNote.addNoteTextLabel, addBailiffNote.noteWithSpecialCharactersInput);
      });
      await test.step(`When the user selects "${addBailiffNote.cancelLink}", the case summary is shown and no note is saved`, async () => {
        await performAction('cancelAddBailiffNote');
        await performAction('validateNoBailiffNotes');
      });
      await test.step('And the user adds a bailiff note', async () => {
        await addNote(addBailiffNote.noteWithSpecialCharactersInput);
      });
      await test.step('Then the claimant does not see the bailiff note on the Risk assessment tab', async () => {
        await performBaseAction('signOut');
        await openCaseSummaryAs(page, user.localAuthorityOrg1Usr1);
        await performAction('validateNoBailiffNotes', { noteText: addBailiffNote.noteWithSpecialCharactersInput });
      });
    });
});
