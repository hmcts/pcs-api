import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { confirmYourPayment, enterPaymentDetails, serviceRequest } from '@data/page-data';
import {
  youCannotApplyForWrit,
  checkYourAnswers
} from '@data/page-data/page-data-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {
  breathingSpaceNotSureWrit,
  changeNameAddress,
  confirmHCEOfficer,
  defendantInBreathingSpace,
  enforcementApplication,
  generalApplication, hCEOfficerDetails,
  nameAndAddressForEviction,
  theNICEWillChoose,
  uploadStatement,
  languageUsed, missedPayments,
  nameAndAddressForEviction, statementOfTruth, statementOfTruthWrit,
} from '@data/index.selector.enforcement';
import { caseSummary } from '@data/page-data-figma/page-data-enforcement-figma';
import { confirm } from '@data/page-data-figma/page-data-enforcement-figma/confirm.page.data';
import {home} from "@data/page-data-cy";

let sotWrit: ReturnType<typeof statementOfTruthWrit>;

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
  await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
  // Login and cookie consent are handled globally via storageState in global-setup.config.ts
  await expect(async () => {
    await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Summary`);
  }).toPass({
    timeout: VERY_LONG_TIMEOUT,
  });
  if (process.env.RUN_E2E_IN_WELSH === 'true') {
    await performAction('clickButton', home.cymraegLink);
  }
  sotWrit = statementOfTruthWrit(test.info().title);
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
  test('Writ - As a Claimant I complete "Writ of Possession Application" with Eviction Details, HCEO Information, Language Selection - ClaimantSOT',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC1, AC2' },
      ],
    },
    async () => {
      await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
      await performAction('clickButton', caseSummary.go);
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('errorValidationYourApplicationPage', enforcementApplication.errorValidation);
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
      await performAction('errorValidationNameAndAddressForEvictionPage', nameAndAddressForEviction.errorValidation);
      await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.yesRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: defendantInBreathingSpace.mainHeader
      });
      await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
      await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.noRadioOption, nextPage: missedPayments.mainHeader});
      await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
      await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader});
      await performAction('uploadStatement', {
        continueButton: uploadStatement.continueButton,
        nextPage: confirmHCEOfficer.mainHeader
      });
      await performAction('errorValidationConfirmHCEOHiredPage', confirmHCEOfficer.errorValidation);
      await performAction('selectHaveHiredHCEO', {
        question: confirmHCEOfficer.haveYouHiredHCEOQuestion,
        option: confirmHCEOfficer.yesRadioOption,
        nextPage: hCEOfficerDetails.mainHeader
      });
      await performValidation('mainHeader', hCEOfficerDetails.mainHeader);
      await performAction('errorValidationYourHCEOPage', hCEOfficerDetails.errorValidation);
      await performAction('nameYourHCEO', {
        label: hCEOfficerDetails.nameOfYourHCEOTextLabel,
        input: hCEOfficerDetails.nameOfYourHCEOTextInput,
        nextPage: languageUsed.mainHeader
      });
      await performAction('errorValidationLanguageUsedPage', languageUsed.errorValidation);
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: sotWrit.mainHeader
      });
      await performAction('errorValidationSOTWritPage', sotWrit.errorValidation);
      await performAction('selectStatementOfTruthWrit', {
        question: sotWrit.completedByParagraph,
        option: sotWrit.claimantRadioOption,
        option1: sotWrit.iCertifyCheckboxDynamic,
        label: sotWrit.fullNameHiddenTextLabel,
        input: sotWrit.fullNameHiddenTextInput,
        label1: sotWrit.positionOrOfficeHeldHiddenTextLabel,
        input1: sotWrit.positionOrOfficeHeldHiddenTextInput,
        nextPage: checkYourAnswers.mainHeader,
        iBelieveCheckBox: sotWrit.clarificationLabelThreeList,
        continueButton: sotWrit.continueButton,
      });
    });

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, Welsh Language and Legal Representative Statement of Truth @enforcement',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : ` },
        { type: 'ac', description: '' },
      ],
    },
    async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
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
      nextPage: defendantInBreathingSpace.mainHeader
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
      nextPage: checkYourAnswers.mainHeader,
      claimantBelieveCheckBox: sotWrit.clarificationLabelThreeList,
      continueButton: sotWrit.continueButton,
    });
  });

  test('Writ - As a Claimant I complete "Writ of Possession Application" with Fee Validation, Without HCEO, English and Welsh Language, - ClaimantSOT',
    {
      tag: ['@enforcement'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC1, AC2' },
      ],
    },
    async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.writOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('validateGetQuoteFromBailiffLink', {
      type: enforcementApplication.summaryWritOrWarrantLink,
      link: enforcementApplication.quoteFromBailiffLinkHidden,
      newPage: enforcementApplication.hceoPageTitleHidden,
      hiddenElements: [
        {
          elementType: 'paragraph',
          text: enforcementApplication.youCanUseParagraphHidden
        },
        {
          elementType: 'listItem',
          text: enforcementApplication.itsFreeListItemHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.ifYouChooseParagraphHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.ifyouAskJudgeForAWritParagraphHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.youNeedToParagraphHidden
        },
        {
          elementType: 'listItem',
          text: enforcementApplication.applyToTransferEnforcementHiddenListItem
        },
        {
          elementType: 'listItem',
          text: enforcementApplication.askTheJudgeForAWritHiddenListItem
        },
        {
          elementType: 'listItem',
          text: enforcementApplication.hireAPrivateListHidden
        },
        {
          elementType: 'p',
          text: enforcementApplication.theyUsuallyChargeByTheHourListItemHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.theAdditionalEvidenceParagraphHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.youllNeedToProvideReasonsParagraphHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.theJudgeWillConsiderParagraphHidden
        },
        {
          elementType: 'paragraph',
          text: enforcementApplication.youCanContactALawyerParagraphHidden
        }
      ]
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
      nextPage: defendantInBreathingSpace.mainHeader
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
      nextPage: checkYourAnswers.mainHeader,
      iBelieveCheckBox: sotWrit.clarificationLabelThreeList,
      continueButton: sotWrit.continueButton
    });
    await performAction('clickButton', checkYourAnswers.saveAndContinueButton);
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

  test('Writ - As a Claimant I receive an error message when the claim is not transferred to the High Court for a "Writ of Possession Application" @enforcement',
    {
      tag: ['@enforcement'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : ` },
        { type: 'ac', description: '' },
      ],
    },
    async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.writOfPossessionRadioOption,
      question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      question2: enforcementApplication.genAppSuccessfulQuestionHidden,
      option1: enforcementApplication.noRadioOptionHidden,
      nextPage: youCannotApplyForWrit.mainHeader
    });
    await performAction('confirmClaimTransferredToHighCourt', {
      question: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      option: enforcementApplication.noRadioOptionHidden,
      nextPage: youCannotApplyForWrit.mainHeader
    });
    await performAction('clickButton', youCannotApplyForWrit.continueButton);
    await performValidation('errorMessage', { header: youCannotApplyForWrit.errorMessageHeader, message: youCannotApplyForWrit.errMessage });
  });

  test('Writ - As a Claimant I apply for a "Writ of Possession" through the General Application journey', {
      tag: ['@enforcement'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC10' },
      ],
    },
    async () => {
      await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
      await performAction('clickButton', caseSummary.go);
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
        nextPage: changeNameAddress.mainHeader
      });
      await performAction('youNeedPermissionFromAJudge', {
        continueButton: changeNameAddress.continueButton,
        nextPage: generalApplication.mainHeader
      });
      await performAction('clickButton', generalApplication.continueButton);
      await performValidation('errorMessage', { header: generalApplication.eventCouldNotBeCreatedErrorMessageHeader, message: generalApplication.errMessage });
    });

  test('Writ of Possession - Breathing space: claimant selects Im not sure is directed to  screen',
    {
      tag: ['@enforcement'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC3-AC7' },
      ],
    },
    async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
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
      option: nameAndAddressForEviction.yesRadioOption,
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      nextPage: defendantInBreathingSpace.mainHeader
    });
    await performAction('isDefendantInBreathingSpace', {
      option: defendantInBreathingSpace.imNotSureRadioOption,
      nextPage: breathingSpaceNotSureWrit.mainHeader
    });
    await performAction('clickButton', breathingSpaceNotSureWrit.previousButton);
    await performAction('isDefendantInBreathingSpace', {
      option: defendantInBreathingSpace.imNotSureRadioOption,
      nextPage: breathingSpaceNotSureWrit.mainHeader
    });
    await performAction('clickButton', breathingSpaceNotSureWrit.continueButton);
    await performValidation('errorMessage', { header: breathingSpaceNotSureWrit.eventCouldNotBeCreatedErrorMessageHeader, message: breathingSpaceNotSureWrit.errorMessage });
    await performAction('clickButton', breathingSpaceNotSureWrit.cancelButton);
    await performValidation('mainHeader', 'Summary');
  });
});
