import { createCaseApiData, submitCaseApiData } from '@data/api-data';


import { initializeExecutor } from '@utils/controller';
import test, { expect } from '@playwright/test';
import { FieldsStore } from '@utils/actions/custom-actions/custom-actions-genApps/recordAnsweredFields.action';
import { initializeGenAppsExecutor, performAction, performValidation } from '@utils/controller-genApps';
import { waitForSpinner } from '@utils/common/locator.utils';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { caseSummary } from '@data/page-data/caseSummary.page.data';
import { user } from '@data/user-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {
  askTheCourtToMakeAnOrder, checkYourAnswersGenApps, chooseAnApplication,
  doYouWantToUploadDocumentsToSupportDefendantsApplication,
  hasTheDefendantAskedTheOtherPartiesAgreedToThisApplication,
  haveTheyAlreadyAppliedForHelpWithFees, helpPayingTheFee, selectParty,
  statementOfTruth, uploadDocumentsToSupportDefendantsApplication, whatOrderDoYouWantTheCourtToMakeAndWhy,
  whichLanguageDidYouUseToCompleteThisService
} from "@data/page-data-figma/page-data-genApps-figma";
import { defendantDetails } from '@utils/actions/custom-actions/custom-actions-genApps';
import { home } from '@data/page-data';


test.use({ storageState: undefined });
let doYouNeedHelpPayingTheFeeSomethingelse: ReturnType<typeof helpPayingTheFee>;
test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeGenAppsExecutor(page);
  defendantDetails.length = 0;
  FieldsStore.clear();
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
  await performAction('updatePaymentAPI');
  await performAction('getCaseAPI', 'Link Solicitor');
  await performAction('getDefendantDetails', {
    defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
    additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
    payLoad: submitCaseApiData.submitCasePayload()
  });
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  // await page.evaluate(() => {
  //   try {
  //     localStorage.clear();
  //     sessionStorage.clear();
  //   } catch (e) {
  //     // Ignore if storage is not accessible
  //   }
  // });

  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.defendantSolicitor);
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
  await expect(async () => {
    await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Summary`);
  }).toPass({
    timeout: VERY_LONG_TIMEOUT,
  });
  await page.waitForLoadState();
  await waitForSpinner(page);
  await performValidation('mainHeader', home.caseSummary);
  doYouNeedHelpPayingTheFeeSomethingelse = helpPayingTheFee(test.info().title);
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();

});

test.describe('Make an Application - e2e Journey @nightly', async () => {
  test('Select an Application - Something else @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.makeAnApplication,
      nextPage: chooseAnApplication.mainHeader
    });
    await performValidation('mainHeader', chooseAnApplication.mainHeader);
    await performAction('chooseAnApplication', {
      question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
      option: chooseAnApplication.somethingElseRadioOption,
    });
    await performValidation('mainHeader', askTheCourtToMakeAnOrder.mainHeader);
    await performAction('clickButton', askTheCourtToMakeAnOrder.continueButton);
    await performValidation('mainHeader', selectParty.mainHeader);
    await performAction('selectApplicant', {
      question: selectParty.partyMakingApplicationQuestion,
      option: defendantDetails[1],
    });
    await performValidation('mainHeader', doYouNeedHelpPayingTheFeeSomethingelse.mainHeader);
    await performAction('doYouNeedHelpPayingFee', {
      question: doYouNeedHelpPayingTheFeeSomethingelse.doYouNeedHelpPayingTheFeeQuestion,
      option: doYouNeedHelpPayingTheFeeSomethingelse.yesRadioOption,
      continueButton: doYouNeedHelpPayingTheFeeSomethingelse.continueButton
    });
    await performAction('confirmYouHaveAppliedForFeeHelp', {
      question: haveTheyAlreadyAppliedForHelpWithFees.haveYouAlreadyAppliedForHelpQuestion,
      option: haveTheyAlreadyAppliedForHelpWithFees.yesRadioOption,
      label: haveTheyAlreadyAppliedForHelpWithFees.hwfReferenceHiddenTextLabel,
      input: haveTheyAlreadyAppliedForHelpWithFees.hwfReferenceTextInput,
    });
    await performAction('confirmOtherPartiesAgreed', {
      question: hasTheDefendantAskedTheOtherPartiesAgreedToThisApplication.haveTheOtherPartiesAgreedQuestion,
      option: hasTheDefendantAskedTheOtherPartiesAgreedToThisApplication.yesRadioOption,
    });
    await performValidation('mainHeader', whatOrderDoYouWantTheCourtToMakeAndWhy.mainHeader);
    await performAction('confirmOrderDoYouWant', {
      label: whatOrderDoYouWantTheCourtToMakeAndWhy.explainWhatYouWantTextLabel,
      input: whatOrderDoYouWantTheCourtToMakeAndWhy.whatYouWantTheCourtToDoTextInput,
      draftOrderLabel: whatOrderDoYouWantTheCourtToMakeAndWhy.draftOrderLabel,
    });
    await performAction('confirmDocumentToUpload', {
      question: doYouWantToUploadDocumentsToSupportDefendantsApplication.doYouWantToUploadDocumentQuestion,
      option: doYouWantToUploadDocumentsToSupportDefendantsApplication.yesRadioOption,
    });
    await performValidation('mainHeader', uploadDocumentsToSupportDefendantsApplication.mainHeader);
    await performAction('uploadFilesGenApps', {
      documents: [
        {type: uploadDocumentsToSupportDefendantsApplication.inspectionOrReportDropDownInput, fileName: 'genApps.ppt'},
      ]
    });
    await performAction('selectLanguageUsedToComplete', {
      question: whichLanguageDidYouUseToCompleteThisService.whichLanguageDidYouUseQuestion,
      option: whichLanguageDidYouUseToCompleteThisService.englishAndWelshRadioOption,
    });
    await performValidation('mainHeader', statementOfTruth.mainHeader);
    await performAction('selectStatementOfTruth', {
      option: statementOfTruth.theDefendantBelievesCheckBox,
      label1: statementOfTruth.fullNameTextLabel,
      input1: statementOfTruth.fullNameTextInput,
      label2: statementOfTruth.nameOfFirmTextLabel,
      input2: statementOfTruth.nameOfFirmTextInput,
      label3: statementOfTruth.positionOrOfficeHeldTextLabel,
      input3: statementOfTruth.positionOrOfficeHeldTextInput,
    });
    await performValidation('mainHeader', checkYourAnswersGenApps.mainHeader);
    await performAction('retrieveCYATableData', { name: 'check your answers table' });
    await performAction('validateCYA');
    await performAction('clickButton', checkYourAnswersGenApps.submitButton);
    await performAction('verifyApplicationSubmitted');
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Make an application');
  });
});
