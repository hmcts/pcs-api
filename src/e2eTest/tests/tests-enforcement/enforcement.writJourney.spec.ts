import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { confirmYourPayment, enterPaymentDetails, serviceRequest } from '@data/index.selector';
import { yourHCEO } from '@data/page-data/page-data-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {
  checkYourAnswersEnforcement,
  cannotApplyForWritInfo,
  changeNameAddress,
  confirmHCEOfficer,
  defendantInBreathingSpace,
  enforcementApplication,
  languageUsed, missedPayments,
  nameAndAddressForEviction, statementOfTruth, caseSummary,
  hCEOfficerDetails, payTheClaimFeeConfirm, theNICEWillChoose,
} from '@data/index.selector.enforcement';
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

  payClaimFeeWrit = payTheClaimFeeConfirm(test.info().title);
  sotWrit = statementOfTruth(test.info().title);

  if (process.env.RUN_E2E_IN_WELSH === 'true') {
    await performAction('clickButton', home.cymraegLink);
    // Switching language can reload the case on its first tab, so select Summary again
    await performAction('clickTab', caseSummary.mainHeader);
  }

  await performValidation('mainHeader', caseSummary.mainHeader);
  await expect(page.getByRole('combobox', { name: caseSummary.nextStepEventList })).toBeVisible({
    timeout: VERY_LONG_TIMEOUT,
  });
  const goButton = page.getByRole('button', { name: caseSummary.go, exact: true });
  await expect(goButton).toBeVisible({ timeout: VERY_LONG_TIMEOUT });
  await page.locator('.spinner-container').waitFor({ state: 'detached' });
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
  test('Writ - Apply for a Writ of Possession - Have you hired HCEO [Yes] - Repayment [SOME] - ClaimantSOT @WelshEnabled',
    {
      tag: ['@enforcement', '@regression','@writ'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-3816` },
        { type: 'ac', description: 'AC1, AC2' },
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
          label1: enforcementApplication.warrantFeeValidationLabelHidden,
          text1: enforcementApplication.warrantFeeValidationTextHidden,
          label2: enforcementApplication.writFeeValidationLabelHidden,
          text2: enforcementApplication.writFeeValidationTextHidden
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

      await test.step(`The user provides breathing space information`, async () => {
        await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.noRadioOption,
          nextPage: missedPayments.mainHeader
        });
      });

      await test.step(`The user provides missed payment details`, async () => {
        await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
        await performAction('missedPayments', {
          option: missedPayments.yesRadioOption,
          nextPage: confirmHCEOfficer.mainHeader
        });
      });

      await test.step(`Then the user selects HCEO`, async () => {
        await performAction('errorValidationConfirmHCEOHiredPage', confirmHCEOfficer.errorValidation);
        await performAction('selectHaveHiredHCEO', {
          question: confirmHCEOfficer.haveYouHiredHCEOQuestion,
          option: confirmHCEOfficer.yesRadioOption,
          nextPage: hCEOfficerDetails.mainHeader
        });
      });

      await test.step(`Then the user provide name of HCEO`, async () => {
        await performValidation('mainHeader', hCEOfficerDetails.mainHeader);
        await performAction('errorValidationYourHCEOPage', yourHCEO.errorValidation);
        await performAction('nameYourHCEO', {
          label: hCEOfficerDetails.nameOfYourHCEOTextLabel,
          input: hCEOfficerDetails.nameOfYourHCEOTextInput,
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

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, Welsh Language and Legal Representative Statement of Truth @enforcement @regression @WelshEnabled', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.writOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationLabelHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationLabelHidden,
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

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, English and Welsh Language, and Claimant Statement of Truth - ClaimantSOT @enforcement @WelshEnabled', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.writOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationLabelHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationLabelHidden,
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
      headerName: payClaimFeeWrit.mainHeader,
      applicationType: enforcementApplication.writOfPossessionRadioOption,
      feePayText: payClaimFeeWrit.payHMCTSTextLabel,
      payLink: payClaimFeeWrit.payYourApplicationFeeLink,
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

  test('Writ - As a Claimant I receive an error message when the claim is not transferred to the High Court for a "Writ of Possession Application" @enforcement @WelshEnabled', async () => {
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
    // The page content is first checked straight after the click, which can be before the error is shown;
    // check it again now that the error is on screen
    await performValidation('autoValidatePageContent');
  });

  test('Writ - As a Claimant I apply for a "Writ of Possession" through the General Application journey @enforcement @WelshEnabled', {
    annotation: {
      type: 'issue',
      description: 'General application journey is a placeholder for now, this test will be fully etched out when this is ready to be developed',
    },
  },
    async () => {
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
        option1: enforcementApplication.yesRadioOptionHidden,
        nextPage: nameAndAddressForEviction.mainHeader
      });
      await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.noRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: changeNameAddress.mainHeader,
        journey: enforcementApplication.writOfPossessionRadioOption
      });
      await performValidation('mainHeader', changeNameAddress.mainHeader);
      await performAction('clickButton', changeNameAddress.continueButton);
      await performValidation('errorMessage', { header: changeNameAddress.eventCouldNotBeCreatedErrorMessageHeader, message: changeNameAddress.errMessageDynamic });

      await performAction('clickLinkAndVerifyNewTabTitle', changeNameAddress.askTheJudgeParagraph, chooseAnApplication.mainHeaderNewTab);
  });
});
