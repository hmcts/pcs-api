                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        import { expect, test } from '@utils/test-fixtures';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { home } from '@data/page-data-cy';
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
  changeNameAddress,
  languageUsed,
  confirmDefendantsDOB,
  knownDefendantsDOBInformation,
  statementOfTruth,
  defendantInBreathingSpace,
  missedPayments,
  cannotApplyForWarrantInfo,
  checkYourAnswersEnforcement,
  breathingSpaceNotSure,
  uploadStatement,
  generalApplication,
} from '@data/index.selector.enforcement';
import { confirm } from '@data/page-data-figma/page-data-enforcement-figma/confirm.page.data';
import { serviceRequest } from '@data/page-data';

import {payTheClaimFeeConfirm,
  enforcementApplication as enforcementApplicationEnglish,
} from '@data/page-data-figma/page-data-enforcement-figma';
import { enforcementApplication as enforcementApplicationWelsh } from '@data/page-data-cy/page-data-enforcement-cy';
import { chooseAnApplication } from '@data/index.selector.genApps';

let sotWarrant: ReturnType<typeof statementOfTruth>;

let payClaimFeeWarrant: ReturnType<typeof payTheClaimFeeConfirm>;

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

  payClaimFeeWarrant = payTheClaimFeeConfirm(test.info().title);
  sotWarrant = statementOfTruth(test.info().title);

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
      tag: ['@enforcement', '@WelshEnabled', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-3476` },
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
          journey: enforcementApplication.warrantOfPossessionRadioOption,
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

      await test.step(`Then the user selects if the defendant is in breathing space (HDPI-9502 AC02)`, async () => {
        await performAction('errorValidationIsDefendantInBreathingSpacePage', defendantInBreathingSpace.errorValidation);
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.noRadioOption,
          nextPage: missedPayments.mainHeader
        });
      });

      await test.step(`Then the user provides the missed payment details (HDPI-9502 AC08)`, async () => {
        await performAction('errorValidationMissedPaymentsPage', missedPayments.errorValidation);
        await performAction('missedPayments', {
          option: missedPayments.yesRadioOption, nextPage: uploadStatement.mainHeader
        });
      });

      await test.step(`And the user continues from the upload statement page (HDPI-9502 AC09)`, async () => {
        await performAction('uploadStatement', {
          continueButton: uploadStatement.continueButton,
          nextPage: confirmDefendantsDOB.mainHeader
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

  test('Warrant - Change name and address: claimant needs permission from a judge and cannot continue past the general application page', {
    tag: ['@enforcement', '@WelshEnabled', '@regression'],
    annotation: [
      { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
      { type: 'ac', description: 'AC10, AC11 (Welsh pass, @WelshEnabled). Welsh: tracker row 106 (judge permission page body, subheadings, warning and Ask the judge link shown in English) is an accepted translation limitation; the Welsh test data expects the app\'s English text for those items. AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
    ],
  },
    async () => {
      await test.step('Given the claimant starts a warrant of possession application (HDPI-9502 AC10)', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplication.mainHeader
        });
        await performAction('selectApplicationType', {
          question: enforcementApplication.typeOfApplicationQuestion,
          option: enforcementApplication.warrantOfPossessionRadioOption,
          nextPage: nameAndAddressForEviction.mainHeader
        });
      });
      await test.step('When the claimant says the name and address for the eviction are not correct (HDPI-9502 AC10)', async () => {
        await performAction('selectNameAndAddressForEviction', {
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
        defendant1NameKnown: submitCaseApiData.submitCasePayloadNoDefendants().defendant1.nameKnown,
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
        additionalDefendents: submitCaseApiData.submitCasePayload().additionalDefendants,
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

  test('Warrant - Breathing space: claimant who is not sure sees the not sure page and cannot continue',
    {
      tag: ['@enforcement', '@WelshEnabled', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC03, AC04, AC05, AC06, AC07, AC11 (Welsh pass, @WelshEnabled). AC06: the error stays in English in both languages (Welsh tracker row 109, agreed 22 Dec 2026). AC05 in Welsh: Cancel returns to Partïon achos (case details, first tab) – confirmed expected behaviour by BA, 23 Dec 2026 (Welsh tracker row 110). English returns to Summary. AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
      ],
    },
    async () => {
      await test.step('Given the claimant reaches the breathing space page of a warrant of possession application', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplication.mainHeader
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
      });
      await test.step(`When the claimant selects I'm not sure, then the not sure page is shown (AC03, AC04)`, async () => {
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.imNotSureRadioOption,
          nextPage: breathingSpaceNotSure.mainHeader
        });
        await performAction('validateBreathingSpaceNotSurePage', {
          hiddenElements: [
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSure.whatYouShouldDoParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSure.ifTheInsolvencyServiceParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSure.contactTheCourtByEmailParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSure.contactTheCourtByTelParagraph },
            { elementType: 'h2.govuk-heading-s', text: breathingSpaceNotSure.ifTheInsolvencyServiceConfirmsParagraph },
            { elementType: `a[href="${breathingSpaceNotSure.insolvencyServiceLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSure.contactTheInsolvencyLink },
            { elementType: `a[href="${breathingSpaceNotSure.findACourtLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSure.findACourtLink },
            { elementType: `a[href="${breathingSpaceNotSure.callChargesLinkHrefHidden}"][target="_blank"]`, text: breathingSpaceNotSure.findOutAboutCallChargesLink },
          ],
        });
      });
      await test.step('And the three help links open in a new tab (AC04)', async () => {
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSure.contactTheInsolvencyLink, breathingSpaceNotSure.insolvencyServiceNewTabHeader);
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSure.findACourtLink, breathingSpaceNotSure.findACourtNewTabHeader);
        await performAction('clickLinkAndVerifyNewTabTitle', breathingSpaceNotSure.findOutAboutCallChargesLink, breathingSpaceNotSure.callChargesNewTabHeader);
      });
      await test.step('And Previous returns to the breathing space page (AC07)', async () => {
        await performAction('clickButton', breathingSpaceNotSure.previousButton);
        await performValidation('mainHeader', defendantInBreathingSpace.mainHeader);
      });
      await test.step('And Continue on the not sure page shows an error and the claimant cannot continue (AC06)', async () => {
        await performAction('isDefendantInBreathingSpace', {
          option: defendantInBreathingSpace.imNotSureRadioOption,
          nextPage: breathingSpaceNotSure.mainHeader
        });
        await performAction('clickButton', breathingSpaceNotSure.continueButton);
        await performValidation('errorMessage', {
          header: breathingSpaceNotSure.eventCouldNotBeCreatedErrorMessageHeader,
          message: breathingSpaceNotSure.errorMessageDynamic
        });
      });
      await test.step('And Cancel returns to the case summary (AC05)', async () => {
        await performAction('clickButton', breathingSpaceNotSure.cancelButton);
        if (process.env.RUN_E2E_IN_WELSH === 'true') {
          // Welsh: Cancel returns to Partïon achos – confirmed expected behaviour by BA (Tasnima), 23 Dec 2026, Welsh tracker row 110
          await performValidation('mainHeader', caseSummary.casePartiesHeader);
        } else {
          await performValidation('mainHeader', caseSummary.mainHeader);
        }
      });
    });

  test('Warrant or writ page: fee amounts still show after switching language during the event',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-9502` },
        { type: 'ac', description: 'AC11: language switch on the Warrant or writ page (regression for EXUI-5537, fee placeholders went blank). The full Welsh journey runs with RUN_E2E_IN_WELSH=true. AC12 accessibility: out of scope for this automation (the nightly run\'s axe audit (E2E_A11Y) covers page accessibility).' },
      ],
    },
    async () => {
      test.skip(process.env.RUN_E2E_IN_WELSH === 'true', 'Starts in English; the Welsh run already starts in Welsh');
      await test.step('Given the claimant starts Enforce the order in English', async () => {
        await performAction('selectEventAndGo', {
          eventType: caseSummary.enforceTheOrderEvent,
          nextPage: enforcementApplicationEnglish.mainHeader
        });
      });
      await test.step('When the claimant switches to Welsh, then the fee amounts are still shown (AC11)', async () => {
        await performAction('clickButton', home.cymraegLink);
        await performValidation('mainHeader', enforcementApplicationWelsh.mainHeader);
        await performAction('validateWritOrWarrantFeeAmount', {
          journey: enforcementApplicationEnglish.warrantOfPossessionRadioOption,
          type: enforcementApplicationWelsh.summaryWritOrWarrantLink,
          label1: enforcementApplicationWelsh.warrantFeeValidationParagraphHidden,
          text1: enforcementApplicationWelsh.warrantFeeValidationTextHidden,
          label2: enforcementApplicationWelsh.writFeeValidationParagraphHidden,
          text2: enforcementApplicationWelsh.writFeeValidationTextHidden
        });
      });
      await test.step('And when the claimant switches back to English, the fee amounts are still shown (AC11)', async () => {
        await performAction('clickButton', home.englishLink);
        await performValidation('mainHeader', enforcementApplicationEnglish.mainHeader);
        // The content check last ran while the page was in Welsh; run it again now the page is back in English.
        await performValidation('autoValidatePageContent');
        await performAction('validateWritOrWarrantFeeAmount', {
          journey: enforcementApplicationEnglish.warrantOfPossessionRadioOption,
          type: enforcementApplicationEnglish.summaryWritOrWarrantLink,
          label1: enforcementApplicationEnglish.warrantFeeValidationParagraphHidden,
          text1: enforcementApplicationEnglish.warrantFeeValidationTextHidden,
          label2: enforcementApplicationEnglish.writFeeValidationParagraphHidden,
          text2: enforcementApplicationEnglish.writFeeValidationTextHidden
        });
      });
    });
});

test.describe('[Enforcement - Delete Draft Application] @nightly', () => {
  test('As a Claimant user, the enforcement draft application can be deleted after selecting a warrant of possession @enforcement @regression', async () => {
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

    await test.step('HDPI-6354: caseworker enters breathing space (AC01, AC05, AC06, AC07)', async () => {
      await performAction('enterBreathingSpaceAsCaseworkerInNewSession');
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

  test('As a Claimant user, the enforcement draft application can be deleted after selecting a writ of possession @enforcement @regression', async () => {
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

    await test.step('HDPI-6354: caseworker enters breathing space (AC01, AC05, AC06, AC07)', async () => {
      await performAction('enterBreathingSpaceAsCaseworkerInNewSession');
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
