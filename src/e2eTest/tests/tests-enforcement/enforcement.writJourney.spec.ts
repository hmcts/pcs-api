import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { confirmYourPayment, enterPaymentDetails, serviceRequest } from '@data/page-data';
import {
  yourHCEO,
  theNICEWillChoose
} from '@data/page-data/page-data-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { payTheClaimFeeConfirm } from '@data/page-data-figma/page-data-enforcement-figma/payTheClaimFeeConfirm.page.data';
import {
  checkYourAnswersEnforcement,
  cannotApplyForWritInfo,
  changeNameAddress,
  confirmHCEOfficer,
  defendantInBreathingSpace,
  enforcementApplication,
  languageUsed, missedPayments,
  nameAndAddressForEviction, statementOfTruth, caseSummary,
  breathingSpaceNotSureWrit,
  uploadStatement,
  generalApplication,
} from '@data/index.selector.enforcement';
import { confirm } from '@data/page-data-figma/page-data-enforcement-figma/confirm.page.data';
import {home} from "@data/page-data-cy";
import { chooseAnApplication } from '@data/index.selector.genApps';

let payClaimFeeWrit: ReturnType<typeof payTheClaimFeeConfirm>;
let sotWrit: ReturnType<typeof statementOfTruth>;
test.beforeEach(async ({ page }, testInfo) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();

  if (testInfo.title.includes('@noDefendants')) {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadNoDefendants() });
    await performAction('getDefendantDetails', {
      defendant1NameKnown: submitCaseApiData.submitCasePayloadNoDefendants().defendant1.nameKnown,
      additionalDefendants: submitCaseApiData.submitCasePayloadNoDefendants().addAnotherDefendant,
      payLoad: submitCaseApiData.submitCasePayloadNoDefendants()
    });
  } else if (testInfo.title.includes('@onlyMain')) {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadOnlyMain });
    await performAction('getDefendantDetails', {
      defendant1NameKnown: submitCaseApiData.submitCasePayloadOnlyMain.defendant1.nameKnown,
      additionalDefendants: submitCaseApiData.submitCasePayloadOnlyMain.addAnotherDefendant,
      payLoad: submitCaseApiData.submitCasePayloadOnlyMain
    });
  } else {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
    await performAction('getDefendantDetails', {
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
      payLoad: submitCaseApiData.submitCasePayload()
    });
  }
  await performAction('updatePaymentAPI');
  if (process.env.RUN_E2E_IN_WELSH === 'true') {
    // Switch to Welsh on the case list, not on the case page: Cymraeg saves its cookie for the current path, and from the case
    // page that cookie misses other case URLs (e.g. the Gen App page that "Ask the judge" opens in a new tab). The saved login
    // state also holds exui-preferred-language=en for the whole site, so clear it first, as in a fresh browser.
    await page.context().clearCookies({ name: 'exui-preferred-language' });
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases`);
    await performAction('clickButton', home.cymraegLink);
  }
  // Login and cookie consent are handled globally via storageState in global-setup.config.ts
  await performAction(
    'navigateToUrl',
    `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`
  );

  await expect(async () => {
    await page.waitForURL(
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`,
      { waitUntil: 'domcontentloaded' }
    );
  }).toPass({
    timeout: VERY_LONG_TIMEOUT,
  });

  await page.waitForLoadState();

  await performValidation('mainHeader', caseSummary.mainHeader);
  await expect(page.getByRole('combobox', { name: caseSummary.nextStepEventList })).toBeVisible({
    timeout: VERY_LONG_TIMEOUT,
  });
  const goButton = page.getByRole('button', { name: caseSummary.go, exact: true });
  await expect(goButton).toBeVisible({ timeout: VERY_LONG_TIMEOUT });
  await page.locator('.spinner-container').waitFor({ state: 'detached' });
  payClaimFeeWrit = payTheClaimFeeConfirm(test.info().title);
  sotWrit = statementOfTruth(test.info().title);
});

test.afterEach(async () => {
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Enforcement - Writ of Possession] @nightly', async () => {
  test('Writ - Apply for a Writ of Possession - Have you hired HCEO [Yes] - Repayment [SOME] - ClaimantSOT',
    {
      tag: ['@enforcement', '@WelshEnabled', '@regression','@writ'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-3816` },
        { type: 'ac', description: 'AC1, AC2' },
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'HDPI-9502 AC01, AC02, AC08, AC09, AC11 (Welsh pass, @WelshEnabled). Fee amounts are matched as £ patterns because they come from the fees register. Out of scope: missed payments No path (HDPI-9685) and statement of truth pages (HDPI-9687). Known Welsh issue: warrant of restitution text not verified (tracker row 111). AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
      ],
    },
    async () => {
      await test.step(`Given the user has selected Enforce the order event`, async () => {
        await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
        await performAction('clickButton', caseSummary.go);
      });

      await test.step(`When the user validates the writ or warrant fee amount`, async () => {
        await performValidation('mainHeader', enforcementApplication.mainHeader);
        await performAction('validateWritOrWarrantFeeAmount', {
          journey: enforcementApplication.writOfPossessionRadioOption,
          type: enforcementApplication.summaryWritOrWarrantLink,
          label1: enforcementApplication.warrantFeeValidationParagraphHidden,
          text1: enforcementApplication.warrantFeeValidationTextHidden,
          label2: enforcementApplication.writFeeValidationParagraphHidden,
          text2: enforcementApplication.writFeeValidationTextHidden
        });
      });

      await test.step(`And the user validates the warrant or writ hint text and the Get quote from Bailiff link (HDPI-9502 AC01)`, async () => {
        await performAction('validateGetQuoteFromBailiffLink', {
          type: enforcementApplication.summaryWritOrWarrantLink,
          newPage: enforcementApplication.hceoPageTitleHidden,
          hiddenElements: [
            { elementType: 'paragraph', text: enforcementApplication.youCanUseParagraphHidden },
            { elementType: 'h2.govuk-heading-s', text: enforcementApplication.ifYouChooseParagraphHidden },
            { elementType: 'listItem', text: enforcementApplication.itsFreeListItemHidden },
            { elementType: 'h2.govuk-heading-s', text: enforcementApplication.ifyouAskJudgeForAWritParagraphHidden },
            { elementType: 'paragraph', text: enforcementApplication.youNeedToParagraphHidden },
            { elementType: 'listItem', text: enforcementApplication.applyToTransferEnforcementHiddenListItem },
            { elementType: 'listItem', text: enforcementApplication.askTheJudgeForAWritHiddenListItem },
            { elementType: 'listItem', text: enforcementApplication.hireAPrivateListHidden },
            { elementType: 'p', text: enforcementApplication.theyUsuallyChargeByTheHourListItemHidden },
            { elementType: `a[href="${enforcementApplication.quoteFromBailiffLinkHrefHidden}"][target="_blank"]`, text: enforcementApplication.quoteFromBailiffLinkHidden },
            { elementType: 'h2.govuk-heading-s', text: enforcementApplication.theAdditionalEvidenceParagraphHidden },
            { elementType: 'paragraph', text: enforcementApplication.youllNeedToProvideReasonsParagraphHidden },
            { elementType: 'paragraph', text: enforcementApplication.theJudgeWillConsiderParagraphHidden },
            { elementType: 'paragraph', text: enforcementApplication.youCanContactALawyerParagraphHidden },
          ],
        });
      });

      await test.step(`And the user selects the application type`, async () => {
        await performAction('expandSummary', enforcementApplication.summarySaveApplicationLink);
        await performAction('errorValidationYourApplicationPage', enforcementApplication.errorValidation);
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.writOfPossessionRadioOption,
          question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
          question2: enforcementApplication.genAppSuccessfulQuestionHidden,
          option1: enforcementApplication.yesRadioOptionHidden,
          nextPage: nameAndAddressForEviction.mainHeader
        });
      });

      await test.step(`Then the user selects the defendant name and address for eviction`, async () => {
        await performAction('errorValidationNameAndAddressForEvictionPage', nameAndAddressForEviction.errorValidation);
        await performAction('selectNameAndAddressForEviction', {
          journey: enforcementApplication.writOfPossessionRadioOption,
          question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
          option: nameAndAddressForEviction.yesRadioOption,
          defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
          nextPage: defendantInBreathingSpace.mainHeader
        });
      });

      await test.step(`The user provides breathing space information (HDPI-9502 AC02)`, async () => {
        await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.noRadioOption,
          nextPage: missedPayments.mainHeader
        });
      });

      await test.step(`The user provides missed payment details (HDPI-9502 AC08)`, async () => {
        await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
        await performAction('missedPayments', {
          option: missedPayments.yesRadioOption,
          nextPage: uploadStatement.mainHeader
        });
      });

      await test.step(`And the user continues from the upload statement page (HDPI-9502 AC09)`, async () => {
        await performAction('uploadStatement', {
          continueButton: uploadStatement.continueButton,
          nextPage: confirmHCEOfficer.mainHeader
        });
      });

      await test.step(`Then the user selects HCEO`, async () => {
        await performAction('errorValidationConfirmHCEOHiredPage', confirmHCEOfficer.errorValidation);
        await performAction('selectHaveHiredHCEO', {
          question: confirmHCEOfficer.haveYouHiredHCEOQuestion,
          option: confirmHCEOfficer.yesRadioOption,
          nextPage: yourHCEO.mainHeader
        });
      });

      await test.step(`Then the user provide name of HCEO`, async () => {
        await performValidation('mainHeader', yourHCEO.mainHeader);
        await performAction('errorValidationYourHCEOPage', yourHCEO.errorValidation);
        await performAction('nameYourHCEO', {
          label: yourHCEO.nameOfYourHCEOTextLabel,
          input: yourHCEO.nameOfYourHCEOTextInput,
          nextPage: languageUsed.mainHeader
        });
      });
      await performAction('errorValidationLanguageUsedPage', languageUsed.errorValidation);
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: sotWrit.mainHeader
      });
      await performAction('errorValidationSOTWritPage', sotWrit.errorValidation);
      await test.step(`Then enter the details on the SOT page, verify the CYA page`, async () => {
        await performAction('selectStatementOfTruthWrit', {
          question: sotWrit.completedByParagraph,
          option: sotWrit.claimantRadioOption,
          option1: sotWrit.iCertifyCheckboxDynamic,
          label: sotWrit.fullNameHiddenTextLabel,
          input: sotWrit.fullNameHiddenTextInput,
          label1: sotWrit.positionOrOfficeHeldHiddenTextLabel,
          input1: sotWrit.positionOrOfficeHeldHiddenTextInput,
          label2: sotWrit.nameOfFirmHiddenTextLabel,
          input2: sotWrit.nameOfFirmHiddenTextInput,
          nextPage: checkYourAnswersEnforcement.mainHeader,
          iBelieveCheckBox: sotWrit.clarificationLabelThreeList,
          continueButton: sotWrit.continueButton
        });
      });

      await test.step(`And continue to the pay the claim fee page`, async () => {
        await performAction('continueFromCYAPage', {
          nextPage: payClaimFeeWrit.mainHeader
        });
      });

      await test.step(`And verify the pay the claim fee page content`, async () => {
        await performAction('selectPayClaimFee', {
          payText: payClaimFeeWrit.payHMCTSTextLabel,
          link: payClaimFeeWrit.payYourApplicationFeeLink
        });
      });

    });

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, Welsh Language and Legal Representative Statement of Truth @enforcement @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.writOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.writOfPossessionRadioOption,
      question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      question2: enforcementApplication.genAppSuccessfulQuestionHidden,
      option1: enforcementApplication.yesRadioOptionHidden,
      nextPage: nameAndAddressForEviction.mainHeader
    });
    await performAction('selectNameAndAddressForEviction', {
      question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
      option: nameAndAddressForEviction.yesRadioOption,
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      nextPage: defendantInBreathingSpace.mainHeader,
      journey: enforcementApplication.writOfPossessionRadioOption
    });
    await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.noRadioOption, nextPage: missedPayments.mainHeader});
    await performAction('missedPayments', {option: missedPayments.noRadioOption, nextPage: confirmHCEOfficer.mainHeader});
    await performAction('selectHaveHiredHCEO', {
      question: confirmHCEOfficer.haveYouHiredHCEOQuestion,
      option: confirmHCEOfficer.noRadioOption,
      nextPage: theNICEWillChoose.mainHeader
    });
    await performAction('clickButton', theNICEWillChoose.continueButton);
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.welshRadioOption,
      nextPage: sotWrit.mainHeader
    });
    await performAction('selectStatementOfTruthWrit', {
      question: sotWrit.completedByParagraph,
      option: sotWrit.claimantLegalRepresentativeRadioOption,
      option1: sotWrit.iCertifyCheckboxDynamic,
      label: sotWrit.fullNameHiddenTextLabel,
      input: sotWrit.fullNameHiddenTextInput,
      label1: sotWrit.nameOfFirmHiddenTextLabel,
      input1: sotWrit.nameOfFirmHiddenTextInput,
      label2: sotWrit.positionOrOfficeHeldHiddenTextLabel,
      input2: sotWrit.positionOrOfficeHeldHiddenTextInput,
      nextPage: checkYourAnswersEnforcement.mainHeader,
      claimantBelieveCheckBox: sotWrit.clarificationLabelThreeList,
      continueButton: sotWrit.continueButton,
    });
  });

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, English and Welsh Language, and Claimant Statement of Truth - ClaimantSOT @enforcement', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.writOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.writOfPossessionRadioOption,
      question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      question2: enforcementApplication.genAppSuccessfulQuestionHidden,
      option1: enforcementApplication.yesRadioOptionHidden,
      nextPage: nameAndAddressForEviction.mainHeader
    });
    await performAction('selectNameAndAddressForEviction', {
      question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
      option: nameAndAddressForEviction.yesRadioOption,
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      nextPage: defendantInBreathingSpace.mainHeader,
      journey: enforcementApplication.writOfPossessionRadioOption
    });
    await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.noRadioOption, nextPage: missedPayments.mainHeader});
    await performAction('missedPayments', {option: missedPayments.noRadioOption, nextPage: confirmHCEOfficer.mainHeader});
    await performAction('selectHaveHiredHCEO', {
      question: confirmHCEOfficer.haveYouHiredHCEOQuestion,
      option: confirmHCEOfficer.noRadioOption,
      nextPage: theNICEWillChoose.mainHeader
    });
    await performAction('clickButton', theNICEWillChoose.continueButton);
    await performValidation('mainHeader', languageUsed.mainHeader);
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.englishAndWelshRadioOption,
      nextPage: sotWrit.mainHeader
    });
    await performAction('selectStatementOfTruthWrit', {
      question: sotWrit.completedByParagraph,
      option: sotWrit.claimantRadioOption,
      option1: sotWrit.iCertifyCheckboxDynamic,
      label: sotWrit.fullNameHiddenTextLabel,
      input: sotWrit.fullNameHiddenTextInput,
      label1: sotWrit.positionOrOfficeHeldHiddenTextLabel,
      input1: sotWrit.positionOrOfficeHeldHiddenTextInput,
      label2: sotWrit.nameOfFirmHiddenTextLabel,
      input2: sotWrit.nameOfFirmHiddenTextInput,
      nextPage: checkYourAnswersEnforcement.mainHeader,
      iBelieveCheckBox: sotWrit.clarificationLabelThreeList,
      continueButton: sotWrit.continueButton,
    });
    await performAction('clickButton', checkYourAnswersEnforcement.submitApplication);
    await performAction('payEnforcementFee', {
      headerName: confirm.mainHeader,
      applicationType: enforcementApplication.writOfPossessionRadioOption,
      feePayText: confirm.pay82ApplicationFeeParagraph,
      payLink: confirm.payYourApplicationFeeLink,
      serviceTab: caseSummary.serviceRequestTab
    });
    await performAction('selectPaymentByCard', {
      amountLabel: serviceRequest.amountToPayLabel,
      payByOption: serviceRequest.payByCardRadioOption,
      continueButton: serviceRequest.continueButton
    });
    await performValidation('mainHeader', enterPaymentDetails.mainHeader);
    await performAction('enterPaymentDetails', {
      cardInput: enterPaymentDetails.cardNoInputText,
      monthInput: enterPaymentDetails.monthTextInput,
      yearInput: enterPaymentDetails.yearTextInput,
      nameInput: enterPaymentDetails.nameOnCardTextInput,
      cardSecInput: enterPaymentDetails.cardSecurityCodeTextInput,
      address1Input: enterPaymentDetails.addressLine1TextInput,
      address2Input: enterPaymentDetails.addressLine2TextInput,
      townInput: enterPaymentDetails.TownOrCityTextInput,
      countryInput: enterPaymentDetails.countryTextInput,
      postCodeInput: enterPaymentDetails.postcodeTextInput,
      emailInput: enterPaymentDetails.emailTextInput
    });
    await performValidation('mainHeader', confirmYourPayment.mainHeader);
    await performAction('clickButton', confirmYourPayment.confirmButton);
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
  });

  test('Writ - As a Claimant I receive an error message when the claim is not transferred to the High Court for a "Writ of Possession Application" @enforcement', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.writOfPossessionRadioOption,
      question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      question2: enforcementApplication.genAppSuccessfulQuestionHidden,
      option1: enforcementApplication.noRadioOptionHidden,
      nextPage: cannotApplyForWritInfo.mainHeader
    });
    await performAction('clickButton', cannotApplyForWritInfo.continueButton);
    await performValidation('errorMessage', { header: cannotApplyForWritInfo.errorMessageHeader, message: cannotApplyForWritInfo.errMessage });
  });

  test('Writ - Change name and address: claimant needs permission from a judge and cannot continue past the general application page', {
    tag: ['@enforcement', '@WelshEnabled', '@regression', '@writ'],
    annotation: [
      { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
      { type: 'ac', description: 'AC10, AC11 (Welsh pass, @WelshEnabled). Welsh: tracker row 106 (judge permission page body, subheadings, warning and Ask the judge link shown in English) is an accepted translation limitation; the Welsh test data expects the app\'s English text for those items. AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
    ],
  },
    async () => {
      await test.step('Given the claimant starts a writ of possession application (HDPI-9502 AC10)', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplication.mainHeader
        });
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.writOfPossessionRadioOption,
          question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
          question2: enforcementApplication.genAppSuccessfulQuestionHidden,
          option1: enforcementApplication.yesRadioOptionHidden,
          nextPage: nameAndAddressForEviction.mainHeader
        });
      });
      await test.step('When the claimant says the name and address for the eviction are not correct (HDPI-9502 AC10)', async () => {
        await performAction('selectNameAndAddressForEviction', {
          journey: enforcementApplication.writOfPossessionRadioOption,
          question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
          option: nameAndAddressForEviction.noRadioOption,
          defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
          nextPage: changeNameAddress.mainHeader
        });
      });
      await test.step('Then the ask the judge link opens the make an application page in a new tab (HDPI-9502 AC10)', async () => {
        await performAction('clickLinkAndVerifyNewTabTitle', changeNameAddress.askTheJudgeLink, chooseAnApplication.mainHeader);
      });
      await test.step('And Continue goes to the general application page (HDPI-9502 AC10)', async () => {
        await performAction('youNeedPermissionFromAJudge', {
          continueButton: changeNameAddress.continueButton,
          nextPage: generalApplication.mainHeader
        });
      });
      await test.step('And the general application page shows the case details (HDPI-9502 AC10)', async () => {
        await performAction('validateGeneralApplicationPage');
      });
      await test.step('And the claimant cannot continue the application (HDPI-9502 AC10)', async () => {
        await performAction('clickButton', generalApplication.continueButton);
        await performValidation('errorMessage', {
          header: generalApplication.eventCouldNotBeCreatedErrorMessageHeader,
          message: generalApplication.errMessageDynamic
        });
      });
    });

  test('Writ - Breathing space: claimant who is not sure sees the not sure page and cannot continue',
    {
      tag: ['@enforcement', '@WelshEnabled', '@regression', '@writ'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC03, AC04, AC05, AC06, AC07, AC11 (Welsh pass, @WelshEnabled). AC06: the error stays in English in both languages (Welsh tracker row 109, agreed 22 Dec 2026). Welsh: tracker row 108 (writ not sure page body, subheadings and links shown in English) is an accepted translation limitation; the Welsh test data expects the app\'s English text for those items. AC05 in Welsh: Cancel returns to Partïon achos (case details, first tab) – confirmed expected behaviour by BA, 23 Dec 2026 (Welsh tracker row 110). English returns to Summary. AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
      ],
    },
    async () => {
      await test.step('Given the claimant reaches the breathing space page of a writ of possession application', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplication.mainHeader
        });
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.writOfPossessionRadioOption,
          question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
          question2: enforcementApplication.genAppSuccessfulQuestionHidden,
          option1: enforcementApplication.yesRadioOptionHidden,
          nextPage: nameAndAddressForEviction.mainHeader
        });
        await performAction('selectNameAndAddressForEviction', {
          journey: enforcementApplication.writOfPossessionRadioOption,
          question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
          option: nameAndAddressForEviction.yesRadioOption,
          defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
          nextPage: defendantInBreathingSpace.mainHeader
        });
      });
      await test.step(`When the claimant selects I'm not sure, then the not sure page is shown (AC03, AC04)`, async () => {
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.imNotSureRadioOption,
          nextPage: breathingSpaceNotSureWrit.mainHeader
        });
        await performAction('validateBreathingSpaceNotSurePage', {
          hiddenElements: [
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSureWrit.whatYouShouldDoParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSureWrit.ifTheInsolvencyServiceParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSureWrit.contactTheCourtByEmailParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSureWrit.contactTheCourtByTelParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSureWrit.ifTheInsolvencyServiceConfirmsParagraph },
            { elementType: `a[href="${breathingSpaceNotSureWrit.insolvencyServiceLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSureWrit.contactTheInsolvencyLink },
            { elementType: `a[href="${breathingSpaceNotSureWrit.findACourtLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSureWrit.findACourtLink },
            { elementType: `a[href="${breathingSpaceNotSureWrit.callChargesLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSureWrit.findOutAboutCallChargesLink },
          ],
        });
      });
      await test.step('And the three help links open in a new tab (AC04)', async () => {
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSureWrit.contactTheInsolvencyLink, breathingSpaceNotSureWrit.insolvencyServiceNewTabHeader);
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSureWrit.findACourtLink, breathingSpaceNotSureWrit.findACourtNewTabHeader);
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSureWrit.findOutAboutCallChargesLink, breathingSpaceNotSureWrit.callChargesNewTabHeader);
      });
      await test.step('And Previous returns to the breathing space page (AC07)', async () => {
        await performAction('clickButton', breathingSpaceNotSureWrit.previousButton);
        await performValidation('mainHeader', defendantInBreathingSpace.mainHeader);
      });
      await test.step('And Continue on the not sure page shows an error and the claimant cannot continue (AC06)', async () => {
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.imNotSureRadioOption,
          nextPage: breathingSpaceNotSureWrit.mainHeader
        });
        await performAction('clickButton', breathingSpaceNotSureWrit.continueButton);
        await performValidation('errorMessage', {
          header: breathingSpaceNotSureWrit.eventCouldNotBeCreatedErrorMessageHeader,
          message: breathingSpaceNotSureWrit.errorMessageDynamic
        });
      });
      await test.step('And Cancel returns to the case summary (AC05)', async () => {
        await performAction('clickButton', breathingSpaceNotSureWrit.cancelButton);
        if (process.env.RUN_E2E_IN_WELSH === 'true') {
          // Welsh: Cancel returns to Partïon achos – confirmed expected behaviour by BA (Tasnima), 23 Dec 2026, Welsh tracker row 110
          await performValidation('mainHeader', caseSummary.casePartiesHeader);
        } else {
          await performValidation('mainHeader', caseSummary.mainHeader);
        }
      });
    });
});
