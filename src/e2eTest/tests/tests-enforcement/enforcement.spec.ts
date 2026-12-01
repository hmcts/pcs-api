import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { home } from '@data/page-data-cy';
import {
  checkYourAnswers
} from '@data/page-data/page-data-enforcement';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {
  aggressiveAnimalsRisk,
  additionalInformation,
  caseSummary,
  criminalAntisocialRisk,
  livingInTheProperty,
  evictionDelayWarning,
  firearmsPossessionRisk,
  protestorGroupRisk,
  propertyAccessDetails,
  nameAndAddressForEviction,
  policeOrSocialServicesRisk,
  evictionRisksPosed,
  verbalOrWrittenThreatsRisk,
  violentAggressiveRisk,
  vulnerableAdultsChildren,
  enforcementApplication,
  moneyOwed,
  legalCosts,
  landRegistryFees,
  repayments,
  peopleWhoWillBeEvicted,
  changeNameAddress,
  languageUsed,
  peopleYouWantToEvict,
  confirmDefendantsDOB,
  knownDefendantsDOBInformation,
  suspendedOrder,
  breathingSpaceNotSure,
  generalApplication, uploadStatement,
  statementOfTruth, defendantInBreathingSpace, missedPayments,
  cannotApplyForWarrantInfo
} from '@data/index.selector.enforcement';
import { confirm } from '@data/page-data-figma/page-data-enforcement-figma/confirm.page.data';
import { serviceRequest } from '@data/page-data';

let sotWarrant: ReturnType<typeof statementOfTruth>;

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
  sotWarrant = statementOfTruth(test.info().title);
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

test.describe('[Enforcement - Warrant of Possession] @nightly', async () => {
  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [Yes] - ClaimantSOT',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC1, AC2, AC8, AC9' },
      ],
    },
    async () => {
      await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
      await performAction('clickButton', caseSummary.go);
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('validateWritOrWarrantFeeAmount', {
        journey: enforcementApplication.warrantOfPossessionRadioOption,
        type: enforcementApplication.summaryWritOrWarrantLink,
        label1: enforcementApplication.warrantFeeValidationParagraphHidden,
        text1: enforcementApplication.warrantFeeValidationTextHidden,
        label2: enforcementApplication.writFeeValidationParagraphHidden,
        text2: enforcementApplication.writFeeValidationTextHidden,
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
      await performAction('expandSummary', enforcementApplication.summarySaveApplicationLink);
      await performAction('errorValidationYourApplicationPage', enforcementApplication.errorValidation);
      await performAction('selectApplicationType', {
        question: enforcementApplication.typeOfApplicationQuestion,
        option: enforcementApplication.warrantOfPossessionRadioOption,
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
        nextPage: confirmDefendantsDOB.mainHeader
      });
      await performAction('errorValidationConfirmDefendantsDOBPage', confirmDefendantsDOB.errorValidation);
      await performAction('confirmDefendantsDOB', {
        question: confirmDefendantsDOB.defendantsDOBQuestion,
        option: confirmDefendantsDOB.yesRadioOption,
        nextPage: knownDefendantsDOBInformation.mainHeader
      });
      await performAction('errorValidationEnterDefendantsDOBPage', knownDefendantsDOBInformation.errorValidation);
      await performAction('enterDefendantsDOB', {
        label: knownDefendantsDOBInformation.defendantsDOBQuestion,
        input: defendantDetails,
        nextPage: peopleWhoWillBeEvicted.mainHeader
      });
      await performAction('errorValidationPeopleWhoWillBeEvictedPage', peopleWhoWillBeEvicted.errorValidation);
      await performAction('selectPeopleWhoWillBeEvicted', {
        question: peopleWhoWillBeEvicted.evictEveryOneQuestion,
        option: peopleWhoWillBeEvicted.yesRadioOption,
        nextPage: livingInTheProperty.mainHeader
      });
      await performAction('selectEveryoneLivingAtTheProperty', {
        question: livingInTheProperty.riskToBailiffQuestion,
        option: livingInTheProperty.yesRadioOption,
        nextPage: evictionRisksPosed.mainHeader
      });
      await performAction('errorValidationRiskPosedByEveryonePage', evictionRisksPosed.errorValidation);
      await performAction('selectRiskPosedByEveryoneAtProperty', {
        question: evictionRisksPosed.kindOfRiskQuestion,
        option: [
          evictionRisksPosed.violentOrAggressiveBehaviourCheckbox,
          evictionRisksPosed.historyOfFirearmPossessionCheckbox,
          evictionRisksPosed.criminalOrAntisocialBehaviourCheckbox,
          evictionRisksPosed.verbalOrWrittenThreatsCheckbox,
          evictionRisksPosed.protestGroupCheckbox,
          evictionRisksPosed.policeOrSocialServiceCheckbox,
          evictionRisksPosed.aggressiveAnimalsCheckbox,
        ],
        nextPage: violentAggressiveRisk.mainHeader
      });
      await performAction('errorValidationViolentOrAggressiveBehaviourPage', violentAggressiveRisk.errorValidation);
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: violentAggressiveRisk.howHaveTheyBeenViolentAndAggressiveQuestion,
        input: violentAggressiveRisk.howHaveTheyBeenViolentAndAggressiveTextInput,
        nextPage: firearmsPossessionRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: firearmsPossessionRisk.whatIsTheirHistoryOfFirearmPossessionQuestion,
        input: firearmsPossessionRisk.whatIsTheirHistoryOfFirearmPossessionTextInput,
        nextPage: criminalAntisocialRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: criminalAntisocialRisk.whatIsTheirHistoryOfCriminalAntisocialBehaviourQuestion,
        input: criminalAntisocialRisk.whatIsTheirHistoryOfCriminalAntisocialBehaviourTextInput,
        nextPage: verbalOrWrittenThreatsRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: verbalOrWrittenThreatsRisk.verbalOrWrittenThreatsMadeQuestion,
        input: verbalOrWrittenThreatsRisk.verbalOrWrittenThreatsMadeTextInput,
        nextPage: protestorGroupRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: protestorGroupRisk.whichGroupMemberQuestion,
        input: protestorGroupRisk.whichGroupMemberTextInput,
        nextPage: policeOrSocialServicesRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: policeOrSocialServicesRisk.whyDidThePoliceOrSSVisitThePropertyQuestion,
        input: policeOrSocialServicesRisk.whyDidThePoliceOrSSVisitThePropertyTextInput,
        nextPage: aggressiveAnimalsRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: aggressiveAnimalsRisk.whatKindOfAnimalDoTheyHaveQuestion,
        input: aggressiveAnimalsRisk.whatKindOfAnimalDoTheyHaveTextInput,
        nextPage: vulnerableAdultsChildren.mainHeader
      });
      await performAction('errorValidationVulnerablePeoplePage', vulnerableAdultsChildren.errorValidation);
      await performAction('selectVulnerablePeopleInTheProperty', {
        question: vulnerableAdultsChildren.IsAnyOneLivingAtThePropertyQuestion,
        option: vulnerableAdultsChildren.yesRadioOption,
        confirm: vulnerableAdultsChildren.confirmVulnerablePeopleHiddenQuestion,
        peopleOption: vulnerableAdultsChildren.vulnerableAdultsHiddenRadioOption,
        label: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextLabel,
        input: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextInput,
        nextPage: propertyAccessDetails.mainHeader
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: propertyAccessDetails.accessToThePropertyQuestion,
        option: propertyAccessDetails.yesRadioOption,
        label: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextLabelHidden,
        input: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextInputHidden,
        nextPage: additionalInformation.mainHeader
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: additionalInformation.anythingElseQuestion,
        option: additionalInformation.yesRadioOption,
        label: additionalInformation.tellUsAnythingElseTextLabelHidden,
        input: additionalInformation.tellUsAnythingElseTextInput,
        nextPage: moneyOwed.mainHeader
      });
      await performAction('errorValidationMoneyOwedPage', moneyOwed.errorValidation);
      await performAction('provideMoneyOwed', {
        label: moneyOwed.totalAmountOwedTextLabel,
        input: moneyOwed.totalAmountOwedTextInput,
        nextPage: legalCosts.mainHeader
      });
      await performAction('errorValidationLegalCostsPage', legalCosts.errorValidation);
      await performAction('provideLegalCosts', {
        question: legalCosts.reclaimLegalCostsQuestion,
        option: legalCosts.yesRadioOption,
        label: legalCosts.howMuchYouWantToReclaimTextLabelHidden,
        input: legalCosts.howMuchYouWantToReclaimTextInputHidden,
        nextPage: landRegistryFees.mainHeader
      });
      await performAction('errorValidationLandRegistryFeePage', landRegistryFees.errorValidation);
      await performAction('provideLandRegistryFees', {
        question: landRegistryFees.landRegistryFeeQuestion,
        option: landRegistryFees.yesRadioOption,
        label: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextLabelHidden,
        input: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextInput,
        nextPage: repayments.mainHeader
      });
      await performAction('validateAmountToRePayTable', { headerName: repayments.mainHeader });
      await performAction('errorValidationRepaymentsPage', repayments.errorValidation);
      await performAction('provideAmountToRePay', {
        question: repayments.rePaymentQuestion,
        option: repayments.someRadioOptions,
        label: repayments.enterTheAmountTextLabelHidden,
        input: repayments.enterTheAmountTextInputHidden,
        nextPage: languageUsed.mainHeader
      });
      await performAction('errorValidationLanguageUsedPage', languageUsed.errorValidation);
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: suspendedOrder.mainHeader
      });
      await performAction('errorValidationSuspendOrderPage', suspendedOrder.errorValidation);
      await performAction('confirmSuspendedOrder', {
        question: suspendedOrder.suspendedOrderQuestion,
        option: suspendedOrder.yesRadioOption,
        nextPage: sotWarrant.mainHeader
      });
      await performAction('errorValidationSOT1Page', sotWarrant.errorValidation);
      await performAction('validateAmountToRePayTable', { headerName: sotWarrant.mainHeader });
      await performAction('selectStatementOfTruth', {
        selectCheckbox: sotWarrant.iCertifyCheckboxDynamic,
        question: sotWarrant.completedByParagraph,
        option: sotWarrant.claimantRadioOption,
        option1: sotWarrant.clarificationLabelThreeList,
        label: sotWarrant.fullNameHiddenTextLabel,
        input: sotWarrant.fullNameHiddenTextInput,
        label1: sotWarrant.positionOrOfficeHeldHiddenTextLabel,
        input1: sotWarrant.positionOrOfficeHeldHiddenTextInput,
        label2: sotWarrant.nameOfFirmHiddenTextLabel,
        input2: sotWarrant.nameOfFirmHiddenTextInput,
        continueButton: sotWarrant.continueButton,
        nextPage: checkYourAnswers.mainHeader
      });
    });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] NonSuspendedOrder @enforcement @regression', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader
    });
    await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.yesRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: defendantInBreathingSpace.mainHeader
      });
    await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.noRadioOption, nextPage: missedPayments.mainHeader});
    await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader});
    await performAction('uploadStatement', {
      continueButton: uploadStatement.continueButton,
      nextPage: confirmDefendantsDOB.mainHeader
    });
    await performAction('confirmDefendantsDOB', {
      question: confirmDefendantsDOB.defendantsDOBQuestion,
      option: confirmDefendantsDOB.noRadioOption,
      nextPage: peopleWhoWillBeEvicted.mainHeader
    });
    await performAction('selectPeopleWhoWillBeEvicted', {
      question: peopleWhoWillBeEvicted.evictEveryOneQuestion,
      option: peopleWhoWillBeEvicted.noRadioOption,
      nextPage: peopleYouWantToEvict.mainHeader
    });
    await performAction('errorValidationPeopleYouWantToEvictPage', peopleYouWantToEvict.errorValidation);
    await performAction('selectPeopleYouWantToEvict', {
      question: peopleYouWantToEvict.whoDoYouWantToEvictQuestion,
      option: defendantDetails,
      nextPage: livingInTheProperty.mainHeader
    });
    await performAction('selectEveryoneLivingAtTheProperty', {
      question: livingInTheProperty.riskToBailiffQuestion,
      option: livingInTheProperty.noRadioOption,
      nextPage: vulnerableAdultsChildren.mainHeader
    });
    await performAction('selectVulnerablePeopleInTheProperty', {
      question: vulnerableAdultsChildren.IsAnyOneLivingAtThePropertyQuestion,
      option: vulnerableAdultsChildren.noRadioOption,
      confirm: vulnerableAdultsChildren.confirmVulnerablePeopleHiddenQuestion,
      peopleOption: vulnerableAdultsChildren.vulnerableAdultsHiddenRadioOption,
      label: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextLabel,
      input: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextInput,
      nextPage: propertyAccessDetails.mainHeader
    });
    await performAction('provideDetailsBasedOnRadioOptionSelection', {
      question: propertyAccessDetails.accessToThePropertyQuestion,
      option: propertyAccessDetails.noRadioOption,
      nextPage: additionalInformation.mainHeader
    });
    await performAction('provideDetailsBasedOnRadioOptionSelection', {
      question: additionalInformation.anythingElseQuestion,
      option: additionalInformation.noRadioOption,
      nextPage: moneyOwed.mainHeader
    });
    await performAction('provideMoneyOwed', {
      label: moneyOwed.totalAmountOwedTextLabel,
      input: moneyOwed.totalAmountOwedTextInput,
      nextPage: legalCosts.mainHeader
    });
    await performAction('provideLegalCosts', {
      question: legalCosts.reclaimLegalCostsQuestion,
      option: legalCosts.noRadioOption,
      label: legalCosts.howMuchYouWantToReclaimTextLabelHidden,
      input: legalCosts.howMuchYouWantToReclaimTextInputHidden,
      nextPage: landRegistryFees.mainHeader
    });
    await performAction('provideLandRegistryFees', {
      question: landRegistryFees.landRegistryFeeQuestion,
      option: landRegistryFees.noRadioOption,
      label: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextLabelHidden,
      input: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextInput,
      nextPage: repayments.mainHeader,
    });
    await performAction('validateAmountToRePayTable', { headerName: repayments.mainHeader });
    await performAction('provideAmountToRePay', {
      question: repayments.rePaymentQuestion,
      option: repayments.noneRadioOptions,
      label: repayments.enterTheAmountTextLabelHidden,
      input: repayments.enterTheAmountTextInputHidden,
      nextPage: languageUsed.mainHeader
    });
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.englishRadioOption,
      nextPage: suspendedOrder.mainHeader
    });
    await performAction('confirmSuspendedOrder', {
      question: suspendedOrder.suspendedOrderQuestion,
      option: suspendedOrder.noRadioOption,
      nextPage: sotWarrant.mainHeader
    });
    await performAction('validateAmountToRePayTable', { headerName: sotWarrant.mainHeader });
    await performAction('selectStatementOfTruth', {
      selectCheckbox: sotWarrant.iCertifyCheckboxDynamic,
      question: sotWarrant.completedByParagraph,
      option: sotWarrant.claimantLegalRepresentativeRadioOption,
      option1: sotWarrant.clarificationLabelThreeList,
      label: sotWarrant.fullNameHiddenTextLabel,
      input: sotWarrant.fullNameHiddenTextInput,
      label1: sotWarrant.nameOfFirmHiddenTextLabel,
      input1: sotWarrant.nameOfFirmHiddenTextInput,
      label2: sotWarrant.positionOrOfficeHeldHiddenTextLabel,
      input2: sotWarrant.positionOrOfficeHeldHiddenTextInput,
      continueButton: sotWarrant.continueButton,
      nextPage: checkYourAnswers.mainHeader
    });
  });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [Not sure] - ClaimantSOT @enforcement', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader
    });
    await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.yesRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: defendantInBreathingSpace.mainHeader
      });
    await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.yesRadioOption, nextPage: missedPayments.mainHeader});
    await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader});
    await performAction('uploadStatement', {
      continueButton: uploadStatement.continueButton,
      nextPage: confirmDefendantsDOB.mainHeader
    });
    await performAction('confirmDefendantsDOB', {
      question: confirmDefendantsDOB.defendantsDOBQuestion,
      option: confirmDefendantsDOB.noRadioOption,
      nextPage: peopleWhoWillBeEvicted.mainHeader
    });
    await performAction('selectPeopleWhoWillBeEvicted', {
      question: peopleWhoWillBeEvicted.evictEveryOneQuestion,
      option: peopleWhoWillBeEvicted.noRadioOption,
      nextPage: peopleYouWantToEvict.mainHeader
    });
    await performAction('selectPeopleYouWantToEvict', {
      question: peopleYouWantToEvict.whoDoYouWantToEvictQuestion,
      option: defendantDetails[0],
      nextPage: livingInTheProperty.mainHeader
    });
    await performAction('selectEveryoneLivingAtTheProperty', {
      question: livingInTheProperty.riskToBailiffQuestion,
      option: livingInTheProperty.notSureRadioOption,
      nextPage: evictionDelayWarning.mainHeader
    });
    await performAction('clickButton', evictionDelayWarning.continueButton);
    await performValidation('mainHeader', vulnerableAdultsChildren.mainHeader);
    await performAction('selectVulnerablePeopleInTheProperty', {
      question: vulnerableAdultsChildren.IsAnyOneLivingAtThePropertyQuestion,
      option: vulnerableAdultsChildren.notSureRadioOption,
      confirm: vulnerableAdultsChildren.confirmVulnerablePeopleHiddenQuestion,
      peopleOption: vulnerableAdultsChildren.vulnerableAdultsHiddenRadioOption,
      label: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextLabel,
      input: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextInput,
      nextPage: propertyAccessDetails.mainHeader
    });
    await performAction('provideDetailsBasedOnRadioOptionSelection', {
      question: propertyAccessDetails.accessToThePropertyQuestion,
      option: propertyAccessDetails.yesRadioOption,
      label: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextLabelHidden,
      input: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextInputHidden,
      nextPage: additionalInformation.mainHeader
    });
    await performAction('provideDetailsBasedOnRadioOptionSelection', {
      question: additionalInformation.anythingElseQuestion,
      option: additionalInformation.yesRadioOption,
      label: additionalInformation.tellUsAnythingElseTextLabelHidden,
      input: additionalInformation.tellUsAnythingElseTextInput,
      nextPage: moneyOwed.mainHeader
    });
    await performAction('provideMoneyOwed', {
      label: moneyOwed.totalAmountOwedTextLabel,
      input: moneyOwed.totalAmountOwedTextInput,
      nextPage: legalCosts.mainHeader
    });
    await performAction('provideLegalCosts', {
      question: legalCosts.reclaimLegalCostsQuestion,
      option: legalCosts.yesRadioOption,
      label: legalCosts.howMuchYouWantToReclaimTextLabelHidden,
      input: legalCosts.howMuchYouWantToReclaimTextInputHidden,
      nextPage: landRegistryFees.mainHeader
    });
    await performAction('provideLandRegistryFees', {
      question: landRegistryFees.landRegistryFeeQuestion,
      option: landRegistryFees.noRadioOption,
      label: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextLabelHidden,
      input: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextInput,
      nextPage: repayments.mainHeader,
    });
    await performAction('validateAmountToRePayTable', { headerName: repayments.mainHeader });
    await performAction('provideAmountToRePay', {
      question: repayments.rePaymentQuestion,
      option: repayments.allRadioOptions,
      label: repayments.enterTheAmountTextLabelHidden,
      input: repayments.enterTheAmountTextInputHidden,
      nextPage: languageUsed.mainHeader
    });
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.englishRadioOption,
      nextPage: suspendedOrder.mainHeader
    });
    await performAction('confirmSuspendedOrder', {
      question: suspendedOrder.suspendedOrderQuestion,
      option: suspendedOrder.yesRadioOption,
      nextPage: sotWarrant.mainHeader
    });
    await performAction('validateAmountToRePayTable', { headerName: sotWarrant.mainHeader });
    await performAction('selectStatementOfTruth', {
      selectCheckbox: sotWarrant.iCertifyCheckboxDynamic,
      question: sotWarrant.completedByParagraph,
      option: sotWarrant.claimantRadioOption,
      option1: sotWarrant.clarificationLabelThreeList,
      label: sotWarrant.fullNameHiddenTextLabel,
      input: sotWarrant.fullNameHiddenTextInput,
      label1: sotWarrant.positionOrOfficeHeldHiddenTextLabel,
      input1: sotWarrant.positionOrOfficeHeldHiddenTextInput,
      label2: sotWarrant.nameOfFirmHiddenTextLabel,
      input2: sotWarrant.nameOfFirmHiddenTextInput,
      continueButton: sotWarrant.continueButton,
      nextPage: checkYourAnswers.mainHeader
    });
    await performAction('clickButton', checkYourAnswers.saveAndContinueButton);
    await performAction('payEnforcementFee', {
      headerName: confirm.mainHeader,
      applicationType: enforcementApplication.warrantOfPossessionRadioOption,
      feePayText: confirm.pay152ApplicationFeeParagraph,
      payLink: confirm.payYourApplicationFeeLink,
      serviceTab: caseSummary.serviceRequestTab
    });
    await performAction('selectPaymentTypePBA', {
      amountLabel: serviceRequest.amountToPayLabel,
      expectedAmount: serviceRequest.enforcementWarrantFeeAmount152,
      payByOption: serviceRequest.payByAccountRadioOption,
      pbaLabel: serviceRequest.selectPBALabel,
      pbaValue: serviceRequest.pbaIndex1,
      referenceLabel: serviceRequest.pbaReferenceLable,
      referenceText: serviceRequest.pbaReferenceInputText,
      confirmButton: serviceRequest.confirmPaymentButton,
    });
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await performAction('clickButton', serviceRequest.viewServiceRequestsLink);
    await performAction('verifyFeeStatusInServiceTab', {
      applicationType: enforcementApplication.warrantOfPossessionRadioOption,
      status: serviceRequest.paidStatus
    });
  });

  test('Warrant - Apply for a Warrant of Possession [General application journey] - risk to Bailiff [Yes]', {
      tag: ['@enforcement', '@regression'],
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
          option: enforcementApplication.warrantOfPossessionRadioOption,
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

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] NonSuspendedOrder no defendants added @noDefendants @enforcement',
    async () => {
      await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
      await performAction('clickButton', caseSummary.go);
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('validateWritOrWarrantFeeAmount', {
        journey: enforcementApplication.warrantOfPossessionRadioOption,
        type: enforcementApplication.summaryWritOrWarrantLink,
        label1: enforcementApplication.warrantFeeValidationParagraphHidden,
        text1: enforcementApplication.warrantFeeValidationTextHidden,
        label2: enforcementApplication.writFeeValidationParagraphHidden,
        text2: enforcementApplication.writFeeValidationTextHidden
      });
      await performAction('selectApplicationType', {
        question: enforcementApplication.typeOfApplicationQuestion,
        option: enforcementApplication.warrantOfPossessionRadioOption,
        nextPage: nameAndAddressForEviction.mainHeader
      });
      await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.yesRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
         nextPage: defendantInBreathingSpace.mainHeader
      });
      await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
      await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.yesRadioOption, nextPage: missedPayments.mainHeader});
      await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
      await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader});
      await performAction('uploadStatement', {
        continueButton: uploadStatement.continueButton,
        nextPage: confirmDefendantsDOB.mainHeader
      });
      await performAction('confirmDefendantsDOB', {
        question: confirmDefendantsDOB.defendantsDOBQuestion,
        option: confirmDefendantsDOB.noRadioOption,
        nextPage: peopleWhoWillBeEvicted.mainHeader
      });
      await performAction('selectPeopleWhoWillBeEvicted', {
        question: peopleWhoWillBeEvicted.evictEveryOneQuestion,
        option: peopleWhoWillBeEvicted.noRadioOption,
        nextPage: peopleYouWantToEvict.mainHeader
      });
      await performAction('errorValidationPeopleYouWantToEvictPage', peopleYouWantToEvict.errorValidation);
      await performAction('selectPeopleYouWantToEvict', {
        question: peopleYouWantToEvict.whoDoYouWantToEvictQuestion,
        option: defendantDetails,
        nextPage: livingInTheProperty.mainHeader
      });
      await performAction('selectEveryoneLivingAtTheProperty', {
        question: livingInTheProperty.riskToBailiffQuestion,
        option: livingInTheProperty.yesRadioOption,
        nextPage: evictionRisksPosed.mainHeader
      });
      await performAction('selectRiskPosedByEveryoneAtProperty', {
        question: evictionRisksPosed.kindOfRiskQuestion,
        option: [
          evictionRisksPosed.protestGroupCheckbox,
          evictionRisksPosed.policeOrSocialServiceCheckbox,
        ],
        nextPage: protestorGroupRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: protestorGroupRisk.whichGroupMemberQuestion,
        input: protestorGroupRisk.whichGroupMemberTextInput,
        nextPage: policeOrSocialServicesRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: policeOrSocialServicesRisk.whyDidThePoliceOrSSVisitThePropertyQuestion,
        input: policeOrSocialServicesRisk.whyDidThePoliceOrSSVisitThePropertyTextInput,
        nextPage: vulnerableAdultsChildren.mainHeader
      });
      await performAction('selectVulnerablePeopleInTheProperty', {
        question: vulnerableAdultsChildren.IsAnyOneLivingAtThePropertyQuestion,
        option: vulnerableAdultsChildren.noRadioOption,
        confirm: vulnerableAdultsChildren.confirmVulnerablePeopleHiddenQuestion,
        peopleOption: vulnerableAdultsChildren.vulnerableAdultsHiddenRadioOption,
        label: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextLabel,
        input: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextInput,
        nextPage: propertyAccessDetails.mainHeader
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: propertyAccessDetails.accessToThePropertyQuestion,
        option: propertyAccessDetails.noRadioOption,
        nextPage: additionalInformation.mainHeader
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: additionalInformation.anythingElseQuestion,
        option: additionalInformation.noRadioOption,
        nextPage: moneyOwed.mainHeader
      });
      await performAction('provideMoneyOwed', {
        label: moneyOwed.totalAmountOwedTextLabel,
        input: moneyOwed.totalAmountOwedTextInput,
        nextPage: legalCosts.mainHeader
      });
      await performAction('provideLegalCosts', {
        question: legalCosts.reclaimLegalCostsQuestion,
        option: legalCosts.noRadioOption,
        label: legalCosts.howMuchYouWantToReclaimTextLabelHidden,
        input: legalCosts.howMuchYouWantToReclaimTextInputHidden,
        nextPage: landRegistryFees.mainHeader
      });
      await performAction('provideLandRegistryFees', {
        question: landRegistryFees.landRegistryFeeQuestion,
        option: landRegistryFees.noRadioOption,
        label: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextLabelHidden,
        input: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextInput,
        nextPage: repayments.mainHeader,
      });
      await performAction('validateAmountToRePayTable', { headerName: repayments.mainHeader });
      await performAction('provideAmountToRePay', {
        question: repayments.rePaymentQuestion,
        option: repayments.noneRadioOptions,
        label: repayments.enterTheAmountTextLabelHidden,
        input: repayments.enterTheAmountTextInputHidden,
        nextPage: languageUsed.mainHeader
      });
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: suspendedOrder.mainHeader
      });
      await performAction('confirmSuspendedOrder', {
        question: suspendedOrder.suspendedOrderQuestion,
        option: suspendedOrder.noRadioOption,
        nextPage: sotWarrant.mainHeader
      });
      await performAction('validateAmountToRePayTable', { headerName: sotWarrant.mainHeader });
      await performAction('selectStatementOfTruth', {
        selectCheckbox: sotWarrant.iCertifyCheckboxDynamic,
        question: sotWarrant.completedByParagraph,
        option: sotWarrant.claimantLegalRepresentativeRadioOption,
        option1: sotWarrant.clarificationLabelThreeList,
        label: sotWarrant.fullNameHiddenTextLabel,
        input: sotWarrant.fullNameHiddenTextInput,
        label1: sotWarrant.nameOfFirmHiddenTextLabel,
        input1: sotWarrant.nameOfFirmHiddenTextInput,
        label2: sotWarrant.positionOrOfficeHeldHiddenTextLabel,
        input2: sotWarrant.positionOrOfficeHeldHiddenTextInput,
        continueButton: sotWarrant.continueButton,
        nextPage: checkYourAnswers.mainHeader
      });
  });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] - NonSuspendedOrder only main defendants name known @onlyMain @enforcement @asha @regression',
    async () => {
      await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
      await performAction('clickButton', caseSummary.go);
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('validateWritOrWarrantFeeAmount', {
        journey: enforcementApplication.warrantOfPossessionRadioOption,
        type: enforcementApplication.summaryWritOrWarrantLink,
        label1: enforcementApplication.warrantFeeValidationParagraphHidden,
        text1: enforcementApplication.warrantFeeValidationTextHidden,
        label2: enforcementApplication.writFeeValidationParagraphHidden,
        text2: enforcementApplication.writFeeValidationTextHidden
      });
      await performAction('selectApplicationType', {
        question: enforcementApplication.typeOfApplicationQuestion,
        option: enforcementApplication.warrantOfPossessionRadioOption,
        nextPage: nameAndAddressForEviction.mainHeader
      });
      await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.yesRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: defendantInBreathingSpace.mainHeader
      });
      await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.yesRadioOption, nextPage: missedPayments.mainHeader});
      await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader});
      await performAction('uploadStatement', {
        continueButton: uploadStatement.continueButton,
        nextPage: confirmDefendantsDOB.mainHeader
      });
      await performAction('confirmDefendantsDOB', {
        question: confirmDefendantsDOB.defendantsDOBQuestion,
        option: confirmDefendantsDOB.noRadioOption,
        nextPage: peopleWhoWillBeEvicted.mainHeader,
      });
      await performAction('selectPeopleWhoWillBeEvicted', {
        question: peopleWhoWillBeEvicted.evictEveryOneQuestion,
        option: peopleWhoWillBeEvicted.noRadioOption,
        nextPage: peopleYouWantToEvict.mainHeader,
      });
      await performAction('selectPeopleYouWantToEvict', {
        question: peopleYouWantToEvict.whoDoYouWantToEvictQuestion,
        option: defendantDetails[0],
        nextPage: livingInTheProperty.mainHeader,
      });
      await performAction('selectEveryoneLivingAtTheProperty', {
        question: livingInTheProperty.riskToBailiffQuestion,
        option: livingInTheProperty.noRadioOption,
        nextPage: vulnerableAdultsChildren.mainHeader,
      });
      await performAction('selectVulnerablePeopleInTheProperty', {
        question: vulnerableAdultsChildren.IsAnyOneLivingAtThePropertyQuestion,
        option: vulnerableAdultsChildren.noRadioOption,
        confirm: vulnerableAdultsChildren.confirmVulnerablePeopleHiddenQuestion,
        peopleOption: vulnerableAdultsChildren.vulnerableAdultsHiddenRadioOption,
        label: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextLabel,
        input: vulnerableAdultsChildren.howAreTheyVulnerableHiddenTextInput,
        nextPage: propertyAccessDetails.mainHeader,
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: propertyAccessDetails.accessToThePropertyQuestion,
        option: propertyAccessDetails.noRadioOption,
        nextPage: additionalInformation.mainHeader,
      });
      await performAction('provideDetailsBasedOnRadioOptionSelection', {
        question: additionalInformation.anythingElseQuestion,
        option: additionalInformation.noRadioOption,
        nextPage: moneyOwed.mainHeader,
      });
      await performAction('provideMoneyOwed', {
        label: moneyOwed.totalAmountOwedTextLabel,
        input: moneyOwed.totalAmountOwedTextInput,
        nextPage: legalCosts.mainHeader
      });
      await performAction('provideLegalCosts', {
        question: legalCosts.reclaimLegalCostsQuestion,
        option: legalCosts.noRadioOption,
        label: legalCosts.howMuchYouWantToReclaimTextLabelHidden,
        input: legalCosts.howMuchYouWantToReclaimTextInputHidden,
        nextPage: landRegistryFees.mainHeader
      });
      await performAction('provideLandRegistryFees', {
        question: landRegistryFees.landRegistryFeeQuestion,
        option: landRegistryFees.noRadioOption,
        label: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextLabelHidden,
        input: landRegistryFees.howMuchYouSpendOnLandRegistryFeeTextInput,
        nextPage: repayments.mainHeader,
      });
      await performAction('validateAmountToRePayTable', { headerName: repayments.mainHeader });
      await performAction('provideAmountToRePay', {
        question: repayments.rePaymentQuestion,
        option: repayments.noneRadioOptions,
        label: repayments.enterTheAmountTextLabelHidden,
        input: repayments.enterTheAmountTextInputHidden,
        nextPage: languageUsed.mainHeader
      });
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: suspendedOrder.mainHeader,
      });
      await performAction('confirmSuspendedOrder', {
        question: suspendedOrder.suspendedOrderQuestion,
        option: suspendedOrder.noRadioOption,
        nextPage: sotWarrant.mainHeader,
      });
      await performAction('validateAmountToRePayTable', { headerName: sotWarrant.mainHeader });
      await performAction('selectStatementOfTruth', {
        selectCheckbox: sotWarrant.iCertifyCheckboxDynamic,
        question: sotWarrant.completedByParagraph,
        option: sotWarrant.claimantLegalRepresentativeRadioOption,
        option1: sotWarrant.clarificationLabelThreeList,
        label: sotWarrant.fullNameHiddenTextLabel,
        input: sotWarrant.fullNameHiddenTextInput,
        label1: sotWarrant.nameOfFirmHiddenTextLabel,
        input1: sotWarrant.nameOfFirmHiddenTextInput,
        label2: sotWarrant.positionOrOfficeHeldHiddenTextLabel,
        input2: sotWarrant.positionOrOfficeHeldHiddenTextInput,
        continueButton: sotWarrant.continueButton,
        nextPage: checkYourAnswers.mainHeader,
      });
    });

    test('Warrant of Possession - Missed payment: claimant selects No and is directed to the judge permission screen @enforcement @regression', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationParagraphHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationParagraphHidden,
      text2: enforcementApplication.writFeeValidationTextHidden
    });
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader
    });
    await performAction('selectNameAndAddressForEviction', {
      question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
      option: nameAndAddressForEviction.yesRadioOption,
      defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
      nextPage: defendantInBreathingSpace.mainHeader
    });
    await performAction('isDefendantInBreathingSpace', {
      option: defendantInBreathingSpace.noRadioOption,
      nextPage: missedPayments.mainHeader
    });
    await performAction('missedPayments', {
      option: missedPayments.noRadioOption,
      nextPage: cannotApplyForWarrantInfo.mainHeader
    });
    await performAction('cannotApplyForWarrantInfo');
    await performAction('errorValidationCannotApplyForWarrantPage', cannotApplyForWarrantInfo.errorValidation);
  });

  test('Warrant of Possession - Breathing space: claimant selects Im not sure is directed to  screen',
    {
      tag: ['@enforcement', '@regression'],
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
      option: enforcementApplication.warrantOfPossessionRadioOption,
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
      nextPage: breathingSpaceNotSure.mainHeader
    });
    await performAction('clickButton', breathingSpaceNotSure.previousButton);
    await performAction('isDefendantInBreathingSpace', {
      option: defendantInBreathingSpace.imNotSureRadioOption,
      nextPage: breathingSpaceNotSure.mainHeader
    });
    await performAction('clickButton', breathingSpaceNotSure.continueButton);
    await performValidation('errorMessage', { header: breathingSpaceNotSure.eventCouldNotBeCreatedErrorMessageHeader, message: breathingSpaceNotSure.errorMessage });
    await performAction('clickButton', breathingSpaceNotSure.cancelButton);
    await performValidation('mainHeader', 'Summary');
  });
});

test.describe('[Enforcement - Delete Draft Application] @nightly', () => {
  test('As a Claimant user, the enforcement draft application can be deleted after selecting a warrant of possession @enforcement @regression', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader,
    });
    await performAction('clickButton', nameAndAddressForEviction.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('resumeDraftApplication');
  });

  test('As a Claimant user, the enforcement draft application can be deleted after selecting a writ of possession @enforcement @regression', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.writOfPossessionRadioOption,
      question1: enforcementApplication.claimTransferredToHighCourtQuestionHidden,
      question2: enforcementApplication.genAppSuccessfulQuestionHidden,
      option1: enforcementApplication.yesRadioOptionHidden,
      nextPage: nameAndAddressForEviction.mainHeader,
    });
    await performAction('clickButton', nameAndAddressForEviction.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('resumeDraftApplication');
  });

  test ('As a claimant user, I can resume the draft application of enforcement @enforcement @regression', async () => {
    await performAction('select', caseSummary.nextStepEventList, caseSummary.enforceTheOrderEvent);
    await performAction('clickButton', caseSummary.go);
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader,
    });
    await performAction('clickButton', nameAndAddressForEviction.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('resumeDraftApplication');
  });
});
