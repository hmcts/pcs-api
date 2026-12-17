import { initializeExecutor, performAction, performValidation } from '@utils/controller';
import { allPartyDetails, caseNumber } from '@utils/actions/custom-actions/createCase.action';
import { expect, test } from '@utils/test-fixtures';
import { createCaseApiData, paymentApiData, submitCaseApiData } from '@data/api-data';
import { caseSummary, user } from '@data/page-data';
import { staffUsers } from '@data/user-data/staff.user.data';
import { judicial, judicialUsers } from '@data/user-data/judicial.user.data';
import {
  addCommentsForFlag,
  manageCaseFlags,
  reviewFlagDetails,
  selectFlagType,
  specialMeasureForFlag,
  updateFlagComments,
  viewCaseFlag,
  whereShouldThisFlagBeAdded,
  confirmStatusForFlag,
  whyDoYouNeedToAccessThisCase,
  challengedCaseDetails,
  challengedAccessSuccess
} from '@data/page-data-figma';
import { dismissCookieBanner } from '@config/cookie-banner';
import { BrowserContext, Page } from '@playwright/test';
import { logUserTestResultsAndAssert, recordUserTestFailure, UserTestResult } from '@utils/common/userTestResults.utils';
import { languageInterpreterForFlag } from '@data/page-data-figma/page-data-common-component/languageInterpreterForFlag.page.data';
import { reasonableAdjustmentForFlag } from '@data/page-data-figma/page-data-common-component/reasonableAdjustmentForFlag.page.data';
import { communicatingAndUnderstandingForFlag } from '@data/page-data-figma/page-data-common-component/communicatingAndUnderstandingForFlag.page.data';
import { signLanguageInterpreterForFlag } from '@data/page-data-figma/page-data-common-component/signLanguageInterpreterForFlag.page.data';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';

const ACCESS_CONTROL_TEST_TIMEOUT = 30 * 60 * 1000;

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    try {
      localStorage.clear();
      sessionStorage.clear();
    } catch {
      // Ignore if storage is not accessible
    }
  });
}

test.use({ storageState: undefined });
let partyNames: { firstName: string; lastName: string }[] = [];

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
  await performAction('getAllPartyDetails', {
    defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
    additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
    payLoad: submitCaseApiData.submitCasePayload()
  });
  partyNames = allPartyDetails.map(p => {
    const [firstName, ...lastName] = p.split(' - ')[0].trim().split(/\s+/)
    return { firstName, lastName: lastName.join(' ') };
  });
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
});

test.afterEach(async () => {
  if (caseNumber) {
    await performAction('deleteCaseRole', '[CREATOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Common Component Case Flags] @nightly @CC @caseFlags @run', async () => {

  test('Case Flags - Create and Manage case flag menu', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('selectEventAndGo', {
      eventType: caseSummary.createFlagsEvent,
      nextPage: whereShouldThisFlagBeAdded.mainHeader
    });
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('clickButton', whereShouldThisFlagBeAdded.cancelButton);
    await performAction('select', manageCaseFlags.nextStepEventList, manageCaseFlags.manageCaseFlagsEvent);
    await performAction('clickButton', manageCaseFlags.goButton);

    await performAction('clickButton', manageCaseFlags.cancelButton);
  });
  test('Case Flags - Claimant organisation details are not displayed', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('clickTab', viewCaseFlag.caseFlagsTab);
    await performAction('selectEventAndGo', {
      eventType: caseSummary.createFlagsEvent,
      nextPage: whereShouldThisFlagBeAdded.mainHeader
    });
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);

    const claimantOrganisation = submitCaseApiData.submitCasePayload();
    await expect(page.getByText(claimantOrganisation.claimantName, { exact: false }).filter({ visible: true })).toHaveCount(0);
    await expect(page.getByText(claimantOrganisation.claimantContactEmail, { exact: false }).filter({ visible: true })).toHaveCount(0);
    await expect(page.getByText(/claimant organisation/i).filter({ visible: true })).toHaveCount(0);
    await expect(page.getByRole('radio', { name: /claimant/i })).toHaveCount(0);
  });
  test('Case Flags - Only case and defendant flag levels are available', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('selectEventAndGo', {
      eventType: caseSummary.createFlagsEvent,
      nextPage: whereShouldThisFlagBeAdded.mainHeader
    });
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);

    const defendantNames = allPartyDetails
      .filter(party => / - Defendant \d+$/.test(party))
      .map(party => party.replace(/ - Defendant \d+$/, ''));
    const flagLevelRadios = page.getByRole('radio');
    await expect(page.getByRole('radio', { name: whereShouldThisFlagBeAdded.caseLevelRadioOption, exact: true })).toBeVisible();
    for (const defendantName of defendantNames) {
      await expect(page.getByRole('radio', { name: defendantName })).toBeVisible();
    }
    await expect(page.getByRole('radio', { name: /claimant/i })).toHaveCount(0);
    await expect(flagLevelRadios).toHaveCount(defendantNames.length + 1);
  });

  test('Case Flags - Claimant organisation name is not displayed on the table', async ({ page }) => {
  await performAction('login', {
    email: user.hearingCenterAdmin.email,
    password: process.env.IDAM_PCS_USER_PASSWORD
  });
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToCaseSummary');
  await performAction('clickTab', viewCaseFlag.caseFlagsTab);
  await performValidation('text', {
    elementType: 'subHeading',
    text: viewCaseFlag.caseFlagsViewHeader
  });

  const claimantName = submitCaseApiData.submitCasePayload().claimantName;
  await expect(page.getByText(claimantName, { exact: true }).filter({ visible: true })).toHaveCount(0);
});


  test('Case Flags - Create case level Flag', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('selectEventAndGo', {
      eventType: caseSummary.createFlagsEvent,
      nextPage: whereShouldThisFlagBeAdded.mainHeader
    });
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: whereShouldThisFlagBeAdded.caseLevelRadioOption,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlagQuestion: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.complexCaseRadioOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('addCommentsForFlag', {
      label: addCommentsForFlag.addCommentsOptionalLabel,
      input: addCommentsForFlag.addCommentTextInput,
      continueButton: addCommentsForFlag.continueButton
    });
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickChangeLinkForRow', {
      rowLabel: reviewFlagDetails.rowLabel,
      changeLinkText: reviewFlagDetails.changeLink
    });
    await performAction('selectFlagType', {
      selectFlagQuestion: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.urgentCaseRadioOption,
      continueButton: selectFlagType.continueButton
    });
    await performAction('clickButton', addCommentsForFlag.continueButton);
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.requestedStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performAction('reviewFlagDetails', {
      saveButton: reviewFlagDetails.submitButton
    });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Create case flags');
    await performAction('viewCaseFlags', {
      viewFlagLink: viewCaseFlag.viewFlagLink
    });

    await performAction('select', manageCaseFlags.nextStepEventList, manageCaseFlags.manageCaseFlagsEvent);
    await performAction('clickButton', manageCaseFlags.goButton);
    await performAction('manageCaseFlags', {
      flagOption: manageCaseFlags.caseLevelUrgentCaseRadioOption,
      continueButton: manageCaseFlags.continueButton
    });
    await performAction('makeFlagInactive', {
      statusOption: updateFlagComments.makeInactiveButton,
      continueButton: updateFlagComments.continueButton
    });
    await performAction('reviewFlagDetails', {
      saveButton: reviewFlagDetails.submitButton
    });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage case flags');
  });

  test('Case Flags - Create Party Level Case Flag', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('selectEventAndGo', {
      eventType: caseSummary.createFlagsEvent,
      nextPage: whereShouldThisFlagBeAdded.mainHeader
    });
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${whereShouldThisFlagBeAdded.respondentHiddenRadioOption}`,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.specialMeasureRadioOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', specialMeasureForFlag.mainHeader);
    await performAction('selectSpecialMeasureForFlag', {
      specialMeasurelabel: specialMeasureForFlag.specialMeasureLabel,
      specialMeasureOption: specialMeasureForFlag.screeningWitnessFromAccusedRadioOption,
      continueButton: specialMeasureForFlag.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('addCommentsForFlag', {
      label: addCommentsForFlag.addCommentsLabel,
      input: addCommentsForFlag.addCommentTextInput,
      continueButton: addCommentsForFlag.continueButton
    });
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickChangeLinkForRow', {
      rowLabel: reviewFlagDetails.rowLabel,
      changeLinkText: reviewFlagDetails.changeLink
    });
    await performAction('selectSpecialMeasureForFlag', {
      specialMeasurelabel: specialMeasureForFlag.specialMeasureLabel,
      specialMeasureOption: specialMeasureForFlag.evidenceByLiveLinkRadioOption,
      continueButton: specialMeasureForFlag.continueButton
    });
    await performAction('clickButton', addCommentsForFlag.continueButton);
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performAction('reviewFlagDetails', {
      saveButton: reviewFlagDetails.submitButton
    });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Create case flags');
    await performAction('select', manageCaseFlags.nextStepEventList, manageCaseFlags.manageCaseFlagsEvent);
    await performAction('clickButton', manageCaseFlags.goButton);
    await performAction('manageCaseFlags', {
      flagOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${manageCaseFlags.respondentHiddenRadioOption}`,
      continueButton: manageCaseFlags.continueButton
    });
    await performAction('clickButton', manageCaseFlags.continueButton);
    await performAction('reviewFlagDetails', {
      saveButton: reviewFlagDetails.submitButton
    });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage case flags');
  });

  test('Case Flags - Multiple of same language flags to an individual cannot be added', async ({ page }) => {
    await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('select', caseSummary.nextStepEventList, caseSummary.createFlagsEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${whereShouldThisFlagBeAdded.respondentHiddenRadioOption}`,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.languageInterpreterOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', languageInterpreterForFlag.mainHeader);
    await performAction('selectLanguageForFlag', {
      languagelabel: languageInterpreterForFlag.languageInterpreterLabel,
      input: languageInterpreterForFlag.searchTextInput,
      continueButton: languageInterpreterForFlag.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('clickButton', addCommentsForFlag.continueButton);
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickButton', reviewFlagDetails.submitButton);
    await performAction('select', caseSummary.nextStepEventList, caseSummary.createFlagsEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${whereShouldThisFlagBeAdded.respondentHiddenRadioOption}`,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.languageInterpreterOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', languageInterpreterForFlag.mainHeader);
    await performAction('selectLanguageForFlag', {
      languagelabel: languageInterpreterForFlag.languageInterpreterLabel,
      input: languageInterpreterForFlag.searchTextInput,
      continueButton: languageInterpreterForFlag.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('clickButton', addCommentsForFlag.continueButton);
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickButton', reviewFlagDetails.submitButton);
    await performAction('errorVerificationForLanguageFlag', reviewFlagDetails.errorText);
    await performAction('clickButton', reviewFlagDetails.cancelButton);

    await performAction('select', caseSummary.nextStepEventList, caseSummary.createFlagsEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${whereShouldThisFlagBeAdded.respondentHiddenRadioOption}`,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.reasonableAdjustmentOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', reasonableAdjustmentForFlag.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: reasonableAdjustmentForFlag.reasonableAdjustmentLabel,
      selectFlagOption: reasonableAdjustmentForFlag.communicationSupportRadioOption,
      continueButton: reasonableAdjustmentForFlag.continueButton
    });
    await performValidation('mainHeader', communicatingAndUnderstandingForFlag.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: communicatingAndUnderstandingForFlag.communicatingAndUnderstandingLabel,
      selectFlagOption: communicatingAndUnderstandingForFlag.signLanguageInterpreterRadioOption,
      continueButton: communicatingAndUnderstandingForFlag.continueButton
    });
    await performValidation('mainHeader', signLanguageInterpreterForFlag.mainHeader);
    await performAction('selectLanguageForFlag', {
      languagelabel: signLanguageInterpreterForFlag.signLanguageInterpreterLabel,
      input: signLanguageInterpreterForFlag.searchTextInput,
      continueButton: signLanguageInterpreterForFlag.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('addCommentsForFlag', {
      label: addCommentsForFlag.addCommentsLabel,
      input: addCommentsForFlag.addCommentTextInput,
      continueButton: addCommentsForFlag.continueButton
    });
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickButton', reviewFlagDetails.submitButton);
     await performAction('select', caseSummary.nextStepEventList, caseSummary.createFlagsEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', whereShouldThisFlagBeAdded.mainHeader);
    await performAction('whereShouldThisFlagBeAdded', {
      flagLevelQuestion: whereShouldThisFlagBeAdded.whereShouldThisFlagBeAddedQuestion,
      flagLevelOption: `${partyNames[0].firstName} ${partyNames[0].lastName} ${whereShouldThisFlagBeAdded.respondentHiddenRadioOption}`,
      continueButton: whereShouldThisFlagBeAdded.continueButton
    });
    await performValidation('mainHeader', selectFlagType.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: selectFlagType.selectFlagTypeLabel,
      selectFlagOption: selectFlagType.reasonableAdjustmentOption,
      continueButton: selectFlagType.continueButton
    });
    await performValidation('mainHeader', reasonableAdjustmentForFlag.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: reasonableAdjustmentForFlag.reasonableAdjustmentLabel,
      selectFlagOption: reasonableAdjustmentForFlag.communicationSupportRadioOption,
      continueButton: reasonableAdjustmentForFlag.continueButton
    });
    await performValidation('mainHeader', communicatingAndUnderstandingForFlag.mainHeader);
    await performAction('selectFlagType', {
      selectFlaglabel: communicatingAndUnderstandingForFlag.communicatingAndUnderstandingLabel,
      selectFlagOption: communicatingAndUnderstandingForFlag.signLanguageInterpreterRadioOption,
      continueButton: communicatingAndUnderstandingForFlag.continueButton
    });
    await performValidation('mainHeader', signLanguageInterpreterForFlag.mainHeader);
    await performAction('selectLanguageForFlag', {
      languagelabel: signLanguageInterpreterForFlag.signLanguageInterpreterLabel,
      input: signLanguageInterpreterForFlag.searchTextInput,
      continueButton: signLanguageInterpreterForFlag.continueButton
    });
    await performValidation('mainHeader', addCommentsForFlag.mainHeader);
    await performAction('addCommentsForFlag', {
      label: addCommentsForFlag.addCommentsLabel,
      input: addCommentsForFlag.addCommentTextInput,
      continueButton: addCommentsForFlag.continueButton
    });
    await performValidation('mainHeader', confirmStatusForFlag.mainHeader);
    await performAction('confirmStatusForFlag', {
      statusQuestion: confirmStatusForFlag.confirmTheStatusOfTheFlagQuestion,
      statusOption: confirmStatusForFlag.activeStatusRadioOption,
      continueButton: confirmStatusForFlag.continueButton
    });
    await performValidation('mainHeader', reviewFlagDetails.mainHeader);
    await performAction('clickButton', reviewFlagDetails.submitButton);
    await performAction('errorVerificationForLanguageFlag', reviewFlagDetails.errorText);
});

})

test.describe('[Common Component Case Flags - Access Management] @CC @caseFlags', async () => {
  test.describe.configure({ retries: 0 });
  test('Staff users can create, manage and view case-level and party-level flags @release', async ({ page, context }) => {
    test.setTimeout(ACCESS_CONTROL_TEST_TIMEOUT);
    const results: UserTestResult[] = [];
    const password = process.env.IDAM_PCS_USER_PASSWORD as string;
    const runStaffUserTest = async (email: string, attempt: number) => {
      await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
      await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
      await performAction('login', { email, password });
      await dismissCookieBanner(page, 'analytics');
      await performAction('navigateToCaseSummary', 'yes');
      if (email.includes("wales") && attempt === 0) {
        await performAction('handleChallengedAccess', {
          button: challengedCaseDetails.requestAccessbutton,
          reason: whyDoYouNeedToAccessThisCase.toConsiderAnOrderForTransfer,
          successMessage: challengedAccessSuccess.successMessage,
          link: challengedAccessSuccess.viewCaseFileLink
        });
      }
      if (email.includes("pcs-hearing-centre")) {
        await performAction('canCreateCaseLevelFlag', 'yes');
        await performAction('canCreatePartyLevelFlag', { condition: 'yes', name: `${partyNames[0].firstName} ${partyNames[0].lastName}` });
        await performAction('canManageCaseLevelFlag', 'yes');
        await performAction('canManagePartyLevelFlag', 'yes');
        await performAction('canViewCaseAndPartyFlag', 'yes');
      } else {
        await performAction('canCreateCaseLevelFlag', 'no');
        await performAction('canCreatePartyLevelFlag', { condition: 'no', name: `${partyNames[0].firstName} ${partyNames[0].lastName}` });
        await performAction('canManageCaseLevelFlag', 'no');
        await performAction('canManagePartyLevelFlag', 'no');
        await performAction('canViewCaseAndPartyFlag', 'no');
      }
    };
    for (const email of staffUsers) {
      try {
        await test.step(`Staff user ${email}`, async () => {
          const maxRetries = 2;
          for (let attempt = 0; attempt <= maxRetries; attempt++) {
            try {
              await runStaffUserTest(email, attempt);
              break;
            } catch (error) {
              if (attempt === maxRetries) {
                throw error;
              }
              console.log(`Attempt ${attempt + 1} failed for ${email}. Retrying...`);
              await clearBrowserSession(page, context).catch(() => {
              });
            } finally {
              await clearBrowserSession(page, context).catch(() => {
              });
            }
          }
        });
        results.push({ email, status: 'PASS' });
      } catch (error) {
        recordUserTestFailure(results, email, error);
        await clearBrowserSession(page, context).catch(() => {
        });
      }
    }
    logUserTestResultsAndAssert('STAFF USER RESULTS', results);
  });

  test('Judicial users can only view case-level and party-level flags and cannot create or manage flags @release', async ({ page, context }) => {
    test.setTimeout(ACCESS_CONTROL_TEST_TIMEOUT);
    const results: UserTestResult[] = [];
    const password = process.env.IDAM_PCS_USER_PASSWORD as string;
    await performAction('updatePaymentAPI');
    const runJudicialUserTest = async (email: string, attempt: number) => {
      await performAction('login', { email, password });
      await dismissCookieBanner(page, 'analytics');
      if (
        email === judicial.possessionFeePaid_Judge_email ||
        email === judicial.possession_Circuit_Judge_FeePaid_Judge_email
      ) {
        await performAction('handleJudgeBookingPageForCaseFlags');
      }
      await performAction('navigateToCaseSummary', 'yes');

      if (attempt === 0 && email === "HHJ.Nicholas.Dominguez@ejudiciary.net") {
        await performAction('handleChallengedAccess', {
          button: challengedCaseDetails.requestAccessbutton,
          reason: whyDoYouNeedToAccessThisCase.toConsiderAnOrderForTransfer,
          successMessage: challengedAccessSuccess.successMessage,
          link: challengedAccessSuccess.viewCaseFileLink
        });
      }
      await performAction('canViewCaseAndPartyFlag', 'yes');
      await performAction('canCreateCaseLevelFlag', 'no');
      await performAction('canCreatePartyLevelFlag', { condition: 'no', name: `${partyNames[0].firstName} ${partyNames[0].lastName}` });
      await performAction('canManageCaseLevelFlag', 'no');
      await performAction('canManagePartyLevelFlag', 'no');
    };
    for (const email of judicialUsers) {
      try {
        await test.step(`Judicial user ${email}`, async () => {
          const maxRetries = 2;
          for (let attempt = 0; attempt <= maxRetries; attempt++) {
            try {
              await runJudicialUserTest(email, attempt);
              break;
            } catch (error) {
              if (attempt === maxRetries) {
                throw error;
              }
              console.log(`Attempt ${attempt + 1} failed for ${email}. Retrying...`);
              await clearBrowserSession(page, context).catch(() => {
              });
            } finally {
              await clearBrowserSession(page, context).catch(() => {
              });
            }
          }
        });
        results.push({ email, status: 'PASS' });
      } catch (error) {
        recordUserTestFailure(results, email, error);
        await clearBrowserSession(page, context).catch(() => {
        });
      }
    }
    logUserTestResultsAndAssert('JUDICIAL USER RESULTS', results);
  });

  test('Solicitor user cannot view, create or manage case-level and party-level flags @nightly @CC', async ({ page, context }) => {
    const { email, password } = user.claimantSolicitor;
    await performAction('login', { email, password });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary', 'yes');
    await performAction('canCreateCaseLevelFlag', 'no');
    await performAction('canCreatePartyLevelFlag', {condition:'no'});
    await performAction('canManageCaseLevelFlag', 'no');
    await performAction('canManagePartyLevelFlag', 'no');
    await performAction('canViewCaseAndPartyFlag', 'no');
    await clearBrowserSession(page, context);
  });

  test('User with Caseworker IDAM role without AM roles cannot view, create or manage case-level and party-level flags @nightly @CC', async ({ page, context }) => {
    const { email, password } = user.caseworker;
    await performAction('login', { email, password });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary', 'no');
    await clearBrowserSession(page, context);
  });
});