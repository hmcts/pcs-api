import {
  createCaseApiData,
  createCaseEventTokenApiData,
  fetchPINsApiData,
  getCaseApiData,
  manageHearingApiData,
  submitCaseApiData
} from '@data/api-data';
import { initializeExecutor } from '@utils/controller';
import test, { expect } from '@playwright/test';
import axios from 'axios';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, home, user } from '@data/page-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { initializeCMExecutor, performAction, performValidation } from '@utils/controller-caseManagement';
import { allPartyDetails } from '@utils/actions/custom-actions/custom-actions-caseManagement';
import {
  addHearing,
  cancelHearing,
  checkYourAnswersCancelHearing,
  checkYourAnswersEditHearing,
  checkYourAnswersManageHearing,
  editHearing,
  manageHearing
} from "@data/page-data-figma/page-data-caseManagement-figma";
import {
  CaseManagementCommonUtils
} from "@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action";
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';

test.use({ storageState: undefined })

let submitPayload: ReturnType<typeof submitCaseApiData.submitCasePayloadCaseFileView>;

test.beforeEach(async ({ page, context }, testInfo) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  allPartyDetails.length = 0;
  submitPayload = submitCaseApiData.submitCasePayloadCaseFileView()
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitPayload });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
  await performAction('updatePaymentAPI');
  await test.step('Wait for claim issuance documents before starting Manage Hearing', async () => {
    const caseApi = axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    const pinsApi = axios.create(fetchPINsApiData.fetchPINSApiInstance());

    // These outputs are saved by the system events that advance the case revision.
    await expect.poll(async () => {
      const [{ data: caseDetails }, { data: pins }] = await Promise.all([
        caseApi.get<{ data: { allDocuments?: { value: { document_filename: string } }[] } }>(
          getCaseApiData.getCaseApiEndPoint()
        ),
        pinsApi.get<Record<string, unknown>>(fetchPINsApiData.fetchPINsApiEndPoint())
      ]);

      return {
        claimFormAttached: caseDetails.data.allDocuments?.some(
          ({ value }) => value.document_filename === 'Claim - Claimant 1.pdf'
        ) ?? false,
        defendantAccessCodes: Object.keys(pins).length
      };
    }, { timeout: VERY_LONG_TIMEOUT, intervals: [2000] }).toEqual({
      claimFormAttached: true,
      defendantAccessCodes: 1 + submitPayload.additionalDefendants.length
    });
  });
  await performAction('getCaseAPI', 'Link Solicitor');
  await performAction('getAllPartyDetails', {
    defendant1NameKnown: submitPayload.defendant1.nameKnown,
    additionalDefendants: submitPayload.addAnotherDefendant,
    payLoad: submitPayload
  });

  if (testInfo.title.includes('Edit a hearing') || testInfo.title.includes('Cancel a hearing')) {
    await performAction('manageHearingAPI', {
      data: manageHearingApiData.AddHearingPayload,
      email: user.hearingCenterAdmin.email,
      password: user.hearingCenterAdmin.password
    });
  }

  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.hearingCenterAdmin);
  await dismissCookieBanner(page, 'analytics');
  await performAction('navigateToSummaryPage');
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Case management - Case Worker Manage Hearing @nightly', async () => {
  test('Case management - Case Worker Edit a hearing @CM @regression', async () => {
    let date = CaseManagementCommonUtils.getRandomDate(editHearing.dateTypeUserInput, 'dateTime');
    await performAction('selectAnEvent', { eventType: caseSummary.manageHearing });
    await performValidation('mainHeader', manageHearing.mainHeader);
    await performAction('selectManageHearing', {
      question: manageHearing.doYouWantToAddQuestion,
      option: manageHearing.editAHearingRadioOption,
      submitPayload: submitPayload,
      nextPage: editHearing.mainHeader
    });
    await performAction('editHearing', {
      typeOfHearingQuestion: editHearing.whichTypeOfHearingQuestion,
      option: editHearing.possessionFirstHearingRadioOption,
      hearingNoticeLabel: editHearing.wordingForHearingNoticeLabel,
      dropDownInput: editHearing.ADJDropDownInput,
      whenHearingQuestion: editHearing.whenHearingQuestion,
      date: date,
      daysLabel: editHearing.daysTextLabel,
      hourLabel: editHearing.hoursTextLabel,
      minutesLabel: editHearing.minutesTextLabel,
      hearingNotesLabel: editHearing.hearingNotesLabel,
      hearingNotesInput: editHearing.hearingNotesTextInput,
      hearingNotesQuestion: editHearing.hearingNotesNeededQuestion,
      option2: editHearing.yesRadioOption,
      hearingWithoutNoticeQuestion: editHearing.hearingWithoutNoticeHiddenQuestion,
      option3: editHearing.noHiddenRadioOption,
      additionalInformationLabel: editHearing.enterAnyAdditionalInformationTextLabel,
      input: editHearing.additionalInformationTextInput,
      submitPayload: submitPayload,
      nextPage: checkYourAnswersEditHearing.mainHeader
    });
    await performAction('clickButton', checkYourAnswersEditHearing.submitButton);
    await performAction('confirmHearingEdited', { submitPayload: submitPayload });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage hearing');
  })

  test('Case management - Case Worker Cancel a hearing @CM @regression', async () => {
    await performAction('selectAnEvent', { eventType: caseSummary.manageHearing });
    await performValidation('mainHeader', manageHearing.mainHeader);
    await performAction('errorValidationManageHearing', manageHearing.errorValidation);
    await performAction('selectManageHearing', {
      question: manageHearing.doYouWantToAddQuestion,
      option: manageHearing.cancelAHearingRadioOption,
      submitPayload: submitPayload,
      nextPage: cancelHearing.mainHeader
    });
    await performAction('errorValidationCancelHearing', cancelHearing.errorValidation);
    await performAction('cancelHearing', {
      label: cancelHearing.enterReasonForCancellationLabel,
      input: cancelHearing.reasonForCancellationTextInput,
      submitPayload: submitPayload,
      nextPage: manageHearing.mainHeader
    });
    await performAction('clickButton', checkYourAnswersCancelHearing.submitButton);
    await performAction('confirmHearingCancelled', { submitPayload: submitPayload });
    await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage hearing');
  });

  test(`Case management - As a Case Worker Add a hearing with an option to notify all parties`,
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8002` },
        { type: 'ac', description: 'AC1 , AC2' },
      ],
    }, async () => {

      const date = CaseManagementCommonUtils.getRandomDate(addHearing.dateTypeHiddenUserInput, 'dateTime');
      const typeOfHearing = addHearing.typeOfHearingOption[0];
      const defendantLength = allPartyDetails.length - 1;

      await test.step(`Given the user has selected the Manage Hearing event`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.manageHearing });
        await performValidation('mainHeader', addHearing.mainHeader);
      });

      await test.step(`When the user validates and completes the Add a Hearing form`, async () => {
        await performAction('errorValidationEnterAddAHearingPage', addHearing.errorValidation);
        await performAction('addAHearing', {
          hearingQuestion: addHearing.typeOfHearingQuestion, option: typeOfHearing,
          wordingQuestion: addHearing.wordingForHearingNoticeTextLabel, option1: addHearing.wordingForHearingHiddenOption,
          whenIsHearingLabel: addHearing.whenIsTheHearingQuestion,
          date: date,
          daysLabel: addHearing.daysTextLabel,
          hoursLabel: addHearing.hoursTextLabel,
          minsLabel: addHearing.minutesTextLabel,
          hearingNotesLabel: addHearing.hearingNotesTextLabel,
          hearingNotesInput: addHearing.hearingNotesTextInput,
          noticeQuestion: addHearing.hearingNoticeQuestion, option2: addHearing.hearingNoticeYesRadioOption,
          withoutNoticeQuestion: addHearing.hearingWithOutNoticeHiddenQuestion, option3: addHearing.hearingNoticeNoRadioOption,
          additionalInfoLabel: addHearing.enterAdditionalInfoTextLabel,
          additionalInfoInput: addHearing.enterAdditionalInfoTextInput,
          submitPayload: submitPayload,
          nextPage: checkYourAnswersManageHearing.mainHeader
        });
        await performAction('clickButton', checkYourAnswersManageHearing.submitButton);
      });

      await test.step(`Then the hearing is added successfully`, async () => {
        await performAction('confirmAddHearing', { submitPayload: submitPayload });
        await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage hearing');
      });

      await test.step(`And the hearing document is available in the Orders and Notice of Hearings folder`, async () => {
        await performAction('clickTab', home.caseFileView);
        await performAction('validateCaseFileViewFolders', home.caseFileFolders);
        await performAction('validateCaseFileViewIndividualFolder', {
          folder: 'Orders and Notice of Hearings',
          submitPayload: submitPayload,
          caseWorkerHearing: [...CaseManagementCommonUtils.getHearingNoticeFileDetails('Defendant', defendantLength, 1), ...CaseManagementCommonUtils.getHearingNoticeFileDetails('Claimant', 1, 1)],
        });
      })
    })

  test('Case management - As a Case Worker Add multiple hearings with an option not to notify all parties',
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-8002` },
        { type: 'ac', description: 'AC2' },
      ],
    }, async () => {
      const date = CaseManagementCommonUtils.getRandomDate(addHearing.dateTypeHiddenUserInput, 'dateTime');
      const party = allPartyDetails[0];
      const typeOfHearing = addHearing.typeOfHearingOption[1];

      await test.step(`Given the user has selected the Manage Hearing event`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.manageHearing });
        await performValidation('mainHeader', addHearing.mainHeader);
      });

      await test.step(`When the user completes the Add a Hearing form`, async () => {
        await performAction('addAHearing', {
          hearingQuestion: addHearing.typeOfHearingQuestion, option: typeOfHearing,
          wordingQuestion: addHearing.wordingForHearingNoticeTextLabel, option1: addHearing.wordingForHearingHiddenOption,
          whenIsHearingLabel: addHearing.whenIsTheHearingQuestion,
          date: date,
          daysLabel: addHearing.daysTextLabel,
          hoursLabel: addHearing.hoursTextLabel,
          minsLabel: addHearing.minutesTextLabel,
          hearingNotesLabel: addHearing.hearingNotesTextLabel,
          hearingNotesInput: addHearing.hearingNotesTextInput,
          noticeQuestion: addHearing.hearingNoticeQuestion, option2: addHearing.hearingNoticeYesRadioOption,
          withoutNoticeQuestion: addHearing.hearingWithOutNoticeHiddenQuestion, option3: addHearing.hearingNoticeYesRadioOption,
          whoShouldReceiveNoticeQuestion: addHearing.whoShouldReceiveHiddenQuestion, option4: party,
          additionalInfoLabel: addHearing.enterAdditionalInfoTextLabel,
          additionalInfoInput: addHearing.enterAdditionalInfoTextInput,
          submitPayload: submitPayload,
          nextPage: checkYourAnswersManageHearing.mainHeader
        });
        await performAction('clickButton', checkYourAnswersManageHearing.submitButton);
      });

      await test.step(`Then the hearing is added successfully`, async () => {
        await performAction('confirmAddHearing', { submitPayload: submitPayload });
        await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage hearing');
      });
      const sequenceOne = CaseManagementCommonUtils.getHearingNoticeFileDetails('Defendant', 1, 1)
      await test.step(`And the hearing document is available in the Orders and Notice of Hearings folder`, async () => {

        await performAction('clickTab', home.caseFileView);
        await performAction('validateCaseFileViewFolders', home.caseFileFolders);
        await performAction('validateCaseFileViewIndividualFolder', {
          folder: 'Orders and Notice of Hearings',
          submitPayload: submitPayload,
          caseWorkerHearing: [...sequenceOne]
        });
      });
      CYAStore.getInstance().clearAll();

      await test.step(`Given the user has selected the Manage Hearing event`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.manageHearing });
        await performValidation('mainHeader', addHearing.mainHeader);
      });

      await test.step(`When the user adds one more Hearing`, async () => {
        await performAction('selectManageHearing', {
          question: manageHearing.doYouWantToAddQuestion,
          option: manageHearing.addAHearingRadioOption,
          submitPayload: submitPayload,
          nextPage: addHearing.mainHeader
        });
        await performAction('addAHearing', {
          hearingQuestion: addHearing.typeOfHearingQuestion, option: typeOfHearing,
          wordingQuestion: addHearing.wordingForHearingNoticeTextLabel, option1: addHearing.wordingForHearingHiddenOption,
          whenIsHearingLabel: addHearing.whenIsTheHearingQuestion,
          date: date,
          daysLabel: addHearing.daysTextLabel,
          hoursLabel: addHearing.hoursTextLabel,
          minsLabel: addHearing.minutesTextLabel,
          hearingNotesLabel: addHearing.hearingNotesTextLabel,
          hearingNotesInput: addHearing.hearingNotesTextInput,
          noticeQuestion: addHearing.hearingNoticeQuestion, option2: addHearing.hearingNoticeYesRadioOption,
          withoutNoticeQuestion: addHearing.hearingWithOutNoticeHiddenQuestion, option3: addHearing.hearingNoticeYesRadioOption,
          whoShouldReceiveNoticeQuestion: addHearing.whoShouldReceiveHiddenQuestion, option4: party,
          additionalInfoLabel: addHearing.enterAdditionalInfoTextLabel,
          additionalInfoInput: addHearing.enterAdditionalInfoTextInput,
          submitPayload: submitPayload,
          nextPage: checkYourAnswersManageHearing.mainHeader
        });
        await performAction('clickButton', checkYourAnswersManageHearing.submitButton);
      });

      await test.step(`Then the hearing is added successfully`, async () => {
        await performAction('confirmAddHearing', { submitPayload: submitPayload });
        await performValidation('bannerAlert', 'Case #.* has been updated with event: Manage hearing');
      });

      await test.step(`And the additional hearing document is available in the Orders and Notice of Hearings folder`, async () => {
        await performAction('clickTab', home.caseFileView);
        await performAction('validateCaseFileViewFolders', home.caseFileFolders);
        await performAction('validateCaseFileViewIndividualFolder', {
          folder: 'Orders and Notice of Hearings',
          submitPayload: submitPayload,
          caseWorkerHearing: [...sequenceOne, ...CaseManagementCommonUtils.getHearingNoticeFileDetails('Defendant', 1, 2)],
        });
      });
    });
});
