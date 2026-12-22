import {initializeExecutor, performAction, performValidation} from '@utils/controller';
import {allPartyDetails, caseNumber} from '@utils/actions/custom-actions/createCase.action';
import {test} from '@utils/test-fixtures';
import {createCaseApiData, submitCaseApiData} from '@data/api-data';
import {user} from '@data/page-data';
import {caseSummary, home, reviewSupport} from '@data/index.selector.commonComponent';
import {dismissCookieBanner} from '@config/cookie-banner';
import { clearCookiesAfterSignOutIfWelsh, switchToWelshIfEnabled } from '@utils/common/welsh.utils';
import {BrowserContext, Page} from '@playwright/test';
import { staff } from '@data/user-data/staff.user.data';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';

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

  console.log("caseNumber",process.env.CASE_NUMBER);
});

test.afterEach(async () => {
  if (caseNumber) {
    await performAction('deleteCaseRole', '[CREATOR]');
  }
});

test.describe('[Review support request] - HearingCenterAdmin user - @nightly @CC @supportEvents', async () => {

  test('Approve the support request', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.whoIsTheSupportForOption,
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
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.requestSupportSuccessBanner);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);

    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', {email: user.hearingCenterAdmin.email, password: user.hearingCenterAdmin.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);
    await performAction('navigateToCaseSummary');
    await performAction('select', caseSummary.nextStepEventList, caseSummary.reviewSupport);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.manageSupportPartyLabel} - ${reviewSupport.manageSupportSpecialMeasureType}, ${reviewSupport.evidenceByLiveLinkOption} (${reviewSupport.addCommentText})` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('inputText', reviewSupport.reviewCommentLabel, reviewSupport.reviewCommentText);
    await performAction('clickRadioButton', { question: reviewSupport.reviewStatusLabel, option: reviewSupport.activeOption });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.reviewSupportSuccessBanner);
  });

  test('Inactive the support request', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.whoIsTheSupportForOption,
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
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.requestSupportSuccessBanner);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);

    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', {email: user.hearingCenterAdmin.email, password: user.hearingCenterAdmin.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);
    await performAction('navigateToCaseSummary');
    await performAction('select', caseSummary.nextStepEventList, caseSummary.reviewSupport);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.manageSupportPartyLabel} - ${reviewSupport.manageSupportSpecialMeasureType}, ${reviewSupport.evidenceByLiveLinkOption} (${reviewSupport.addCommentText})` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('inputText', reviewSupport.reviewCommentLabel, reviewSupport.reviewCommentText);
    await performAction('clickRadioButton', { question: reviewSupport.reviewStatusLabel, option: reviewSupport.inActiveOption });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.reviewSupportSuccessBanner);
  });

  test('Not approve the support request', async ({page}) => {
    await performAction('login', {email: user.claimantSolicitorForGATest.email, password: user.claimantSolicitorForGATest.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);

    await performAction('clickTab', home.noticeOfChangeTab);
    await performAction('noticeOfChange', { caseRefNo: caseInfo.id } );
    await performAction('clientDetails', { firstName: partyNames[0].firstName , lastName: partyNames[0].lastName });
    await performAction('checkAndSubmit', { caseRefNo: caseInfo.id, firstName: partyNames[0].firstName , lastName: partyNames[0].lastName } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('noticeOfChangeSuccessful', { caseRefNo: caseInfo.fid } );
    await new Promise(resolve => setTimeout(resolve, 5000));
    await performAction('clickLink', reviewSupport.viewThisCase);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);

    await performAction('navigateToCaseSummary');
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: reviewSupport.whoIsTheSupportForOption,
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
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.requestSupportSuccessBanner);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);

    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', {email: user.hearingCenterAdmin.email, password: user.hearingCenterAdmin.password});
    await dismissCookieBanner(page, 'analytics');
    await switchToWelshIfEnabled(page);
    await performAction('navigateToCaseSummary');
    await performAction('select', caseSummary.nextStepEventList, caseSummary.reviewSupport);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickRadioButton', { option: `${partyNames[0].firstName} ${partyNames[0].lastName} ${reviewSupport.manageSupportPartyLabel} - ${reviewSupport.manageSupportSpecialMeasureType}, ${reviewSupport.evidenceByLiveLinkOption} (${reviewSupport.addCommentText})` });
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('inputText', reviewSupport.reviewCommentLabel, reviewSupport.reviewCommentText);
    await performAction('clickRadioButton', { question: reviewSupport.reviewStatusLabel, option: reviewSupport.notApproveOption });
    await performAction('inputText', {text:reviewSupport.reasonForStatusChangeHintText, index: null }, reviewSupport.reasonForStatusChangeText);
    await performAction('clickButton', reviewSupport.continueButton);
    await performValidation('mainHeader', reviewSupport.reviewSupportHeader);
    await performAction('clickButton', reviewSupport.submitButton);
    await performValidation('bannerAlert', reviewSupport.reviewSupportSuccessBanner);
  });

});