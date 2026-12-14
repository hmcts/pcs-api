import {initializeExecutor, performAction, performValidation} from '@utils/controller';
import {allPartyDetails, caseNumber} from '@utils/actions/custom-actions/createCase.action';
import {expect, test} from '@utils/test-fixtures';
import { SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';
import {createCaseApiData, submitCaseApiData} from '@data/api-data';
import {caseSummary, home, user} from '@data/page-data';
import {reviewSupport} from '@data/page-data-figma/page-data-common-component/reviewSupport.page.data';
import {dismissCookieBanner} from '@config/cookie-banner';
import {BrowserContext, Page} from '@playwright/test';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { staff } from '@data/user-data/staff.user.data';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { reviewFlagDetails } from '@data/page-data-figma';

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

test.use({storageState: undefined});
let partyNames: { firstName: string; lastName: string }[] = [];

test.beforeEach(async ({page, context}) => {
  await context.clearCookies();
  initializeExecutor(page);
  await performAction('createCaseAPI', {data: createCaseApiData.createCasePayload});
  await performAction('submitCaseAPI', {data: submitCaseApiData.submitCasePayload()});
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

test.describe('Create and Manage Support Events @nightly @CC @supportEvents', async () => {

  test('Create and manage support events - Special measure', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.whoIsTheSupportForOption}`,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.supporTypeHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.specialMeasureOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.specialMeasureHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.evidenceByLiveLinkOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.addCommentLabel
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('inputText', reviewSupport.addCommentLabel, reviewSupport.addCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: Request support`);

    await performAction('selectEventAndGo', {
      eventType: caseSummary.manageSupport,
      nextPage: reviewSupport.mainHeaderManage
    });
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} (Defendant) - Special measure, Evidence by live link (Claimant Test Create Support)` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('inputText', reviewSupport.updateCommentLabel, reviewSupport.updateCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage support');
  });

  test('Create and manage support events - Reasonable adjustment', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.whoIsTheSupportForOption}`,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.supporTypeHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.reasonableAdjustmentOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.reasonableAdjustmentHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.iNeedToBringSupportOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.iNeedToBringSupportHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.friendOrFamilyOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.addCommentLabel
    });

    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('inputText', reviewSupport.addCommentLabel, reviewSupport.addCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: Request support`);

    await performAction('selectEventAndGo', {
      eventType: caseSummary.manageSupport,
      nextPage: reviewSupport.mainHeaderManage
    });
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} (Defendant) - Reasonable adjustment, Friend or family with me (Claimant Test Create Support)` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('inputText', reviewSupport.updateCommentLabel, reviewSupport.updateCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage support');
  });

  test('Create and manage support events - Language Interpreter', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.whoIsTheSupportForOption}`,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.supporTypeHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.languageInterpreterOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.languageInterpreterHeader
    });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('check', reviewSupport.enterLanguageCheckBox);
    await performAction('inputText', reviewSupport.languageInterpreterLabel, reviewSupport.languageInterpreterText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('inputText', reviewSupport.addCommentOptionalLabel, reviewSupport.addCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: Request support`);
    await performAction('selectEventAndGo', {
      eventType: caseSummary.manageSupport,
      nextPage: reviewSupport.mainHeaderManage
    });
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} (Defendant) - Language Interpreter, Telugu (Claimant Test Create Support)` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('inputText', reviewSupport.updateCommentLabel, reviewSupport.updateCommentText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.mainHeaderManage);
    await performAction('clickButton', 'Submit');
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage support');
  });

  test('Staff users can not see Support tab', async ({page}) => {
    await performAction('login', { email: staff.pcs_ctsc_admin_email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToCaseSummary');
    await performAction('validateTabNotPresent', { user: user, tabs: ['Support'] });
  });

});

async function caseworkerAddsEvidenceByLiveLinkFlag(page: Page): Promise<void> {
  await performAction('login', { email: user.hearingCenterAdmin.email, password: process.env.IDAM_PCS_USER_PASSWORD });
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToCaseSummary');
  await performAction('canCreatePartyLevelFlag', { condition: 'yes', name: `${partyNames[0].firstName} ${partyNames[0].lastName}` });
}

async function legalRepTakesOnDefendant1(page: Page, context: BrowserContext): Promise<void> {
  await clearBrowserSession(page, context);
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
  await dismissCookieBanner(page, 'analytics');
  await performAction('clickTab', home.noticeOfChangeTab);
  await performAction('noticeOfChange', { caseRefNo: caseInfo.id });
  await performAction('clientDetails', { firstName: partyNames[0].firstName, lastName: partyNames[0].lastName });
  await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName, lastName: partyNames[0].lastName });
  await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid });
  await expect(async () => {
    await performAction('navigateToCaseSummary');
    await expect(page.getByText(caseSummary.nextStepEventList, { exact: true }).first()).toBeVisible({ timeout: SHORT_TIMEOUT });
  }).toPass({ timeout: VERY_LONG_TIMEOUT });
}

async function legalRepRequestsEvidenceByLiveLink(): Promise<void> {
  await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
  await performValidation('mainHeader', reviewSupport.mainHeader);
  await performAction('selectRadioButtonInYourSupport', {
    optionToSelect: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.whoIsTheSupportForOption}`,
    continueButton: reviewSupport.continueButton,
    headerToCheck: reviewSupport.supporTypeHeader
  });
  await performAction('selectRadioButtonInYourSupport', {
    optionToSelect: reviewSupport.specialMeasureOption,
    continueButton: reviewSupport.continueButton,
    headerToCheck: reviewSupport.specialMeasureHeader
  });
  await performAction('selectRadioButtonInYourSupport', {
    optionToSelect: reviewSupport.evidenceByLiveLinkOption,
    continueButton: reviewSupport.continueButton,
    headerToCheck: reviewSupport.addCommentLabel
  });
  await performAction('inputText', reviewSupport.addCommentLabel, reviewSupport.addCommentText);
  await performAction('clickButton', reviewSupport.continueButton);
  await performAction('clickButton', reviewSupport.submitButton);
}

test.describe('Support flags clash with flags already saved on the party @nightly @CC @supportEvents', async () => {

  test('Request support - a support flag the caseworker already added cannot be requested again', {
    annotation: [{ type: 'issue', description: 'HDPI-9882' }],
  }, async ({page, context}) => {
    await test.step('Given a caseworker has added an Active "Evidence by live link" flag to defendant 1', async () => {
      await caseworkerAddsEvidenceByLiveLinkFlag(page);
    });
    await test.step('When the defendant\'s legal rep requests the same support', async () => {
      await legalRepTakesOnDefendant1(page, context);
      await legalRepRequestsEvidenceByLiveLink();
    });
    await test.step('Then the duplicate flag error is shown', async () => {
      await performAction('errorVerificationForLanguageFlag', reviewFlagDetails.errorText);
    });
  });

  test('Request support - a support flag can be requested once the caseworker flag is Inactive', {
    annotation: [{ type: 'issue', description: 'HDPI-9882' }],
  }, async ({page, context}) => {
    await test.step('Given a caseworker added an "Evidence by live link" flag to defendant 1 and made it Inactive', async () => {
      await caseworkerAddsEvidenceByLiveLinkFlag(page);
      await performAction('canManagePartyLevelFlag', 'yes');
    });
    await test.step('When the defendant\'s legal rep requests the same support', async () => {
      await legalRepTakesOnDefendant1(page, context);
      await legalRepRequestsEvidenceByLiveLink();
    });
    await test.step('Then the request is saved', async () => {
      await performValidation('bannerAlert', `Case #.* has been updated with event: Request support`);
    });
  });
});
