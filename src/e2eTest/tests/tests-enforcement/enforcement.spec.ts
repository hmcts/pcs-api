import { BrowserContext, Page } from '@playwright/test';
import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { initializeCMExecutor, performAction as performCMAction } from '@utils/controller-caseManagement';
import { home } from '@data/page-data-cy';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { VERY_LONG_TIMEOUT } from 'playwright.config';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { dismissCookieBanner } from '@config/cookie-banner';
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
  changeNameAddress,
  languageUsed,
  confirmDefendantsDOB,
  knownDefendantsDOBInformation,
  statementOfTruth,
  defendantInBreathingSpace,
  missedPayments,
  cannotApplyForWarrantInfo,
  checkYourAnswersEnforcement,
} from '@data/index.selector.enforcement';
import { confirm } from '@data/page-data-figma/page-data-enforcement-figma/confirm.page.data';
import { serviceRequest, user } from '@data/page-data';
import { enterBreathingSpace, enterBreathingSpacecheckYourAnswers } from '@data/page-data-figma/page-data-caseManagement-figma';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';

import {payTheClaimFeeConfirm,
} from '@data/page-data-figma/page-data-enforcement-figma';
import { chooseAnApplication } from '@data/index.selector.genApps';

let sotWarrant: ReturnType<typeof statementOfTruth>;

let payClaimFeeWarrant: ReturnType<typeof payTheClaimFeeConfirm>;

test.beforeEach(async ({ page }, testInfo) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  initializeCMExecutor(page);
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

  payClaimFeeWarrant = payTheClaimFeeConfirm(test.info().title);
  sotWarrant = statementOfTruth(test.info().title);

  if (process.env.RUN_E2E_IN_WELSH === 'true') {
    await performAction('clickButton', home.cymraegLink);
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

test.describe('[Enforcement - Warrant of Possession] @nightly', async () => {
  test('Warrant - As a Claimant I complete "Warrant of Possession Application" with Eviction Details, Defendant Information, Vulnerable People, Property Access, Financial Details, Suspended Order and ClaimantSOT',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-3476` },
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
          journey: enforcementApplication.warrantOfPossessionRadioOption,
          type: enforcementApplication.summaryWritOrWarrantLink,
          label1: enforcementApplication.warrantFeeValidationLabelHidden,
          text1: enforcementApplication.warrantFeeValidationTextHidden,
          label2: enforcementApplication.writFeeValidationLabelHidden,
          text2: enforcementApplication.writFeeValidationTextHidden
        });
      });

      await test.step(`And the user validates the Get quote from Bailiff link`, async () => {
        await performAction('validateGetQuoteFromBailiffLink', {
          type: enforcementApplication.summaryWritOrWarrantLink,
          newPage: enforcementApplication.hceoPageTitleHidden
        });
      });

      await test.step(`And the user expands Save application and return link`, async () => {
        await performAction('expandSummary', enforcementApplication.summarySaveApplicationLink);
      });

      await test.step(`And the user selects the application type`, async () => {
        await performAction('errorValidationYourApplicationPage', enforcementApplication.errorValidation);
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.warrantOfPossessionRadioOption,
          nextPage: nameAndAddressForEviction.mainHeader
        });
      });

      await test.step(`Then the user selects the defendant name and address for eviction`, async () => {
        await performAction('errorValidationNameAndAddressForEvictionPage', nameAndAddressForEviction.errorValidation);
        await performAction('selectNameAndAddressForEviction', {
          question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
          option: nameAndAddressForEviction.yesRadioOption,
          defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
          nextPage: defendantInBreathingSpace.mainHeader
        });
      });

      await test.step(`Then the user selects if the defendant is in breathing space`, async () => {
        await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.noRadioOption,
          nextPage: missedPayments.mainHeader
        });
      });

      await test.step(`Then the user provides the missed payment details`, async () => {
        await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
        await performAction('missedPayments', {
          option: missedPayments.yesRadioOption, nextPage: confirmDefendantsDOB.mainHeader
        });
      });

      await test.step(`And the user enters defendant DOB`, async () => {
        await performAction('errorValidationConfirmDefendantsDOBPage', confirmDefendantsDOB.errorValidation);
        await performAction('confirmDefendantsDOB', {
          question: confirmDefendantsDOB.defendantsDOBQuestion,
          option: confirmDefendantsDOB.yesRadioOption,
          nextPage: knownDefendantsDOBInformation.mainHeader
        });
      });

      await test.step(`And the user answers the known defendant DOB question`, async () => {
        await performAction('errorValidationEnterDefendantsDOBPage', knownDefendantsDOBInformation.errorValidation);
        await performAction('enterDefendantsDOB', {
          label: knownDefendantsDOBInformation.defendantsDOBQuestion,
          input: defendantDetails,
          nextPage: livingInTheProperty.mainHeader
        });
      });

      await test.step(`And the user selects if the people pose risk to bailiff`, async () => {
        await performAction('selectEveryoneLivingAtTheProperty', {
          question: livingInTheProperty.riskToBailiffQuestion,
          option: livingInTheProperty.yesRadioOption,
          nextPage: evictionRisksPosed.mainHeader
        });
      });

      await test.step(`And the user selects the kind of risk they pose to bailiff`, async () => {
        await performAction('errorValidationRiskPosedByEveryonePage', evictionRisksPosed.errorValidation);
        await performAction('selectRiskPosedByEveryoneAtProperty', {
          question: evictionRisksPosed.kindOfRiskQuestion,
          option: [
            evictionRisksPosed.violentOrAggressiveBehaviourCheckbox,
            evictionRisksPosed.historyOfFirearmPossessionCheckbox,
            evictionRisksPosed.criminalOrAntisocialBehaviourCheckbox,
            evictionRisksPosed.verbalOrWrittenThreatsCheckbox,
            evictionRisksPosed.protestGroupCheckbox,
            evictionRisksPosed.policeVisitsCheckbox,
            evictionRisksPosed.aggressiveAnimalsCheckbox,
          ],
          nextPage: violentAggressiveRisk.mainHeader
        });
      });

      await test.step(`And the user enters the details of risk they pose to bailiff`, async () => {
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
          label: policeOrSocialServicesRisk.whyDidThePoliceVisitThePropertyQuestion,
          input: policeOrSocialServicesRisk.whyDidThePoliceVisitThePropertyTextInput,
          nextPage: aggressiveAnimalsRisk.mainHeader
        });
        await performAction('provideRiskPosedByEveryoneAtProperty', {
          label: aggressiveAnimalsRisk.whatKindOfAnimalDoTheyHaveQuestion,
          input: aggressiveAnimalsRisk.whatKindOfAnimalDoTheyHaveTextInput,
          nextPage: vulnerableAdultsChildren.mainHeader
        });
      });

      await test.step(`And the user enters vulnerable people at the property information`, async () => {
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
      });

      await test.step(`And the user enters access to property information`, async () => {
        await performAction('provideDetailsBasedOnRadioOptionSelection', {
          question: propertyAccessDetails.accessToThePropertyQuestion,
          option: propertyAccessDetails.yesRadioOption,
          label: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextLabelHidden,
          input: propertyAccessDetails.whyItsDifficultToAccessToThePropertyTextInputHidden,
          nextPage: additionalInformation.mainHeader
        });
      });

      await test.step(`And provides any additional information to help with eviction`, async () => {
        await performAction('provideDetailsBasedOnRadioOptionSelection', {
          question: additionalInformation.anythingElseQuestion,
          option: additionalInformation.yesRadioOption,
          label: additionalInformation.tellUsAnythingElseTextLabelHidden,
          input: additionalInformation.tellUsAnythingElseTextInput,
          nextPage: languageUsed.mainHeader
        });
      });

      await test.step(`And selects the language used`, async () => {
        await performAction('errorValidationLanguageUsedPage', languageUsed.errorValidation);
        await performAction('selectLanguageUsed', {
          question: languageUsed.whichLanguageUsedQuestion,
          option: languageUsed.englishRadioOption,
          nextPage: sotWarrant.mainHeader
        });
      });

      await test.step(`Then enter the details on the SOT page, verify the CYA page`, async () => {
        await performAction('errorValidationSOT1Page', sotWarrant.errorValidation);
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
          nextPage: checkYourAnswersEnforcement.mainHeader,
          continueButton: sotWarrant.continueButton
        });
      });

      await test.step(`And continue to the pay the claim fee page`, async () => {
        await performAction('continueFromCYAPage', {
          nextPage: payClaimFeeWarrant.mainHeader
        });
      });

      await test.step(`And verify the pay the claim fee page content`, async () => {
        await performAction('selectPayClaimFee', {
          link: payClaimFeeWarrant.payYourApplicationFeeLink
        });
      });
    });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] NonSuspendedOrder @enforcement @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationLabelHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationLabelHidden,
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
    await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: confirmDefendantsDOB.mainHeader});
    await performAction('confirmDefendantsDOB', {
      question: confirmDefendantsDOB.defendantsDOBQuestion,
      option: confirmDefendantsDOB.noRadioOption,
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
      nextPage: languageUsed.mainHeader
    });
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.englishRadioOption,
      nextPage: sotWarrant.mainHeader
    });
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
      nextPage: checkYourAnswersEnforcement.mainHeader,
      continueButton: sotWarrant.continueButton
    });
    await performAction('continueFromCYAPage', {
      nextPage: payClaimFeeWarrant.mainHeader
    });
    await performAction('selectPayClaimFee', {
      link: payClaimFeeWarrant.payYourApplicationFeeLink
    });
  });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [Not sure] - ClaimantSOT @enforcement', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationLabelHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationLabelHidden,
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
    await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: confirmDefendantsDOB.mainHeader});
    await performAction('confirmDefendantsDOB', {
      question: confirmDefendantsDOB.defendantsDOBQuestion,
      option: confirmDefendantsDOB.noRadioOption,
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
      nextPage: languageUsed.mainHeader
    });
    await performAction('selectLanguageUsed', {
      question: languageUsed.whichLanguageUsedQuestion,
      option: languageUsed.englishRadioOption,
      nextPage: sotWarrant.mainHeader
    });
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
      nextPage: checkYourAnswersEnforcement.mainHeader,
      continueButton: sotWarrant.continueButton
    });
    await performAction('continueFromCYAPage', {
      nextPage: payClaimFeeWarrant.mainHeader
    });
    await performAction('selectPayClaimFee', {
      link: payClaimFeeWarrant.payYourApplicationFeeLink
    });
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

  // It will be enabled as part of HDPI-9502
  test('Warrant - Apply for a Warrant of Possession [General application journey] @enforcement', {
    annotation: {
      type: 'issue',
      description: 'General application journey is a placeholder for now,this test will be fully etched out when this is ready to be developed',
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
        option: enforcementApplication.warrantOfPossessionRadioOption,
        nextPage: nameAndAddressForEviction.mainHeader
      });
      await performAction('selectNameAndAddressForEviction', {
        question: nameAndAddressForEviction.nameAndAddressPageForEvictionQuestion,
        option: nameAndAddressForEviction.noRadioOption,
        defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
        nextPage: changeNameAddress.mainHeader
      });
      await performValidation('mainHeader', changeNameAddress.mainHeader);
      await performAction('clickButton', changeNameAddress.continueButton);
      await performValidation('errorMessage', { header: changeNameAddress.eventCouldNotBeCreatedErrorMessageHeader, message: changeNameAddress.errMessageDynamic });

      await performAction('clickLinkAndVerifyNewTabTitle', changeNameAddress.askTheJudgeParagraph, chooseAnApplication.mainHeader);
    });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] NonSuspendedOrder no defendants added @noDefendants @enforcement',
    async () => {
      await performAction('selectEventAndGo', {
        eventType: caseSummary.enforceTheOrderEvent,
        nextPage: enforcementApplication.mainHeader
      });
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('validateWritOrWarrantFeeAmount', {
        journey: enforcementApplication.warrantOfPossessionRadioOption,
        type: enforcementApplication.summaryWritOrWarrantLink,
        label1: enforcementApplication.warrantFeeValidationLabelHidden,
        text1: enforcementApplication.warrantFeeValidationTextHidden,
        label2: enforcementApplication.writFeeValidationLabelHidden,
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
        defendant1NameKnown: submitCaseApiData.submitCasePayloadNoDefendants().defendant1.nameKnown,
        nextPage: defendantInBreathingSpace.mainHeader
      });
      await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
      await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.yesRadioOption, nextPage: missedPayments.mainHeader});
      await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
      await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: confirmDefendantsDOB.mainHeader});
      await performAction('confirmDefendantsDOB', {
        question: confirmDefendantsDOB.defendantsDOBQuestion,
        option: confirmDefendantsDOB.noRadioOption,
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
          evictionRisksPosed.policeVisitsCheckbox,
        ],
        nextPage: protestorGroupRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: protestorGroupRisk.whichGroupMemberQuestion,
        input: protestorGroupRisk.whichGroupMemberTextInput,
        nextPage: policeOrSocialServicesRisk.mainHeader
      });
      await performAction('provideRiskPosedByEveryoneAtProperty', {
        label: policeOrSocialServicesRisk.whyDidThePoliceVisitThePropertyQuestion,
        input: policeOrSocialServicesRisk.whyDidThePoliceVisitThePropertyTextInput,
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
        nextPage: languageUsed.mainHeader
      });
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: sotWarrant.mainHeader
      });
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
        nextPage: checkYourAnswersEnforcement.mainHeader,
        continueButton: sotWarrant.continueButton
      });
      await performAction('continueFromCYAPage', {
        nextPage: payClaimFeeWarrant.mainHeader
      });
      await performAction('selectPayClaimFee', {
        link: payClaimFeeWarrant.payYourApplicationFeeLink
      });
  });

  test('Warrant - Apply for a Warrant of Possession - risk to Bailiff [No] - NonSuspendedOrder only main defendants name known @onlyMain @enforcement',
    async () => {
      await performAction('selectEventAndGo', {
        eventType: caseSummary.enforceTheOrderEvent,
        nextPage: enforcementApplication.mainHeader
      });
      await performValidation('mainHeader', enforcementApplication.mainHeader);
      await performAction('validateWritOrWarrantFeeAmount', {
        journey: enforcementApplication.warrantOfPossessionRadioOption,
        type: enforcementApplication.summaryWritOrWarrantLink,
        label1: enforcementApplication.warrantFeeValidationLabelHidden,
        text1: enforcementApplication.warrantFeeValidationTextHidden,
        label2: enforcementApplication.writFeeValidationLabelHidden,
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
        additionalDefendents: submitCaseApiData.submitCasePayload().additionalDefendants,
        nextPage: defendantInBreathingSpace.mainHeader
      });
      await performAction('isDefendantInBreathingSpace', {option: defendantInBreathingSpace.noRadioOption, nextPage: missedPayments.mainHeader});
      await performAction('missedPayments', {option: missedPayments.yesRadioOption, nextPage: confirmDefendantsDOB.mainHeader});
      await performAction('confirmDefendantsDOB', {
        question: confirmDefendantsDOB.defendantsDOBQuestion,
        option: confirmDefendantsDOB.noRadioOption,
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
        nextPage: languageUsed.mainHeader
      });
      await performAction('selectLanguageUsed', {
        question: languageUsed.whichLanguageUsedQuestion,
        option: languageUsed.englishRadioOption,
        nextPage: sotWarrant.mainHeader,
      });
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
        nextPage: checkYourAnswersEnforcement.mainHeader,
        continueButton: sotWarrant.continueButton
      });
  });

  test('Warrant of Possession - Missed payment: claimant selects No and is directed to the judge permission screen @enforcement @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('validateWritOrWarrantFeeAmount', {
      journey: enforcementApplication.warrantOfPossessionRadioOption,
      type: enforcementApplication.summaryWritOrWarrantLink,
      label1: enforcementApplication.warrantFeeValidationLabelHidden,
      text1: enforcementApplication.warrantFeeValidationTextHidden,
      label2: enforcementApplication.writFeeValidationLabelHidden,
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
});

test.describe('[Enforcement - Delete Draft Application] @nightly', () => {
  test('As a Claimant user, the enforcement draft application can be deleted after selecting a warrant of possession @enforcement @regression', async ({ page, context }) => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
    await performValidation('mainHeader', enforcementApplication.mainHeader);
    await performAction('selectApplicationType', {
      question: enforcementApplication.typeOfApplicationQuestion,
      option: enforcementApplication.warrantOfPossessionRadioOption,
      nextPage: nameAndAddressForEviction.mainHeader,
    });
    await performAction('clickButton', nameAndAddressForEviction.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('resumeDraftApplication');

    // HDPI-6354: delete the draft, then a caseworker enters breathing space (AC01, AC04, AC05, AC06, AC07)
    const caseSummaryUrl = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;
    await test.step('HDPI-6354: draft application is still there when the case is reopened', async () => {
      await performAction('clickButton', enforcementApplication.cancelLink);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.resumeDraftApplicationEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.deleteDraftApplicationEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: claimant deletes the draft application', async () => {
      await performAction('deleteDraftApplication');
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.resumeDraftApplicationEvent, shouldBeAvailable: false });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.deleteDraftApplicationEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: the caseworker logs in and opens the case', async () => {
      CYAStore.getInstance().clearAll();
      await clearBrowserSession(page, context);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', user.hearingCenterAdmin);
      await dismissCookieBanner(page, 'analytics');
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performCMAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
    });

    await test.step('HDPI-6354: the caseworker enters breathing space details and submits', async () => {
      await performAction('selectEventAndGo', {
        eventType: caseSummary.enterBreathingSpaceEvent,
        nextPage: enterBreathingSpace.mainHeader
      });
      await performCMAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
      await performCMAction('validateCheckYourAnswersPage', {
        ...enterBreathingSpacecheckYourAnswers.happyPathConfig,
        referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber
      });
      await performCMAction('submitCheckYourAnswers');
    });

    await test.step('HDPI-6354 AC01: the confirmation shows the case number and property address', async () => {
      await performAction('validateBreathingSpaceConfirmation');
    });

    await test.step('HDPI-6354 AC05: Close and Return goes back to the case with the update banner', async () => {
      await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
      await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
    });

    await test.step('HDPI-6354 AC06: the Summary tab shows the breathing space details', async () => {
      await performAction('validateBreathingSpaceSummaryDetails', {
        referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber
      });
    });

    await test.step('HDPI-6354 AC07: Lift breathing space is offered and Enter breathing space is not', async () => {
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: enterBreathingSpaceCaseworker.liftEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enterBreathingSpaceEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: the claimant logs back in', async () => {
      await clearBrowserSession(page, context);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', { email: user.localAuthorityOrg1Usr1.email, password: process.env.IDAM_PCS_USER_PASSWORD });
      await dismissCookieBanner(page, 'analytics');
    });

    await test.step('HDPI-6354 AC04: Enforce the order is not available to the claimant after breathing space', async () => {
      // Load the case list first so the case page is fetched again, not just re-shown from the same document.
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.confirmEvictionEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: false });
    });
  });

  test('As a Claimant user, the enforcement draft application can be deleted after selecting a writ of possession @enforcement @regression', async ({ page, context }) => {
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
      nextPage: nameAndAddressForEviction.mainHeader,
    });
    await performAction('clickButton', nameAndAddressForEviction.cancelLink);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('resumeDraftApplication');

    // HDPI-6354: delete the draft, then a caseworker enters breathing space (AC01, AC04, AC05, AC06, AC07)
    const caseSummaryUrl = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;
    await test.step('HDPI-6354: draft application is still there when the case is reopened', async () => {
      await performAction('clickButton', enforcementApplication.cancelLink);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.resumeDraftApplicationEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.deleteDraftApplicationEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: claimant deletes the draft application', async () => {
      await performAction('deleteDraftApplication');
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.resumeDraftApplicationEvent, shouldBeAvailable: false });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.deleteDraftApplicationEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: the caseworker logs in and opens the case', async () => {
      CYAStore.getInstance().clearAll();
      await clearBrowserSession(page, context);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', user.hearingCenterAdmin);
      await dismissCookieBanner(page, 'analytics');
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performCMAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
    });

    await test.step('HDPI-6354: the caseworker enters breathing space details and submits', async () => {
      await performAction('selectEventAndGo', {
        eventType: caseSummary.enterBreathingSpaceEvent,
        nextPage: enterBreathingSpace.mainHeader
      });
      await performCMAction('completeBreathingSpaceFormHappyPath', enterBreathingSpace.happyPathConfig);
      await performCMAction('validateCheckYourAnswersPage', {
        ...enterBreathingSpacecheckYourAnswers.happyPathConfig,
        referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber
      });
      await performCMAction('submitCheckYourAnswers');
    });

    await test.step('HDPI-6354 AC01: the confirmation shows the case number and property address', async () => {
      await performAction('validateBreathingSpaceConfirmation');
    });

    await test.step('HDPI-6354 AC05: Close and Return goes back to the case with the update banner', async () => {
      await performAction('clickButton', enterBreathingSpaceCaseworker.closeAndReturnToCaseDetailsButton);
      await performValidation('bannerAlert', enterBreathingSpaceCaseworker.caseUpdatedBannerPattern);
    });

    await test.step('HDPI-6354 AC06: the Summary tab shows the breathing space details', async () => {
      await performAction('validateBreathingSpaceSummaryDetails', {
        referenceNumber: enterBreathingSpace.happyPathConfig.referenceNumber
      });
    });

    await test.step('HDPI-6354 AC07: Lift breathing space is offered and Enter breathing space is not', async () => {
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: enterBreathingSpaceCaseworker.liftEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enterBreathingSpaceEvent, shouldBeAvailable: false });
    });

    await test.step('HDPI-6354: the claimant logs back in', async () => {
      await clearBrowserSession(page, context);
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await dismissCookieBanner(page, 'additional');
      await performAction('login', { email: user.localAuthorityOrg1Usr1.email, password: process.env.IDAM_PCS_USER_PASSWORD });
      await dismissCookieBanner(page, 'analytics');
    });

    await test.step('HDPI-6354 AC04: Enforce the order is not available to the claimant after breathing space', async () => {
      // Load the case list first so the case page is fetched again, not just re-shown from the same document.
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToUrl', caseSummaryUrl);
      await performValidation('mainHeader', caseSummary.mainHeader);
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.confirmEvictionEvent, shouldBeAvailable: true });
      await performValidation('dropdownOption', caseSummary.nextStepEventList, { text: caseSummary.enforceTheOrderEvent, shouldBeAvailable: false });
    });
  });

  test ('As a claimant user, I can resume the draft application of enforcement @enforcement @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enforceTheOrderEvent,
      nextPage: enforcementApplication.mainHeader
    });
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
