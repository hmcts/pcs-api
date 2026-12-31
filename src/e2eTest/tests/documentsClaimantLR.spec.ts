import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performAction, performValidation } from '@utils/controller';
import test, { BrowserContext, expect, Page } from '@playwright/test';
import { user } from '@data/user-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { allPartyDetails, caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {
  caseSummary, checkYourAnswersUploadAdditionalDocs, confirmIfTheseDocumentsRelateToAnApplication,
  documentsUploadConfirm, home, isWelsh, uploadAdditionalDocumentsInformation, uploadYourDocuments
} from '@data/index.selector.lr';
import { home as welshHome } from '@data/page-data-cy';
import { waitForWelshSession } from '@utils/common/language.utils';
import { makeAnApplicationApiData } from "@data/api-data";
import { initializeCMExecutor } from "@utils/controller-caseManagement";
import { getCaseTypeId } from "@utils/common/caseType.utils";
import { FieldsStore } from '@utils/actions/custom-actions/recordAnsweredFields.action';
import { getFormattedDate } from '@utils/common/string.utils';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';


let uploadAdditionalDocumentsInformationCL: ReturnType<typeof uploadAdditionalDocumentsInformation>;
let genAppPayload: (id: string, name: string) => any;
let submitPayload : Record<string, any>;
test.beforeEach(async ({ page, context }, testInfo) => {
  initializeExecutor(page);
  initializeCMExecutor(page);
  FieldsStore.clear();

  const title = testInfo.title;
  const isMultiDef = title.toLowerCase().includes('multi def');
  submitPayload = isMultiDef ? submitCaseApiData.submitCasePayload() : submitCaseApiData.submitCasePayloadDefault();
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitPayload });
  await performAction('updatePaymentAPI');
  await performAction('getCaseAPI', 'Link Solicitor');

  await performAction('getAllPartyDetails', {
    defendant1NameKnown: submitPayload.defendant1.nameKnown,
    additionalDefendants: submitPayload.addAnotherDefendant,
    payLoad: submitPayload
  });

  if (title.includes('ADJOURN')) {
    genAppPayload = makeAnApplicationApiData.makeAnApplicationAdjournPayload;
  } else if (title.includes('SET_ASIDE')) {
    genAppPayload = makeAnApplicationApiData.makeAnApplicationstartSetAsidePayload;
  } else if (title.includes('SOMETHING_ELSE')) {
    genAppPayload = makeAnApplicationApiData.makeAnApplicationSomethingElseWithNoticePayload;
  } else if (title.includes('GENADJ_WITHOUT_NOTICE')) {
    genAppPayload = makeAnApplicationApiData.makeAnApplicationAdjournWithOutNoticePayload;
  }

  if (genAppPayload) {
    await performAction('makeAnApplicationAPI', {
      data: genAppPayload(defendantUserDetails[0].id, defendantUserDetails[0].name),
    });
  }
  await performAction('navigateToSummaryPage');
  if (isWelsh) {
    await performAction('clickButton', welshHome.cymraegLink);
    await waitForWelshSession(page);
  }
  uploadAdditionalDocumentsInformationCL = uploadAdditionalDocumentsInformation(test.info().title);
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();

});

test.describe('Claimant Legal Representative - Upload Documents- e2e Journey @nightly', async () => {

  test('Claimant LR Upload documents when GenApps submitted - Multi def - ADJOURN @regression', async () => {
    let docRelatedToOption = `${confirmIfTheseDocumentsRelateToAnApplication.relatedToAdjournRadioOptionHidden} ${getFormattedDate()}`;
    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[0];
    let appType = CaseManagementCommonUtils.getGenApplicationType(defendantUserDetails.length)[0];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, confirmIfTheseDocumentsRelateToAnApplication.mainHeader as string);
    await performAction('selectDocumentRelatingTo', {
      question: confirmIfTheseDocumentsRelateToAnApplication.doTheseDocumentsQuestion,
      option: docRelatedToOption,
      nextPage: uploadYourDocuments.mainHeader,
    });
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.rentStatementClaimantDropDownInput, fileName: fileName, description: uploadYourDocuments.rentStatementDropDownInput },
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Property documents',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName, ``, appType,`${partyType} ${partyIndex}`)
    });

  });

  test('Claimant LR Upload documents when GenApps submitted - SET_ASIDE', async () => {
    let docRelatedToOption = `${confirmIfTheseDocumentsRelateToAnApplication.relatedSetAsideHidden} ${getFormattedDate()}`;
    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[1];
    let appType = CaseManagementCommonUtils.getGenApplicationType(defendantUserDetails.length)[0];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, confirmIfTheseDocumentsRelateToAnApplication.mainHeader as string);
    await performAction('selectDocumentRelatingTo', {
      question: confirmIfTheseDocumentsRelateToAnApplication.doTheseDocumentsQuestion,
      option: docRelatedToOption,
      nextPage: uploadYourDocuments.mainHeader,
    });
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.rentStatementClaimantDropDownInput, fileName: fileName, description: uploadYourDocuments.rentStatementClaimantDropDownInput },
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Property documents',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName, '', appType,`${partyType} ${partyIndex}`)
    });

  });

  test('Claimant LR Upload documents when GenApps submitted - SOMETHING_ELSE Multi Def', async () => {
    let docRelatedToOption = `${confirmIfTheseDocumentsRelateToAnApplication.relatedToApplicationRadioOptionHidden} ${getFormattedDate()}`;
    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[1];
    let appType = CaseManagementCommonUtils.getGenApplicationType(defendantUserDetails.length)[0];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, confirmIfTheseDocumentsRelateToAnApplication.mainHeader as string);
    await performAction('selectDocumentRelatingTo', {
      question: confirmIfTheseDocumentsRelateToAnApplication.doTheseDocumentsQuestion,
      option: docRelatedToOption,
      nextPage: uploadYourDocuments.mainHeader,
    });
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.rentStatementClaimantDropDownInput, fileName: fileName, description: uploadYourDocuments.rentStatementDropDownInput },
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Property documents',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName, ``, appType,`${partyType} ${partyIndex}`)
    });
  });

  test('Claimant LR Upload documents for Claim or CounterClaim submitted - SOMETHING_ELSE', async () => {
    let docRelatedToOption = confirmIfTheseDocumentsRelateToAnApplication.noRadioOption;
    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[3];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, confirmIfTheseDocumentsRelateToAnApplication.mainHeader as string);
    await performAction('selectDocumentRelatingTo', {
      question: confirmIfTheseDocumentsRelateToAnApplication.doTheseDocumentsQuestion,
      option: docRelatedToOption,
      nextPage: uploadYourDocuments.mainHeader,
    });
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.witnessStatementDropDownInput, fileName: fileName, description: uploadYourDocuments.witnessStatementDropDownInput },
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Evidence',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName,``,``,`${partyType} ${partyIndex}`)
    });
  });

  test('Claimant LR Upload documents when GenApps not submitted - Single def @regression', async () => {

    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[1];
    let fileName1 = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[3];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, uploadYourDocuments.mainHeader as string);
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.rentStatementClaimantDropDownInput, fileName: fileName, description: uploadYourDocuments.rentStatementClaimantDropDownInput },
        { type: uploadYourDocuments.witnessStatementDropDownInput, fileName: fileName1, description: uploadYourDocuments.witnessStatementDropDownInput }
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Property documents',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName,``,``,`${partyType} ${partyIndex}`)
    });
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Evidence',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName1,``,``,`${partyType} ${partyIndex}`)
    });
  });

  test('Claimant LR Upload documents when GenApps submitted - Single def GENADJ_WITHOUT_NOTICE @regression', async ({ page, context }) => {
    let fileName = confirmIfTheseDocumentsRelateToAnApplication.uploadDocHiddenOption[5];
    let party = allPartyDetails[allPartyDetails.length - 1];
    const partyType = party.split(' - ')[1].split(' ')[0];
    const partyIndex = Number(party.split(' - ')[1].split(' ')[1]);
    await performAction('selectAnEvent', { eventType: caseSummary.uploadAdditionalDocuments });
    await performValidation('mainHeader', uploadAdditionalDocumentsInformationCL.mainHeader);
    await performAction('reTryOnCallBackError', uploadAdditionalDocumentsInformationCL.continueButton, uploadYourDocuments.mainHeader as string);
    await performAction('uploadAdditionalDocsLR', {
      documents: [
        { type: uploadYourDocuments.photographicEvidenceDropDownInput, fileName: fileName, description: uploadYourDocuments.photographicEvidenceDropDownInput },
      ]
    });
    await performValidation('mainHeader', checkYourAnswersUploadAdditionalDocs.mainHeader);
    await performAction('reTryOnCallBackError', checkYourAnswersUploadAdditionalDocs.submitButton, documentsUploadConfirm.mainHeader as string);
    await performAction('readDocumentsSubmit');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.uploadAdditionalDocuments}`);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Evidence',
      submitPayload: submitPayload,
      claimantLRUpload: CaseManagementCommonUtils.renameDocument(fileName,``,``,`${partyType} ${partyIndex}`)
    });
    CYAStore.getInstance().clearAll();
    await clearBrowserSession(page, context);
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
    const pages = page.context().pages();
    const firstTab = pages[0];
    await firstTab.bringToFront();
    await dismissCookieBanner(page, 'additional');
    await performAction('login', { email: user.defendantSolicitor.email, password: process.env.IDAM_PCS_USER_PASSWORD });
    await dismissCookieBanner(page, 'analytics');
    if (isWelsh) {
      await performAction('clickButton', welshHome.cymraegLink);
      await waitForWelshSession(page);
    }
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
    await performValidation('mainHeader', home.caseSummary);
    await performAction('clickTab', home.caseFileView);
    await performAction('validateCaseFileViewFolders', home.caseFileFolders);
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Evidence',
      submitPayload: submitPayload,
      defendantLRUpload: CaseManagementCommonUtils.renameDocument(fileName,``,``,`${partyType} ${partyIndex}`)
    });
    await performAction('validateCaseFileViewIndividualFolder', {
      folder: 'Applications',
      gaPayload: genAppPayload(defendantUserDetails[0].id, defendantUserDetails[0].name),
      defendantLRUpload : CaseManagementCommonUtils.getAllGenApplicationFiles(defendantUserDetails.length, `General Application`,`Defendant`),
    });
  });

});

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    localStorage.clear();
    sessionStorage.clear();
  });

  const storageInfo = await page.evaluate(() => ({
    localStorageLength: localStorage.length,
    sessionStorageLength: sessionStorage.length,
  }));

  const cookies = await context.cookies();
  expect(cookies, 'Checking if all the cookies have cleared').toHaveLength(0);
  expect(storageInfo.localStorageLength, 'Checking if local storage have cleared').toBe(0);
  expect(storageInfo.sessionStorageLength, 'Checking if session storage have cleared').toBe(0);

}

