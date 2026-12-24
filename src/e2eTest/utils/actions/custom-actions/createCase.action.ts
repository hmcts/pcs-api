import { resolveLdFlagged } from '@utils/actions/custom-actions/launchDarkly.action';
import {actionData, actionRecord, IAction} from '@utils/interfaces';
import test, {expect, Page} from '@playwright/test';
import {getCaseTypeId} from '@utils/common/caseType.utils';
import {waitForSpinner} from '@utils/common/locator.utils';
import {performAction, performActions, performValidation} from '@utils/controller';
import {
  borderPostcode,
  userIneligible,
  whatAreYourGroundsForPossessionWales,
  user
} from '@data/page-data';
import {
  introductoryDemotedOrOtherGroundsForPossession,
  groundsForPossessionRentArrears,
  dailyRentAmount,
  noticeDetails,
  uploadAdditionalDocuments,
  demotionOfTenancyOrderReason,
  rentArrearsOrBreachOfTenancyGround,
  statementOfExpressTerms,
  suspensionOfRightToBuyOrderReason,
  suspensionToBuyDemotionOfTenancyOrderReasons,
  underlesseeMortgageeDetails,
  checkingNoticeWales,
  addCaseNote
} from '@data/page-data-figma';
import {LONG_TIMEOUT, MEDIUM_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT, actionRetries, waitForPageRedirectionTimeout} from 'playwright.config';
import {checkYourAnswersCaseNote} from '@data/page-data/checkYourAnswersCaseNote.page.data';
import {compareMaps} from '@utils/common/compareMaps.util';
import {caseInfo, defendantUserDetails} from './createCaseAPI.action';
import {createCaseApiData} from '@data/api-data';
import {formatCaseStateText, formatCurrency, formatDate, formatDateTime, formatUploadDocName, formatText, formatWord} from '@utils/common/string.utils';
import {noc} from "@data/page-data-figma/page-data-legalRepresentative/noc.page.data";
import {clientDetails} from "@data/page-data-figma/page-data-legalRepresentative/clientDetails.page.data";
import {checkAndSubmit} from "@data/page-data-figma/page-data-legalRepresentative/checkAndSubmit.page.data";
import {somethingWentWrong} from "@data/page-data-figma/page-data-legalRepresentative/somethingWentWrong.page.data";
import {
  noticeOfChangeSuccessful
} from "@data/page-data-figma/page-data-legalRepresentative/noticeOfChangeSuccessful.page.data";
// Welsh data when RUN_E2E_IN_WELSH=true, English otherwise (pages with no Welsh file stay English).
import {
  additionalReasonsForPossession,
  addressCheckYourAnswers,
  addressDetails,
  alternativesToPossession,
  caseSummary,
  checkYourAnswers,
  checkingNotice,
  claimLanguageUsed,
  claimType,
  claimantCircumstances,
  claimantInformation,
  claimantType,
  completingYourClaim,
  confirm,
  contactPreferences,
  createCase,
  defendantCircumstances,
  defendantDetails,
  generalApplication,
  groundsForPossession,
  home,
  housingPossessionClaim,
  mediationAndSettlement,
  moneyJudgment,
  preactionProtocol,
  provideMoreDetailsOfClaim,
  reasonsForPossession,
  rentArrears,
  rentDetails,
  resumeClaim,
  resumeClaimOptions,
  statementOfTruth,
  tenancyLicenceDetails,
  underlesseeMortgageeEntitledToClaimRelief,
  wantToUploadDocuments,
  whatAreYourGroundsForPossession
} from '@data/index.selector.commonComponent';
import { dismissCookieBanner } from '@config/cookie-banner';
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { reloadWhileTranslationInProgress, switchToWelshIfEnabled } from '@utils/common/welsh.utils';
import { CaseManagementCommonUtils } from './custom-actions-caseManagement/caseManagementUtils.action';
export let caseNumber: string;
export let claimantsName: string;
export let addressInfo: { buildingStreet: string; townCity: string; engOrWalPostcode: string };
export let allPartyDetails: string[] = [];

export const addressInfoCaseTab = {
  buildingStreet: createCaseApiData.createCasePayload.propertyAddress.AddressLine1,
  addressLine2: createCaseApiData.createCasePayload.propertyAddress.AddressLine2,
  townCity: createCaseApiData.createCasePayload.propertyAddress.PostTown,
  engOrWalPostcode: createCaseApiData.createCasePayload.propertyAddress.PostCode
};
export const caseTabMap = new Map<string, string>();

export class CreateCaseAction implements IAction {
  async execute(page: Page, action: string, fieldName: actionData | actionRecord, data?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['housingPossessionClaim', () => this.housingPossessionClaim()],
      ['selectAddress', () => this.selectAddress(page, fieldName)],
      ['submitAddressCheckYourAnswers', () => this.submitAddressCheckYourAnswers()],
      ['provideMoreDetailsOfClaim', () => this.provideMoreDetailsOfClaim(page)],
      ['selectResumeClaimOption', () => this.selectResumeClaimOption(fieldName)],
      ['extractCaseIdFromAlert', () => this.extractCaseIdFromAlert(page)],
      ['selectClaimantType', () => this.selectClaimantType(fieldName)],
      ['reloginAndFindTheCase', () => this.reloginAndFindTheCase(fieldName, page)],
      ['addDefendantDetails', () => this.addDefendantDetails(page, fieldName as actionRecord)],
      ['selectJurisdictionCaseTypeEvent', () => this.selectJurisdictionCaseTypeEvent(page)],
      ['enterTestAddressManually', () => this.enterTestAddressManually(page, fieldName as actionRecord)],
      ['selectClaimType', () => this.selectClaimType(fieldName)],
      ['selectClaimantName', () => this.selectClaimantName(page, fieldName)],
      ['selectContactPreferences', () => this.selectContactPreferences(fieldName as actionRecord)],
      ['selectRentArrearsPossessionGround', () => this.selectRentArrearsPossessionGround(fieldName as actionRecord)],
      ['selectGroundsForPossession', () => this.selectGroundsForPossession(fieldName as actionRecord)],
      ['selectPreActionProtocol', () => this.selectPreActionProtocol(fieldName)],
      ['selectMediationAndSettlement', () => this.selectMediationAndSettlement(fieldName as actionRecord)],
      ['selectNoticeOfYourIntention', () => this.selectNoticeOfYourIntention(fieldName as actionRecord)],
      ['selectNoticeDetails', () => this.selectNoticeDetails(fieldName as actionRecord)],
      ['selectNoticeDetailsWales', () => this.selectNoticeDetailsWales(fieldName as actionRecord)],
      ['selectBorderPostcode', () => this.selectBorderPostcode(fieldName)],
      ['selectTenancyOrLicenceDetails', () => this.selectTenancyOrLicenceDetails(fieldName as actionRecord)],
      ['selectOtherGrounds', () => this.selectYourPossessionGrounds(fieldName as actionRecord)],
      ['selectYourPossessionGrounds', () => this.selectYourPossessionGrounds(fieldName as actionRecord)],
      ['enterReasonForPossession', () => this.enterReasonForPossession(fieldName)],
      ['selectRentArrearsOrBreachOfTenancy', () => this.selectRentArrearsOrBreachOfTenancy(fieldName)],
      ['provideRentDetails', () => this.provideRentDetails(fieldName as actionRecord)],
      ['selectDailyRentAmount', () => this.selectDailyRentAmount(fieldName as actionRecord)],
      ['selectClaimantCircumstances', () => this.selectClaimantCircumstances(fieldName as actionRecord)],
      ['provideDetailsOfRentArrears', () => this.provideDetailsOfRentArrears(fieldName as actionRecord)],
      ['selectAlternativesToPossession', () => this.selectAlternativesToPossession(fieldName as actionRecord)],
      ['selectHousingAct', () => this.selectHousingAct(fieldName)],
      ['selectStatementOfExpressTerms', () => this.selectStatementOfExpressTerms(fieldName)],
      ['enterReasonForSuspensionOrder', () => this.enterReasonForSuspensionOrder(fieldName)],
      ['enterReasonForDemotionOrder', () => this.enterReasonForDemotionOrder(fieldName)],
      ['enterReasonForSuspensionAndDemotionOrder', () => this.enterReasonForSuspensionAndDemotionOrder(fieldName as actionRecord)],
      ['selectMoneyJudgment', () => this.selectMoneyJudgment(fieldName)],
      ['selectLanguageUsed', () => this.selectLanguageUsed(fieldName as actionRecord)],
      ['selectDefendantCircumstances', () => this.selectDefendantCircumstances(fieldName as actionRecord)],
      ['selectApplications', () => this.selectApplications(fieldName)],
      ['completingYourClaim', () => this.completingYourClaim(fieldName)],
      ['selectAdditionalReasonsForPossession', () => this.selectAdditionalReasonsForPossession(fieldName)],
      ['selectUnderlesseeOrMortgageeEntitledToClaim', () => this.selectUnderlesseeOrMortgageeEntitledToClaim(fieldName as actionRecord)],
      ['selectUnderlesseeMortgageeDetails', () => this.selectUnderlesseeMortgageeDetails(page, fieldName as actionRecord)],
      ['wantToUploadDocuments', () => this.wantToUploadDocuments(fieldName as actionRecord)],
      ['uploadAdditionalDocs', () => this.uploadAdditionalDocs(fieldName as actionRecord)],
      ['selectStatementOfTruth', () => this.selectStatementOfTruth(fieldName as actionRecord)],
      ['selectAnEvent', () => this.selectAnEvent(fieldName as actionRecord)],
      ['claimSaved', () => this.claimSaved()],
      ['payClaimFee', () => this.payClaimFee()],
      ['validateDefendantDetails', () => this.validateDefendantDetails(page, fieldName as actionRecord)],
      ['validateClaimantDetails', () => this.validateClaimantDetails(page, fieldName as actionRecord)],
      ['addCaseNotes', () => this.addCaseNotes(page, fieldName as actionRecord)],
      ['validateCaseNotesDetails', () => this.validateCaseNotesDetails(page, fieldName as actionRecord)],
      ['validateCaseSummaryDetails', () => this.validateCaseSummaryDetails(page, fieldName as actionRecord)],
      ['validateCaseFileViewFolders', () => this.validateCaseFileViewFolders(page, fieldName as actionData)],
      ['validateCaseFileViewIndividualFolder', () => this.validateCaseFileViewIndividualFolder(page, fieldName as actionRecord)],
      ['validateCaseListTable', () => this.validateCaseListTable(page, fieldName as actionRecord)],
      ['validateTabAccess', () => this.validateTabAccess(page, fieldName as actionRecord)],
      ['validateTabNotPresent', () => this.validateTabNotPresent(page, fieldName as actionRecord)],
      ['noticeOfChange', () => this.noticeOfChange(fieldName as actionRecord)],
      ['clientDetails', () => this.clientDetails(fieldName as actionRecord)],
      ['checkAndSubmit', () => this.checkAndSubmit(fieldName as actionRecord)],
      ['verifyChangeLink', () => this.verifyChangeLink(fieldName as actionRecord)],
      ['validateErrorPage', () => this.validateErrorPage(fieldName as actionRecord)],
      ['noticeOfChangeSuccessful', () => this.noticeOfChangeSuccessful( page, fieldName as actionRecord)],
      ['createPartialClaimDetails', () => this.createPartialClaimDetails()],
      ['resumePartialClaim', () => this.resumePartialClaim()],
      ['selectAnEvent', () => this.selectAnEvent(fieldName as actionRecord)],
      ['getAllPartyDetails', () => this.getAllPartyDetails(fieldName as actionRecord)],

    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async selectAnEvent(event: actionRecord) {
    await performAction('select', caseSummary.nextStepEventList, event.eventType);
    await performAction('clickButton', caseSummary.go);
  }

  private async housingPossessionClaim() {
    /* The performValidation call below needs to be updated to:
   await performValidation('mainHeader', housingPossessionClaim.mainHeader);
   once we get the new story, as the previous story (HDPI-1254) has been implemented with 2-page headers. */
    await performValidation('text', {
      'text': housingPossessionClaim.mainHeader,
      'elementType': 'heading'
    });
    await performValidation('text', {
      'text': housingPossessionClaim.claimFeeText,
      'elementType': 'paragraph'
    });
    await performAction('clickButton', housingPossessionClaim.continue);
  }

  private async selectJurisdictionCaseTypeEvent(page: Page) {
    await reloadWhileTranslationInProgress(page);
    await performActions('Case option selection'
      , ['select', createCase.jurisdictionLabel, createCase.possessionsJurisdiction]
      , ['select', createCase.caseTypeLabel, createCase.caseType.civilPossessions]
      , ['select', createCase.eventLabel, createCase.makeAPossessionClaimEvent]);
    await page.waitForLoadState('load');
    await page.locator('.spinner-container').waitFor({ state: 'detached', timeout: MEDIUM_TIMEOUT }).catch(() => { });
    await performAction('clickButtonAndVerifyPageNavigation', createCase.start, housingPossessionClaim.mainHeader);
  }

  private async selectAddress(page: Page, caseData: actionData) {
    const address = caseData as { postcode: string; addressIndex: number };
    await performActions(
      'Find Address based on postcode',
      ['inputText', addressDetails.enterUKPostcodeTextLabel, address.postcode],
      ['clickButton', addressDetails.findAddressButton],
      ['select', addressDetails.addressSelectLabel, address.addressIndex]
    );
    addressInfo = {
      buildingStreet: await page.getByLabel(addressDetails.buildingAndStreetTextLabel).inputValue(),
      townCity: await page.getByLabel(addressDetails.townOrCityTextLabel).inputValue(),
      engOrWalPostcode: address.postcode
    };
    await performAction('clickButton', addressDetails.continueButton);
  }

  private async submitAddressCheckYourAnswers() {
    await performAction('clickButton', addressCheckYourAnswers.saveAndContinueButton);
  }

  private async extractCaseIdFromAlert(page: Page): Promise<void> {
    // .first(): the banner region can hold several alerts.
    const alert = page.locator('div.alert-message').first();
    await alert.waitFor({ state: 'visible', timeout: LONG_TIMEOUT });
    const text = await alert.innerText();
    caseNumber = text.match(/#([\d-]+)/)?.[1] as string;
    if (!caseNumber) {
      throw new Error(`Case ID not found in alert message: "${text}"`);
    }
  }

  private async selectResumeClaimOption(caseData: actionData) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: resumeClaimOptions.resumeClaimQuestion, option: caseData });
    await performAction('clickButtonAndVerifyPageNavigation', resumeClaimOptions.continue, claimantInformation.mainHeader);
  }

  private async selectClaimantType(caseData: actionData) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: claimantType.whoIsTheClaimantQuestion, option: caseData });
    if (caseData === claimantType.englandRegisteredProviderForSocialHousingDynamicRadioOption || caseData === claimantType.walesCommunityLandlordDynamicRadioOption) {
      await performAction('clickButtonAndVerifyPageNavigation', claimantType.continueButton, claimType.mainHeader);
    }
    else {
      await performAction('clickButtonAndVerifyPageNavigation', claimantType.continueButton, userIneligible.mainHeader);
    }
  }

  private async selectClaimType(caseData: actionData) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: claimType.isThisAClaimAgainstQuestion, option: caseData });
    if (caseData === claimType.yesRadioOption) {
      await performAction('clickButtonAndVerifyPageNavigation', claimType.continueButton, userIneligible.mainHeader);
    } else {
      await performAction('clickButton', claimType.continueButton);
    }
  }

  private async extractClaimantName(page: Page, caseData: string): Promise<string> {
    const loc = page.locator(`dl.case-field > dt.case-field__label:has-text("${caseData}")`)
      .locator('xpath=../..')
      .locator('span.text-16');
    return await loc.innerText();
  }

  private async selectGroundsForPossession(possessionGrounds: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    let groundsForPossessionQuestion = groundsForPossession.areYouClaimingPossessionQuestion;
    if (possessionGrounds.rentArrears == groundsForPossession.noRadioOption) {
      groundsForPossessionQuestion = introductoryDemotedOrOtherGroundsForPossession.doYouHaveGroundsForPossessionQuestion;
    }
    await performAction('clickRadioButton', { question: groundsForPossessionQuestion, option: possessionGrounds.groundsRadioInput });
    if (possessionGrounds.groundsRadioInput == groundsForPossession.yesRadioOption) {
      if (possessionGrounds.grounds) {
        await performAction('check', { question: groundsForPossessionRentArrears.whatAreYourGroundsForPossessionQuestion, option: possessionGrounds.grounds });
        if ((possessionGrounds.grounds as Array<string>).includes(introductoryDemotedOrOtherGroundsForPossession.otherHiddenCheckbox)) {
          await performAction('inputText', introductoryDemotedOrOtherGroundsForPossession.enterYourGroundsHiddenTextLabel, introductoryDemotedOrOtherGroundsForPossession.enterYourGroundsInput);
        }
      }
    }
    await performAction('clickButton', groundsForPossession.continueButton);
  }

  private async selectPreActionProtocol(caseData: actionData) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: preactionProtocol.haveYouFollowedThePreactionQuestion, option: caseData });
    if (caseData === 'No' && addressInfo.townCity !== addressDetails.walesTownOrCityTextInput) {
      await performAction('inputText', preactionProtocol.explainWhyYouHaveNoFollowedHiddenTextLabel, preactionProtocol.explainWhyYouHaveNoFollowedHiddenTextInput);
    }
    await performAction('clickButton', preactionProtocol.continueButton);
  }

  private async selectNoticeOfYourIntention(caseData: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: caseData.question, option: caseData.option });
    if (caseData.option === checkingNotice.yesRadioOption && caseData.typeOfNotice) {
      await performAction('inputText', checkingNotice.typeOfNoticeHiddenTextLabel, checkingNotice.typeOfNoticeHiddenTextInput);
    }
    await performAction('clickButton', checkingNotice.continueButton);
  }

  private async selectBorderPostcode(option: actionData) {
    await performAction('clickRadioButton', { question: borderPostcode.isProtpertyLocatedInEnglandOrWalesQuestion, option: option });
    await performAction('clickButton', borderPostcode.continueButton);
  }

  private async selectClaimantName(page: Page, caseData: actionData) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: claimantInformation.IsCorrectClaimantNameQuestion, option: caseData });
    if (caseData == claimantInformation.noRadioOption) {
      await performAction('inputText', claimantInformation.whatIsCorrectClaimantNameHiddenQuestion, claimantInformation.ClaimantNameTextInput);
    }
    claimantsName = caseData == "No" ? claimantInformation.ClaimantNameTextInput : await this.extractClaimantName(page, claimantInformation.yourClaimantNameRegisteredParagraph);
    await performAction('clickButton', claimantInformation.continueButton);
  }

  private async selectContactPreferences(preferences: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    const prefData = preferences as {
      notifications: string;
      correspondenceAddress: string;
      phoneNumber?: string;
    };
    await performAction('clickRadioButton', {
      question: contactPreferences.doYouWantToUseQuestion,
      option: preferences.notifications
    });
    if (preferences.notifications === contactPreferences.noRadioOption) {
      await performAction('inputText', contactPreferences.enterEmailAddressHiddenTextLabel, contactPreferences.enterEmailAddressTextInput);
    }
    await performAction('clickRadioButton', {
      question: contactPreferences.doYouWantDocumentsToQuestion,
      option: preferences.correspondenceAddress
    });
    if (preferences.correspondenceAddress === contactPreferences.noRadioOption) {
      await performActions(
        'Find Address based on postcode',
        ['inputText', addressDetails.enterUKPostcodeTextLabel, addressDetails.englandCourtAssignedPostcodeTextInput],
        ['clickButton', addressDetails.findAddressButton],
        ['select', addressDetails.addressSelectLabel, addressDetails.addressIndex]
      );
    }
    if (prefData.phoneNumber) {
      await performAction('clickRadioButton', {
        question: contactPreferences.doYouWantToProvideQuestion,
        option: prefData.phoneNumber
      });
      if (prefData.phoneNumber === contactPreferences.yesRadioOption) {
        await performAction('inputText', contactPreferences.enterPhoneNumberHiddenTextLabel, contactPreferences.enterPhoneNumberTextInput);
      }
    }
    await performAction('clickButton', contactPreferences.continueButton);
  }

  private async addDefendantDetails(page: Page, defendantData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: defendantDetails.doYouKnowTheDefendantsNameQuestion,
      option: defendantData.nameOption,
    });
    if (defendantData.nameOption === defendantDetails.yesRadioOption) {
      await performAction('inputText', defendantDetails.defendantsFirstNameHiddenTextLabel, defendantData.firstName);
      await performAction('inputText', defendantDetails.defendantsLastNameHiddenTextLabel, defendantData.lastName);
    }
    await performAction('clickRadioButton', {
      question: defendantDetails.doYouKnowTheDefendantsQuestion,
      option: defendantData.correspondenceAddressOption,
    });
    if (defendantData.correspondenceAddressOption === defendantDetails.yesRadioOption) {
      await performAction('clickRadioButton', {
        question: defendantDetails.isTheDefendantsAddressForServiceHiddenQuestion,
        option: defendantData.correspondenceAddressSameOption,
      });
      if (defendantData.correspondenceAddressSameOption === defendantDetails.noRadioOption) {
        await performActions(
          'Find Address based on postcode',
          ['inputText', addressDetails.enterUKPostcodeTextLabel, defendantData.address],
          ['clickButton', addressDetails.findAddressButton],
          ['select', addressDetails.addressSelectLabel, addressDetails.addressIndex]
        );
      }
    }
    const numAdditionalDefendants = Number(defendantData.numberOfDefendants) || 0;
    await performAction('clickRadioButton', {
      question: defendantDetails.doYouNeedToAddQuestion,
      option: defendantData.addAdditionalDefendantsOption,
    });
    if (defendantData.addAdditionalDefendantsOption === defendantDetails.yesRadioOption && numAdditionalDefendants > 0) {
      for (let i = 0; i < numAdditionalDefendants; i++) {
        await performAction('clickButton', defendantDetails.addNewHiddenButton);
        const index = i + 1;
        const nameQuestion = defendantDetails.doYouKnowTheDefendantsNameQuestion;
        const nameOption = defendantData[`name${index}Option`] || defendantDetails.noRadioOption;
        // "Add new" appends a block addressed by index, and clickRadioButton uses a non-polling count().
        await page.locator(`legend:has-text("${nameQuestion}")`)
          .nth(index)
          .waitFor({ state: 'attached', timeout: MEDIUM_TIMEOUT })
          .catch(() => undefined);
        await performAction('clickRadioButton', {
          question: nameQuestion,
          option: nameOption,
          index,
        });
        if (nameOption === defendantDetails.yesRadioOption) {
          await performAction('inputText', {text: defendantDetails.defendantsFirstNameHiddenTextLabel, index: index}, `${defendantData.firstName}${index}`);
          await performAction('inputText', {text: defendantDetails.defendantsLastNameHiddenTextLabel, index:index}, `${defendantData.lastName}${index}`
          );
        }
        const addressQuestion = defendantDetails.doYouKnowTheDefendantsQuestion;
        const correspondenceAddressOption =
          defendantData[`correspondenceAddress${index}Option`] || defendantDetails.noRadioOption;
        await performAction('clickRadioButton', {
          question: addressQuestion,
          option: correspondenceAddressOption,
          index,
        });
        const correspondenceAddressSameOption =
          defendantData[`correspondenceAddressSame${index}Option`] || defendantDetails.noRadioOption;
        if (correspondenceAddressOption === defendantDetails.yesRadioOption) {
          await performAction('clickRadioButton', {
            question: defendantDetails.isTheDefendantsAddressForServiceHiddenQuestion,
            option: correspondenceAddressSameOption,
            index,
          });
        }
      }
    }
    await performAction('clickButton', defendantDetails.continueButton);
  }

  private async selectRentArrearsPossessionGround(rentArrearsPossession: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('check', {question: groundsForPossessionRentArrears.whatAreYourGroundsForPossessionQuestion, option: rentArrearsPossession.rentArrears});
    await performAction('clickRadioButton', {question: groundsForPossessionRentArrears.doYouHaveAnyOtherAdditionalDynamicQuestion, option: rentArrearsPossession.otherGrounds});
    await performAction('clickButton', groundsForPossessionRentArrears.continueButton);
  }

  private async selectTenancyOrLicenceDetails(tenancyData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: tenancyLicenceDetails.whatTypeOfTenancyOrQuestion, option: tenancyData.tenancyOrLicenceType});
    if (tenancyData.tenancyOrLicenceType === tenancyLicenceDetails.otherRadioOption) {
      await performAction('inputText', tenancyLicenceDetails.giveDetailsOfTheTypeHiddenTextLabel, tenancyLicenceDetails.detailsOfLicenceTextInput);
    }
    if (tenancyData.day && tenancyData.month && tenancyData.year) {
      await performActions(
        'Enter Date',
        ['inputText', tenancyLicenceDetails.dayTextLabel, tenancyData.day],
        ['inputText', tenancyLicenceDetails.monthTextLabel, tenancyData.month],
        ['inputText', tenancyLicenceDetails.yearTextLabel, tenancyData.year]);
    }
    await performAction('clickRadioButton', {question: tenancyData.question, option: tenancyData.option});
    if (tenancyData.files) {
      await performAction('uploadFile', tenancyData.files);
    }
    if (tenancyData.reason) {
      await performAction('inputText', tenancyLicenceDetails.explainWhyHiddenTextLabel, tenancyData.reason);
    }
    await performAction('clickButton', tenancyLicenceDetails.continueButton);
  }

  private async selectYourPossessionGrounds(possessionGrounds: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    if (!possessionGrounds) {
      await performAction('clickButton', whatAreYourGroundsForPossession.continueButton);
      return;
    }
    for (const key of Object.keys(possessionGrounds)) {
      switch (key) {
        case 'discretionary':
          await performAction('check', {question: whatAreYourGroundsForPossession.discretionary.discretionaryGroundsCategoryQuestion, option: possessionGrounds.discretionary});
          if (
            (possessionGrounds.discretionary as Array<string>).includes(
              whatAreYourGroundsForPossessionWales.discretionary.estateManagementGrounds
            )
          ) {
              await performAction('check', {question: whatAreYourGroundsForPossessionWales.estateManagementGroundsHiddenQuestion, option: possessionGrounds.discretionaryEstateGrounds});          }
          break;
        case 'mandatory':
          await performAction('check', { question: whatAreYourGroundsForPossession.mandatory.mandatoryGroundsCategoryQuestion, option: possessionGrounds.mandatory });
          if (String(possessionGrounds.mandatory) === 'Antisocial behaviour') {
            await performAction('check', {question: whatAreYourGroundsForPossession.mandatoryAbsoluteGrounds.absoluteGroundQuestion, option: possessionGrounds.mandatoryAbsolute});
          }
          break;
        case 'mandatoryAccommodation':
          await performAction('check', {question: whatAreYourGroundsForPossession.mandatoryWithAccommodation.mandatoryWithAccommodationGroundsCategoryQuestion, option: possessionGrounds.mandatoryAccommodation});
          break;
        case 'discretionaryAccommodation':
          await performAction('check', {question: whatAreYourGroundsForPossession.discretionaryWithAccommodation.discretionaryWithAccommodationGroundsCategoryQuestion, option: possessionGrounds.discretionaryAccommodation});
          break;
        case 'other':
          await performAction('check', {question: whatAreYourGroundsForPossession.additionalGrounds, option: possessionGrounds.other});
          await performAction('inputText', whatAreYourGroundsForPossession.giveDetailsHiddenTextLabel, whatAreYourGroundsForPossession.giveDetailsHiddenTextInput);
          break;
      }
    }
    await performAction('clickButton', whatAreYourGroundsForPossession.continueButton);
  }

  private async selectRentArrearsOrBreachOfTenancy(grounds: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    const rentArrearsOrBreachOfTenancyGrounds = grounds as {
      rentArrearsOrBreach: string[];
    }
    await performAction('check', rentArrearsOrBreachOfTenancyGrounds.rentArrearsOrBreach);
    await performAction('clickButton', rentArrearsOrBreachOfTenancyGround.continueButton);
  }

  private async enterReasonForPossession(reasons: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    if (!Array.isArray(reasons)) {
      throw new Error(`EnterReasonForPossession expected an array, but received ${typeof reasons}`);
    }
    for (let n = 0; n < reasons.length; n++) {
      const reason = String(reasons[n]).trim();
      const needsGrounds = /^(other|no)$/i.test(reason);
      const reasonDisplay = needsGrounds ? `${reason} grounds` : reason;
      await performValidation('text', { text: reasonsForPossession.giveDetailsAboutYourReasonsForPossessionHintText, "elementType": 'paragraph', "index": n });
      await performAction('inputText', { text: `${reasonsForPossession.giveDetailsAboutYourReasonsForPossessionTextLabel} (${reasonDisplay})` }, reasonsForPossession.detailsAboutYourReason + "-" + reasons[n]);
    }
    await performAction('clickButton', reasonsForPossession.continue);
  }

  private async selectMediationAndSettlement(mediationSettlement: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: mediationAndSettlement.haveYouAttemptedMediationWithQuestion,
      option: mediationSettlement.attemptedMediationWithDefendantsOption
    });
    await performAction('clickRadioButton', {
      question: mediationAndSettlement.haveYouTriedToReachQuestion,
      option: mediationSettlement.settlementWithDefendantsOption
    });
    await performAction('clickButton', mediationAndSettlement.continueButton);
  }

  private async selectNoticeDetails(noticeData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: noticeDetails.howDidYouServeTheQuestion, option: noticeData.howDidYouServeNotice});
    if (noticeData.explanationLabel && noticeData.explanation) {
      await performAction('inputText', noticeData.explanationLabel, noticeData.explanation);
    }
    if (noticeData.day && noticeData.month && noticeData.year) {
      await performActions('Enter Date',
        ['inputText', noticeDetails.dayHiddenTextLabel, noticeData.day],
        ['inputText', noticeDetails.monthHiddenTextLabel, noticeData.month],
        ['inputText', noticeDetails.yearHiddenTextLabel, noticeData.year]);
    }
    if (noticeData.hour && noticeData.minute && noticeData.second) {
      await performActions('Enter Time',
        ['inputText', noticeDetails.hourHiddenTextLabel, noticeData.hour],
        ['inputText', noticeDetails.minuteHiddenTextLabel, noticeData.minute],
        ['inputText', noticeDetails.secondHiddenTextLabel, noticeData.second]);
    }
    await performAction('clickRadioButton', {
      question: noticeData.uploadNoticeQuestion,
      option: noticeData.uploadNoticeOption
    });
    if (noticeData.files && noticeData.uploadNoticeOption === 'Yes, I can upload a copy of the notice served') {
      await performAction('uploadFile', noticeData.files);
    } else {
      await performAction('inputText', noticeDetails.whyYouCannotUploadHiddenTextLabel, noticeDetails.whyYouCannotUploadHiddenTextInput);
    }
    await performAction('clickButton', noticeDetails.continueButton);
  }

  private async selectNoticeDetailsWales(noticeData: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performAction('clickRadioButton', { question: noticeData.question, option: noticeData.haveYouServedNoticeToQuestion });
    if (noticeData.haveYouServedNoticeToQuestion === checkingNoticeWales.noRadioOption) {
      await performValidation('text', { "text": checkingNoticeWales.ifThisIsAPossessionParagraph, "elementType": "paragraph" });
      await performValidation('text', { "text": checkingNoticeWales.eachGroundRequiresParagraph, "elementType": "paragraph" });
      await performValidation('text', { "text": checkingNoticeWales.haveYouServedNoticeToQuestion, "elementType": "paragraph" });
      await performValidation('text', { "text": checkingNoticeWales.youMustMakeAStatementHiddenParagraph, "elementType": "paragraph" });
      await performValidation('text', { "text": checkingNoticeWales.characterLimitHiddenHintText, "elementType": "paragraph" });
      if (noticeData.walesNoticeStatement) {
        await performAction('inputText', checkingNoticeWales.enterStatementHiddenTextLabel, noticeData.walesNoticeStatement);
      }
    }
    await performAction('clickButton', checkingNoticeWales.continueButton);
  }

  private async provideRentDetails(rentFrequency: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('inputText', rentDetails.howMuchIsTheRentQuestion, rentFrequency.rentAmount);
    await performAction('clickRadioButton', {question: rentDetails.howFrequentlyShouldRentBePaidQuestion, option: rentFrequency.rentFrequencyOption});
    if(rentFrequency.rentFrequencyOption == rentDetails.otherRadioOption){
      await performAction('inputText', rentDetails.enterFrequencyHiddenTextLabel, rentFrequency.inputFrequency);
      await performAction('inputText', rentDetails.enterTheAmountPerDayHiddenTextLabel, rentFrequency.unpaidRentAmountPerDay);
    }
    await performAction('clickButton', rentDetails.continueButton);
  }

  private async selectDailyRentAmount(dailyRentAmountData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performValidation('text', {
      text: dailyRentAmount.basedOnYourPreviousAnswersParagraph + `${dailyRentAmountData.calculateRentAmount}`,
      elementType: 'paragraph'
    });
    await performAction('clickRadioButton', {question: dailyRentAmount.isTheAmountPerDayQuestion, option: dailyRentAmountData.unpaidRentInteractiveOption});
    if(dailyRentAmountData.unpaidRentInteractiveOption == dailyRentAmount.noRadioOption){
      await performAction('inputText', dailyRentAmount.enterAmountPerDayHiddenTextLabel, dailyRentAmountData.unpaidRentAmountPerDay);
    }
    await performAction('clickButton', dailyRentAmount.continueButton);
  }

  private async selectClaimantCircumstances(claimantCircumstance: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    const nameClaimant = claimantsName.substring(claimantsName.length - 1) == 's' ? `${claimantsName}’` : `${claimantsName}’s`;
    await performAction('clickRadioButton', {
      question: claimantCircumstances.isThereAnyInfoDynamicQuestion.replace("claimant", nameClaimant),
      option: claimantCircumstance.circumstanceOption
    }
    );
    if (claimantCircumstance.circumstanceOption == claimantCircumstances.yesRadioOption) {
      await performAction('inputText', claimantCircumstances.giveDetailsAboutHiddenDynamicParagraph.replace("claimant", nameClaimant), claimantCircumstance.claimantInput);
    }
    // The Check your answers page can word these questions differently from this page (it does in Welsh).
    const cyaStore = CYAStore.getInstance();
    cyaStore.renameCapturedQuestion(claimantCircumstances.isThereAnyInfoDynamicQuestion.replace("claimant", nameClaimant),
      claimantCircumstances.cyaIsThereAnyInfoDynamicQuestion.replace("claimant", nameClaimant));
    cyaStore.renameCapturedQuestion(claimantCircumstances.giveDetailsAboutHiddenDynamicParagraph.replace("claimant", nameClaimant),
      claimantCircumstances.cyaGiveDetailsAboutDynamicParagraph.replace("claimant", nameClaimant));
    await performAction('clickButton', claimantCircumstances.continueButton);
  }

  private async selectDefendantCircumstances(
    defendantDetails: actionRecord
  ) {
    const hasAdditionalDefendants = defendantDetails.additionalDefendants === true;

    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});

    const config = hasAdditionalDefendants
      ? {question: defendantCircumstances.isThereAnyInformationMultipleDefendantsCircumstancesDynamicQuestion,
        guidance: defendantCircumstances.youCanUseThisSectionMultipleDynamicParagraph,
        hiddenLabel: defendantCircumstances.giveDetailsDefendantCircumstancesPluralHiddenTextLabel}
      : {question: defendantCircumstances.isThereAnyInformationSingleDefendantCircumstancesDynamicQuestion,
        guidance: defendantCircumstances.youCanUseThisSectionSingleDynamicParagraph,
        hiddenLabel: defendantCircumstances.giveDetailsDefendantCircumstancesSingularHiddenTextLabel
      };

    await performValidation('text', {elementType: 'paragraph', text: config.guidance});

    await performAction('clickRadioButton', {question: config.question, option: defendantDetails.defendantCircumstance});

    if (defendantDetails.defendantCircumstance === defendantCircumstances.yesRadioOption) {
      await performAction('inputText', config.hiddenLabel, defendantCircumstances.giveDetailsDefendantCircumstancesHiddenTextInput);
    }
    await performAction('clickButton', defendantCircumstances.continueButton);
  }

  private async provideDetailsOfRentArrears(rentArrearsData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('uploadFile', rentArrearsData.files);
    await performAction('inputText', rentArrears.totalRentArrearsTextLabel, rentArrearsData.rentArrearsAmountOnStatement);
    await performAction('clickRadioButton', {
      question: rentArrears.haveThereBeenPreviousStepsTakenQuestion,
      option: rentArrearsData.rentPaidByOthersOption
    });
    if (rentArrearsData.rentPaidByOthersOption == rentArrears.yesRadioOption) {

      await performAction('inputText', rentArrears.giveDetailsOfPreviousStepsTakenHiddenTextLabel, rentArrears.giveDetailsOfPreviousStepsTakenHiddenTextInput);
    }
    await performAction('clickButton', rentArrears.continueButton);
  }

  private async selectMoneyJudgment(option: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: moneyJudgment.doYouWantTheCourtQuestion, option: option});
    await performAction('clickButton', moneyJudgment.continueButton);
  }

  private async selectAlternativesToPossession(alternatives: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    if(alternatives){
      await performAction('check', {question: alternatives.question, option: alternatives.option});
    }
    await performAction('clickButton', alternativesToPossession.continueButton);
  }

  private async selectHousingAct(housingAct: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    if(Array.isArray(housingAct)) {
      for (const act of housingAct) {
        await performAction('clickRadioButton', {question: act.question, option: act.option});
      }
    }
    await performAction('clickButton', alternativesToPossession.continueButton);
  }

  private async selectStatementOfExpressTerms(option: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: statementOfExpressTerms.haveYouServedStatementQuestion,
      option: option
    });
    if(option == statementOfExpressTerms.yesRadioOption){
      await performAction('inputText', statementOfExpressTerms.giveDetailsOfTheTermsHiddenTextLabel, statementOfExpressTerms.giveDetailsOfTheTermsHiddenTextInput);
    }
    await performAction('clickButton', statementOfExpressTerms.continueButton);
  }

  private async enterReasonForDemotionOrder(reason: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('inputText', reason, demotionOfTenancyOrderReason.whyAreYouRequestingDemotionOrderInputText);
    await performAction('clickButton', demotionOfTenancyOrderReason.continueButton);
  }

  private async enterReasonForSuspensionOrder(reason: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('inputText', reason, suspensionOfRightToBuyOrderReason.whyAreYouRequestingSuspensionOrderInputText);
    await performAction('clickButton', suspensionOfRightToBuyOrderReason.continueButton);
  }

  private async enterReasonForSuspensionAndDemotionOrder(reason: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('inputText', reason.suspension, suspensionOfRightToBuyOrderReason.whyAreYouRequestingSuspensionOrderInputText);
    await performAction('inputText', reason.demotion, demotionOfTenancyOrderReason.whyAreYouRequestingDemotionOrderInputText);
    await performAction('clickButton', suspensionToBuyDemotionOfTenancyOrderReasons.continueButton);
  }

  private async selectApplications(option: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: generalApplication.areYouPlanningToMakeQuestion, option: option});
    await performAction('clickButton', generalApplication.continueButton);
  }

  private async wantToUploadDocuments(documentsData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: documentsData.question,
      option: documentsData.option
    });
    await performAction('clickButton', wantToUploadDocuments.continueButton);
  }

  private async uploadAdditionalDocs(documentsData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('removeFile');
    if (Array.isArray(documentsData.documents)) {
      for (let fileIndex = 0; fileIndex < documentsData.documents.length; fileIndex++) {
        const document = documentsData.documents[fileIndex]; await performActions(
          'Add Document',
          ['uploadFile', document.fileName],
          ['select', {dropdown: uploadAdditionalDocuments.typeOfDocumentHiddenTextLabel, index: fileIndex}, document.type],
          ['inputText', {text: uploadAdditionalDocuments.shortDescriptionHiddenTextLabel, index: fileIndex}, document.description]
        );
      }
    }
    await performAction('clickButton', uploadAdditionalDocuments.continueButton);
  }

  private async completingYourClaim(option: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: completingYourClaim.whatWouldYouLikeToDoNextQuestion, option: option});
    await performAction('clickButton', completingYourClaim.continueButton);
  }

  private async selectLanguageUsed(languageDetails: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: languageDetails.question, option: languageDetails.option});
    await performAction('clickButton', claimLanguageUsed.continueButton);
  }

  private async claimSaved() {
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ` + addressInfo.buildingStreet + ', ' + addressInfo.townCity + ', ' + addressInfo.engOrWalPostcode });
    await performValidation('mainHeader', confirm.makeAClaimDynamicHeader);
    await performValidation('text', { elementType: 'span', text: confirm.claimSavedDynamicLabel });
    await performValidation('text', { elementType: 'paragraph', text: confirm.aDraftOfYourClaimDynamicParagraph });
    await performValidation('text', { elementType: 'listItem', text: confirm.resumeYourClaimDynamicParagraph });
    await performValidation('text', { elementType: 'listItem', text: confirm.clickThroughTheQuestionsDynamicParagraph });
    await performValidation('text', { elementType: 'listItem', text: confirm.chooseTheSubmitDynamicParagraph });
    await performValidation('text', { elementType: 'listItem', text: confirm.selectThePayTheClaimFeeDynamicParagraph });
    await performAction('clickButton', confirm.closeAndReturnToCaseDetailsButton);
  }

  private async payClaimFee(params?: { clickLink?: boolean }) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performValidation('mainHeader',confirm.makeAClaimDynamicHeader);
    await performValidation('text', {elementType: 'subHeader', text: confirm.makeAPaymentDynamicSubHeader});
    await performValidation('text', {elementType: 'span', text: confirm.pay415ClaimFeeDynamicParagraph});
    if (params?.clickLink === true) {
      await performAction('clickButton', confirm.payTheClaimFeeDynamicLink);
    }
    await performAction('clickButton', confirm.closeAndReturnToCaseDetailsButton);
  }

  private async enterTestAddressManually(page: Page, address: actionRecord) {
    await performActions(
      'Enter Address Manually'
      , ['clickButton', addressDetails.cantEnterUKPostcodeLink]
      , ['inputText', addressDetails.buildingAndStreetTextLabel, address.buildingAndStreet]
      , ['inputText', addressDetails.addressLine2TextLabel, addressDetails.addressLine2TextInput]
      , ['inputText', addressDetails.addressLine3TextLabel, addressDetails.addressLine3TextInput]
      , ['inputText', addressDetails.townOrCityTextLabel, address.townOrCity]
      , ['inputText', addressDetails.countyTextLabel, address.county]
      , ['inputText', addressDetails.postcodeTextLabel, address.postcode]
      , ['inputText', addressDetails.countryTextLabel, address.country]
    );
    addressInfo = {
      buildingStreet: await page.getByLabel(addressDetails.buildingAndStreetTextLabel).inputValue(),
      townCity: await page.getByLabel(addressDetails.townOrCityTextLabel).inputValue(),
      engOrWalPostcode: address.postcode.toString(),
    };
    await performAction('clickButton', addressDetails.continueButton);
  }

  private async provideMoreDetailsOfClaim(page: Page) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await expect(async () => {
        await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Next%20steps`);
      }).toPass({
        timeout: VERY_LONG_TIMEOUT,
      });
    await performAction('clickButtonAndVerifyPageNavigation', provideMoreDetailsOfClaim.continueButton, claimantInformation.mainHeader);
  }

  private async selectAdditionalReasonsForPossession(reasons: actionData) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: additionalReasonsForPossession.isThereAnyOtherInformationQuestion, option: reasons});
    if(reasons == additionalReasonsForPossession.yesRadioOption){
      await performAction('inputText', additionalReasonsForPossession.additionalReasonsForPossessionHiddenTextLabel, additionalReasonsForPossession.additionalReasonsForPossessionHiddenTextInput);
    }
    await performAction('clickButton', additionalReasonsForPossession.continueButton);
  }

  private async selectUnderlesseeOrMortgageeEntitledToClaim(underlesseeOrMortgageeData: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: underlesseeOrMortgageeData.question,
      option: underlesseeOrMortgageeData.option
    });
    await performAction('clickButton', underlesseeMortgageeEntitledToClaimRelief.continueButton);
  }

  private async selectUnderlesseeMortgageeDetails(page: Page, underlesseeOrMortgageeDetail: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} `+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: underlesseeMortgageeDetails.doYouKnowTheNameQuestion,
      option: underlesseeOrMortgageeDetail.nameOption
    });
    if (underlesseeOrMortgageeDetail.nameOption === underlesseeMortgageeDetails.yesRadioOption) {
      await performAction('inputText', underlesseeMortgageeDetails.whatIsTheirNameHiddenTextLabel, underlesseeOrMortgageeDetail.name);
    }
    await performAction('clickRadioButton', {
      question: underlesseeMortgageeDetails.doYouKnowTheAddressQuestion,
      option: underlesseeOrMortgageeDetail.addressOption
    });
    if (underlesseeOrMortgageeDetail.addressOption === underlesseeMortgageeDetails.yesRadioOption) {
      await performActions(
        'Find Address based on postcode',
        ['inputText', addressDetails.enterUKPostcodeTextLabel, underlesseeOrMortgageeDetail.address],
        ['clickButton', addressDetails.findAddressButton],
        ['select', addressDetails.addressSelectLabel, addressDetails.addressIndex]
      );
    }
    await performAction('clickRadioButton', {
      question: underlesseeMortgageeDetails.doYouNeedToAddAnotherQuestion,
      option: underlesseeOrMortgageeDetail.anotherUnderlesseeOrMortgageeOption
    });
    const additionalUnderlesseeMortgagee = Number(underlesseeOrMortgageeDetail.additionalUnderlesseeMortgagees) || 0;
    if (underlesseeOrMortgageeDetail.anotherUnderlesseeOrMortgageeOption === underlesseeMortgageeDetails.yesRadioOption && additionalUnderlesseeMortgagee > 0) {
      for (let i = 0; i < additionalUnderlesseeMortgagee; i++) {
        await performAction('clickButton', underlesseeMortgageeDetails.addNewHiddenButton);
        const index = i + 1;
        const nameQuestion = underlesseeMortgageeDetails.doYouKnowTheNameQuestion;
        const nameOption = underlesseeOrMortgageeDetail[`name${index}Option`] || underlesseeMortgageeDetails.noRadioOption;
        // As addDefendantDetails: indexed block, and clickRadioButton uses a non-polling count().
        await page.locator(`legend:has-text("${nameQuestion}")`)
          .nth(index)
          .waitFor({ state: 'attached', timeout: MEDIUM_TIMEOUT })
          .catch(() => undefined);
        await performAction('clickRadioButton', {
          question: nameQuestion,
          option: nameOption,
          index,
        });
        if (nameOption === underlesseeMortgageeDetails.yesRadioOption) {
          await performAction('inputText', {text: underlesseeMortgageeDetails.whatIsTheirNameHiddenTextLabel, index: index}, `${underlesseeOrMortgageeDetail.name}${index}`);
        }
        const addressQuestion = underlesseeMortgageeDetails.doYouKnowTheAddressQuestion;
        const correspondenceAddressOption =
          underlesseeOrMortgageeDetail[`correspondenceAddress${index}Option`] || underlesseeMortgageeDetails.noRadioOption;
        await performAction('clickRadioButton', {
          question: addressQuestion,
          option: correspondenceAddressOption,
          index,
        });
      }
    }
    await performAction('clickButton', underlesseeMortgageeDetails.continueButton);
  }

  private async selectStatementOfTruth(claimantDetails: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} `+caseNumber});
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${caseSummary.propertyAddressLabel} ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performAction('clickRadioButton', {
      question: statementOfTruth.completedByLabel,
      option: claimantDetails.completedBy
    });
    if(claimantDetails.completedBy == statementOfTruth.claimantRadioOption){
      await performAction('check', claimantDetails.iBelieveCheckbox);
      await performAction('inputText', statementOfTruth.fullNameHiddenTextLabel, claimantDetails.fullNameTextInput);
      await performAction('inputText', statementOfTruth.positionOrOfficeHeldHiddenTextLabel, claimantDetails.positionOrOfficeTextInput);
    }
    if(claimantDetails.completedBy == statementOfTruth.claimantLegalRepresentativeRadioOption){
      await performAction('check', claimantDetails.signThisStatementCheckbox);
      await performAction('inputText', statementOfTruth.fullNameHiddenTextLabel, claimantDetails.fullNameTextInput);
      await performAction('inputText', statementOfTruth.nameOfFirmHiddenTextLabel, claimantDetails.nameOfFirmTextInput);
      await performAction('inputText', statementOfTruth.positionOrOfficeHeldHiddenTextLabel, claimantDetails.positionOrOfficeTextInput);
    }
    await performAction('clickButton', statementOfTruth.continueButton);
  }

  private async reloginAndFindTheCase(userInfo: actionData, page: Page) {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', userInfo);
    await switchToWelshIfEnabled(page);
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${caseNumber.replace(/-/g, '')}#Next%20steps`);
    //Skipping Find Case search as per the decision taken on https://tools.hmcts.net/jira/browse/HDPI-3317
    //await performAction('searchCaseFromFindCase', caseNumber);
  }

  private async addCaseNotes(page: Page, caseNote: actionRecord){
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.caseNumberLabel} ` + caseInfo.fid});
    await performValidation('text', {elementType: 'paragraph', text: `${caseSummary.propertyAddressLabel} ${addressInfoCaseTab.buildingStreet}, ${addressInfoCaseTab.townCity}, ${addressInfoCaseTab.engOrWalPostcode}`});
    await performAction('inputText', caseNote.label, caseNote.input);
    const checkYourAnswers = page.locator('h2', { hasText: checkYourAnswersCaseNote.header }).first();
    let attempt = 0;
    let arrived = false;
    do {
      attempt++;
      await performAction('clickButton', addCaseNote.continueButton);
      arrived = await checkYourAnswers
        .waitFor({ state: 'visible', timeout: waitForPageRedirectionTimeout })
        .then(() => true)
        .catch(() => false);
    } while (!arrived && attempt < actionRetries);
  }

  private async validateDefendantDetails(page: Page, defendantsDetails: actionRecord) {

    const defendant = new Map<string, string>();
    let submitPayload = defendantsDetails.submitPayload as Record<string, any>;
    let createPayLoad = defendantsDetails.createPayload as Record<string, any>;
    let section = String(`${defendantsDetails.mainTable}-${defendantsDetails.subTable}`);

    switch (section) {
      case 'Defendant-Service address':
        if (submitPayload.defendant1.addressKnown === 'YES' && submitPayload.defendant1.addressSameAsPossession === 'YES') {
          defendant.set(`Defendant 1’s address for service known?`, formatWord(submitPayload.defendant1.addressKnown));
          defendant.set(`Building and Street`, createPayLoad.propertyAddress.AddressLine1);
          defendant.set(`Address Line 2`, createPayLoad.propertyAddress.AddressLine2);
          defendant.set(`Town or City`, createPayLoad.propertyAddress.PostTown);
          defendant.set(`Postcode/Zipcode`, createPayLoad.propertyAddress.PostCode);
          defendant.set('Country', createPayLoad.propertyAddress.Country);

        } else if (submitPayload.defendant1.addressKnown === 'YES' && submitPayload.defendant1.addressSameAsPossession === 'NO') {
          defendant.set(`Building and Street`, submitPayload.defendant1.correspondenceAddress.AddressLine1);
          defendant.set(`Address Line 2`, submitPayload.defendant1.correspondenceAddress.AddressLine2);
          defendant.set(`Town or City`, submitPayload.defendant1.correspondenceAddress.PostTown);
          defendant.set(`Postcode/Zipcode`, submitPayload.defendant1.correspondenceAddress.PostCode);
          defendant.set('Country', submitPayload.defendant1.correspondenceAddress.Country);
        }
        break;

      case 'Defendant-Representative':
        const defendantSolicitor = JSON.parse(process.env.Defendant_SOLICITOR || '');
        const defendantUser = Object.values(user).find(
          u => u.email === defendantSolicitor.email
        );
        const orgName = defendantUser && 'orgName' in defendantUser ? defendantUser.orgName : undefined;
        defendant.set(`Representative’s first name`, defendantSolicitor.displayName);
        defendant.set(`Representative’s last name`, defendantSolicitor.surname);
        defendant.set(`Email address`, defendantSolicitor.email);
        defendant.set(`Name`, orgName ?? '');
        defendant.set(`Building and Street`, submitPayload.organisationAddress.AddressLine1);
        defendant.set(`Address Line 2`, submitPayload.organisationAddress.AddressLine2);
        defendant.set(`Town or City`, submitPayload.organisationAddress.PostTown);
        defendant.set(`Postcode/Zipcode`, submitPayload.organisationAddress.PostCode);
        defendant.set('Country', submitPayload.organisationAddress.Country)
        break

      default:
        break;
    }
    if (defendantsDetails.defendant1NameKnown === 'YES') {
      expect(await this.getTableDataValue(page,`Defendant’s first name`)).toEqual(`${submitPayload.defendant1.firstName}`);
      expect(await this.getTableDataValue(page,`Defendant’s last name`)).toEqual(`${submitPayload.defendant1.lastName}`);
    } else {
      defendant.set(`Defendant’s first name`, `null`);
      defendant.set(`Defendant’s last name`, `null`);
    }


    await this.caseTabTableData(page, defendantsDetails.mainTable as string, defendantsDetails.subTable as string );

    const misMatchMap = compareMaps(defendant, caseTabMap, {
      name1: 'Defendant',
      name2: 'CaseParties',
    })

      if (misMatchMap.size > 0) {
        console.log(`\n❌ Differences found: ${misMatchMap.size}`);
        for (const [key, val] of misMatchMap) {
          const expectedValue = val.a === undefined ? '<missing>' : String(val.a);
          const actualValue = val.b === undefined ? '<missing>' : String(val.b);
          console.log('============================================================');
          console.log(`• key: "${String(key)}" → Expected: ${expectedValue} | Actual: ${actualValue}`);
        }
        console.log(`\n**********  END OF FAILURE LIST. ***************`);
        throw new Error(`Case Parties section "Defendant ${defendantsDetails.subTable}" validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'}`);
      } else {
        console.log(`\n✅ Case Parties section "Defendant ${defendantsDetails.subTable}" VALIDATIONS PASSED!\n`);
      }

    caseTabMap.clear();

  }

  private async validateClaimantDetails(page: Page, claimantDetails: actionRecord) {

    const claimant = new Map<string, string>();
    const payLoad = claimantDetails.submitPayload as Record<string, any>;

    claimant.set(`Name`, payLoad.claimantName);
    claimant.set(`Email address`, payLoad.claimantContactEmail);
    if (payLoad.claimantProvidePhoneNumber === 'YES') {
      claimant.set(`Telephone number`, payLoad.claimantContactPhoneNumber);
    }

    if (payLoad.orgAddressFound === 'Yes') {
      claimant.set(`Building and Street`, payLoad.organisationAddress.AddressLine1);
      claimant.set(`Address Line 2`, payLoad.organisationAddress.AddressLine2);
      claimant.set(`Town or City`, payLoad.organisationAddress.PostTown);
      claimant.set(`Postcode/Zipcode`, payLoad.organisationAddress.PostCode);
      claimant.set('Country', payLoad.organisationAddress.Country)
    }
    await this.caseTabTableData(page, claimantDetails.table as string);

    const misMatchMap = compareMaps(claimant, caseTabMap, {
      name1: 'Claimant',
      name2: 'CaseParties',
    })

      if (misMatchMap.size > 0) {
        console.log(`\n❌ Differences found: ${misMatchMap.size}`);
        for (const [key, val] of misMatchMap) {
          const expectedValue = val.a === undefined ? '<missing>' : String(val.a);
          const actualValue = val.b === undefined ? '<missing>' : String(val.b);
          console.log('============================================================');
          console.log(`• key: "${String(key)}" → Expected: ${expectedValue} | Actual: ${actualValue}`);
        }
        console.log(`\n**********  END OF FAILURE LIST. ***************`);
        throw new Error(`Case Parties (Claimant) validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'}`);
      } else {
        console.log('\n✅ Case Parties (Claimant) VALIDATIONS PASSED!\n');
      }

    caseTabMap.clear();

  }

  private async validateCaseNotesDetails(page: Page, caseNotes: actionRecord) {

    const caseNote = new Map<string, string>();
    caseNote.set(`Created by`, process.env.Display_NAME as string);
    caseNote.set(`Created on`, caseNotes.createdOn as string);
    caseNote.set(`Note`, caseNotes.userInput as string);

    await this.caseTabTableData(page, caseNotes.table as string);

    const misMatchMap = compareMaps(caseNote, caseTabMap, {
      name1: 'CaseNote',
      name2: 'CaseNotesTab',
    })

    if (misMatchMap.size > 0) {
      console.log(`\n❌ Differences found: ${misMatchMap.size}`);
      for (const [key, val] of misMatchMap) {
        const expectedValue = val.a === undefined ? '<missing>' : String(val.a);
        const actualValue = val.b === undefined ? '<missing>' : String(val.b);
        console.log('============================================================');
        console.log(`• key: "${String(key)}" → Expected: ${expectedValue} | Actual: ${actualValue}`);
      }
      console.log(`\n**********  END OF FAILURE LIST. ***************`);
      throw new Error(`Case Notes validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'}`);
    } else {
      console.log('\n✅ Case Notes VALIDATION PASSED!\n');
    }

    caseTabMap.clear();

  }

  private async validateCaseSummaryDetails(page: Page, caseSummarySection: actionRecord) {

    let caseSummary = new Map<string, string>();
    let submitPayLoad = caseSummarySection.submitPayload as Record<string, any>;
    let createPayLoad = caseSummarySection.createPayload as Record<string, any>;
    const dateSubmitted = page.locator('th', { hasText: 'Date claim Submitted' })
                         .locator('xpath=following-sibling::td[1]');
    expect(await dateSubmitted.textContent()).toEqual(process.env.Submission_TIME);


    switch (caseSummarySection.section) {
      case 'Defendant details':
        if (submitPayLoad.defendant1.nameKnown === 'YES') {
          caseSummary.set(`Defendant 1’s name known?`, formatWord(submitPayLoad.defendant1.nameKnown))
          caseSummary.set(`First name`, submitPayLoad.defendant1.firstName);
          caseSummary.set(`Last name`, submitPayLoad.defendant1.lastName);
        }
        if (submitPayLoad.defendant1.addressKnown === 'YES' && submitPayLoad.defendant1.addressSameAsPossession === 'YES') {
          caseSummary.set(`Defendant 1’s address for service known?`, formatWord(submitPayLoad.defendant1.addressKnown));
          caseSummary.set(`Building and Street`, createPayLoad.propertyAddress.AddressLine1);
          caseSummary.set(`Address Line 2`, createPayLoad.propertyAddress.AddressLine2);
          caseSummary.set(`Town or City`, createPayLoad.propertyAddress.PostTown);
          caseSummary.set(`Postcode/Zipcode`, createPayLoad.propertyAddress.PostCode);
          caseSummary.set('Country', createPayLoad.propertyAddress.Country);

        } else if (submitPayLoad.defendant1.addressKnown === 'YES' && submitPayLoad.defendant1.addressSameAsPossession === 'NO') {
          caseSummary.set(`Defendant 1’s address for service known?`, formatWord(submitPayLoad.defendant1.addressKnown));
          caseSummary.set(`Building and Street`, submitPayLoad.defendant1.correspondenceAddress.AddressLine1);
          caseSummary.set(`Address Line 2`, submitPayLoad.defendant1.correspondenceAddress.AddressLine2);
          caseSummary.set(`Town or City`, submitPayLoad.defendant1.correspondenceAddress.PostTown);
          caseSummary.set(`Postcode/Zipcode`, submitPayLoad.defendant1.correspondenceAddress.PostCode);
          caseSummary.set('Country', submitPayLoad.defendant1.correspondenceAddress.Country)
        }
        break;

      case 'Defendant Case details':
        caseSummary.set(`Defendant 1’s name known?`, formatWord(submitPayLoad.defendant1.nameKnown));
        caseSummary.set(`First name`, submitPayLoad.defendant1.firstName);
        caseSummary.set(`Last name`, submitPayLoad.defendant1.lastName);

        if (submitPayLoad.defendant1.addressKnown === 'YES' && submitPayLoad.defendant1.addressSameAsPossession === 'YES') {
          caseSummary.set(`Defendant 1’s address for service known?`, formatWord(submitPayLoad.defendant1.addressKnown));
          caseSummary.set(`Building and Street`, createPayLoad.propertyAddress.AddressLine1);
          caseSummary.set(`Address Line 2`, createPayLoad.propertyAddress.AddressLine2);
          caseSummary.set(`Town or City`, createPayLoad.propertyAddress.PostTown);
          caseSummary.set(`Postcode/Zipcode`, createPayLoad.propertyAddress.PostCode);
          caseSummary.set('Country', createPayLoad.propertyAddress.Country);

        } else if (submitPayLoad.defendant1.addressKnown === 'YES' && submitPayLoad.defendant1.addressSameAsPossession === 'NO') {
          caseSummary.set(`Defendant 1’s address for service known?`, formatWord(submitPayLoad.defendant1.addressKnown));
          caseSummary.set(`Building and Street`, submitPayLoad.defendant1.correspondenceAddress.AddressLine1);
          caseSummary.set(`Address Line 2`, submitPayLoad.defendant1.correspondenceAddress.AddressLine2);
          caseSummary.set(`Town or City`, submitPayLoad.defendant1.correspondenceAddress.PostTown);
          caseSummary.set(`Postcode/Zipcode`, submitPayLoad.defendant1.correspondenceAddress.PostCode);
          caseSummary.set('Country', submitPayLoad.defendant1.correspondenceAddress.Country)
        }
        break;

      case 'Defendant circumstances':
        caseSummary.set(`Is there any information you’re required to provide, or you want to provide, about the defendants’ circumstances?`, formatWord(submitPayLoad.hasDefendantCircumstancesInfo));
        if (submitPayLoad.hasDefendantCircumstancesInfo === 'YES') {
          caseSummary.set(`Details of defendants’ circumstances`, submitPayLoad.defendantCircumstancesInfo);
        }
        break;

      case 'Address of property':
        caseSummary.set(`Building and Street`, createPayLoad.propertyAddress.AddressLine1);
        caseSummary.set(`Address Line 2`, createPayLoad.propertyAddress.AddressLine2);
        caseSummary.set(`Town or City`, createPayLoad.propertyAddress.PostTown);
        caseSummary.set(`Postcode/Zipcode`, createPayLoad.propertyAddress.PostCode);
        caseSummary.set('Country', createPayLoad.propertyAddress.Country);
        break;

      case 'Claimant details':
        caseSummary.set(`Claimant name`, submitPayLoad.claimantName);
        break;

      case 'Claimant address':
        caseSummary.set(`Building and Street`, submitPayLoad.organisationAddress.AddressLine1);
        caseSummary.set(`Address Line 2`, submitPayLoad.organisationAddress.AddressLine2);
        caseSummary.set(`Town or City`, submitPayLoad.organisationAddress.PostTown);
        caseSummary.set(`Postcode/Zipcode`, submitPayLoad.organisationAddress.PostCode);
        caseSummary.set('Country', submitPayLoad.organisationAddress.Country);
        break;

      case 'Claimant contact details':
        caseSummary.set(`Email address for notifications`, submitPayLoad.claimantContactEmail);
        caseSummary.set(`Do you want to provide a phone number for urgent updates about your case?`, formatWord(submitPayLoad.claimantProvidePhoneNumber));
        if (submitPayLoad.claimantProvidePhoneNumber === 'YES')
          caseSummary.set(`Contact phone number`, submitPayLoad.claimantContactPhoneNumber);
        break;

      case 'Claimant registration and licensing':
        caseSummary.set(`Are you an exempt landlord under Part 1 of the Housing (Wales) Act 2014?`, formatWord(await resolveLdFlagged(submitPayLoad.isExemptLandlord)));
        break;

      case 'Claimant circumstances':
        caseSummary.set(`Is there any information you’d like to provide about the claimant’s circumstances?`, formatWord(submitPayLoad.claimantCircumstancesSelect));
        if (submitPayLoad.claimantCircumstancesSelect === 'YES') {
          caseSummary.set(`Claimant circumstances`, submitPayLoad.claimantCircumstancesDetails);
        }
        break;

      case 'Tenancy and Occupation':
        caseSummary.set(`Tenancy, occupation contract or licence agreement type`, formatText(submitPayLoad.tenancy_TypeOfTenancyLicence));
        caseSummary.set(`Tenancy, occupation contract or licence agreement start date`, formatDate(submitPayLoad.tenancy_TenancyLicenceDate, 'DD/MM/YYYY'));
        break;

      case 'Tenancy and Occupation Case details':
        caseSummary.set(`Tenancy, occupation contract or licence agreement type`, formatText(submitPayLoad.tenancy_TypeOfTenancyLicence));
        caseSummary.set(`Tenancy, occupation contract or licence start date`, formatDate(submitPayLoad.tenancy_TenancyLicenceDate, 'DD/MONTH/YYYY'));
        caseSummary.set(`Do you have a copy of the tenancy or licence agreement?`, formatWord(submitPayLoad.tenancy_HasCopyOfTenancyLicence));
        caseSummary.set(`Details of why you do not have a copy`, submitPayLoad.tenancy_ReasonsForNoTenancyLicenceDocuments);
        break;

      case 'Occupation contract or licence':
        caseSummary.set(`Occupation contract or licence agreement type`, formatText(submitPayLoad.occupationLicenceTypeWales));
        caseSummary.set(`Occupation contract or licence start date`, formatDate(submitPayLoad.licenceStartDate, 'DD/MM/YYYY'))
        break;

      case 'Occupation contract or licence':
        caseSummary.set(`Occupation contract or licence agreement type`, formatText(submitPayLoad.occupationLicenceTypeWales));
        caseSummary.set(`Occupation contract or licence start date`, formatDate(submitPayLoad.licenceStartDate, 'DD/MM/YYYY'))
        break;

      case 'Occupation contract or licence Case details':
        caseSummary.set(`Occupation contract or licence agreement type`, formatText(submitPayLoad.occupationLicenceTypeWales));
        caseSummary.set(`Occupation contract or licence start date`, formatDate(submitPayLoad.licenceStartDate, 'DD/MONTH/YYYY'));
        if (submitPayLoad.licenceDocuments.length === 0) {
          caseSummary.set('Occupation contract or licence agreement', '');
        }
        break;

      case 'Grounds of possession':
        if (submitPayLoad.introGrounds_HasIntroductoryDemotedOtherGroundsForPossession === 'YES') {
          caseSummary.set(`Grounds`, submitPayLoad.introGrounds_IntroductoryDemotedOrOtherGrounds.map(formatText).
            map((item: string) =>
              item === "Anti social" ? "Antisocial behaviour" : item
            )
            .join(','));
        };
        break;

      case 'Grounds of possession Wales':
        if (submitPayLoad.showReasonsForGroundsPageWales === 'Yes') {
          const combinedGrounds = [...submitPayLoad.secureGroundsWales_MandatoryGrounds, ...submitPayLoad.secureGroundsWales_DiscretionaryGrounds]
          caseSummary.set(`Grounds`, combinedGrounds.map(formatText).
            map((item: string) => {
              if (item === "Antisocial behaviour s157") {
                return "Antisocial behaviour (breach of contract) (section 157)";
              }
              if (
                item === "Rent arrears s157"
              ) {
                return "Rent arrears (breach of contract) (section 157)";
              }
              if (
                item === "Landlord notice s186"
              ) {
                return "Landlord’s notice in connection with end of fixed term given (section 186)";
              }
              if (
                item === "Estate management grounds s160"
              ) {
                return `Estate management grounds (section 160): ${formatText(submitPayLoad.secureGroundsWales_EstateManagementGrounds[0])} (ground A)`;
              }
              return item;
            })
            .join(',')
          );

        };
        break;

      case 'Rent arrears':
        caseSummary.set(`Rent amount`, formatCurrency(submitPayLoad.rentDetails_CurrentRent));
        caseSummary.set(`How rent is calculated`, formatWord(submitPayLoad.rentDetails_Frequency));
        caseSummary.set(`Daily rate`, formatCurrency(submitPayLoad.rentDetails_CalculatedDailyCharge));
        caseSummary.set(`Rent arrears total at the time of claim issue`, formatCurrency(submitPayLoad.rentArrears_Total));
        caseSummary.set(`Judgment requested for the outstanding arrears?`, formatWord(submitPayLoad.arrearsJudgmentWanted));
        break;

      case 'Rent arrears Case details':
        caseSummary.set(`Rent amount`, formatCurrency(submitPayLoad.rentDetails_CurrentRent));
        caseSummary.set(`How rent is calculated`, formatWord(submitPayLoad.rentDetails_Frequency));
        caseSummary.set(`Daily rate`, formatCurrency(submitPayLoad.rentDetails_CalculatedDailyCharge));
        caseSummary.set(`Previous steps taken to recover rent arrears?`, formatWord(submitPayLoad.rentArrears_RecoveryAttempted));
        caseSummary.set(`Rent statement`, formatUploadDocName(submitPayLoad.rentArrears_StatementDocuments?.[0]?.value?.document_filename));
        caseSummary.set(`Rent arrears total at the time of claim issue`, formatCurrency(submitPayLoad.rentArrears_Total));
        caseSummary.set(`Judgment requested for the outstanding arrears?`, formatWord(submitPayLoad.arrearsJudgmentWanted));
        break;

      case 'Rent arrears Case details Wales':
        caseSummary.set(`Rent amount`, formatCurrency(submitPayLoad.rentDetails_CurrentRent));
        caseSummary.set(`Rent frequency`, formatWord(submitPayLoad.rentDetails_Frequency));
        caseSummary.set(`Daily rate`, formatCurrency(submitPayLoad.rentDetails_CalculatedDailyCharge));
        caseSummary.set(`Previous steps taken to recover rent arrears?`, formatWord(submitPayLoad.rentArrears_RecoveryAttempted));
        if (submitPayLoad.rentArrears_RecoveryAttempted === 'YES') {
          caseSummary.set(`Details of previous steps taken`, submitPayLoad.rentArrears_RecoveryAttemptDetails);
        }
        caseSummary.set(`Rent statement`, formatUploadDocName(submitPayLoad.rentArrears_StatementDocuments?.[0]?.value?.document_filename));
        caseSummary.set(`Rent arrears total at the time of claim issue`, formatCurrency(submitPayLoad.rentArrears_Total));
        caseSummary.set(`Judgment requested for the outstanding arrears?`, formatWord(submitPayLoad.arrearsJudgmentWanted));
        break;

      case 'Notice':
        const serviceMethod = submitPayLoad.notice_ServiceMethod;
        const dateServed =
          serviceMethod === 'FIRST_CLASS_POST'
            ? submitPayLoad.notice_PostedDate
            : serviceMethod === 'EMAIL'
              ? submitPayLoad.notice_EmailSentDateTime
              : null;

        if (dateServed) {
          const formattedDate =
            serviceMethod === 'FIRST_CLASS_POST'
              ? formatDate(dateServed,'DD/MM/YYYY')
              : formatDateTime(dateServed);

          caseSummary.set('Date notice was served', formattedDate);
        }
        break;

      case 'Notice Case details':
        const serviceMethodCaseDetails = submitPayLoad.notice_ServiceMethod;
        const dateServedCaseDetails =
          serviceMethodCaseDetails === 'FIRST_CLASS_POST'
            ? submitPayLoad.notice_PostedDate
            : serviceMethodCaseDetails === 'EMAIL'
              ? submitPayLoad.notice_EmailSentDateTime
              : null;
        const methodOfService = serviceMethodCaseDetails === 'FIRST_CLASS_POST' ? 'By first class post or other service which provides for delivery on the next business day' : serviceMethodCaseDetails === 'EMAIL' ? 'By Email' : null;
        caseSummary.set('Has notice been served?',formatWord(submitPayLoad.noticeServed));
        caseSummary.set('Method of service', methodOfService as string);

        if (dateServedCaseDetails) {
          const formattedDate =
            serviceMethodCaseDetails === 'FIRST_CLASS_POST'
              ? formatDate(dateServedCaseDetails, 'DD/MONTH/YYYY')
              : formatDateTime(dateServedCaseDetails);

          caseSummary.set('Date and time notice served (if applicable)', formattedDate);
        }
        caseSummary.set('Are you able to upload a copy of the notice you served?', formatWord(submitPayLoad.notice_AbleToUploadDocument));
        if (submitPayLoad.notice_AbleToUploadDocument === 'No') {
          caseSummary.set('Details of why you cannot upload a copy', submitPayLoad.notice_UnableToUploadReason);
        }
        break;

      case 'Notice Case details Wales':
        const serviceMethodCaseDetailsWales = submitPayLoad.notice_ServiceMethod;
        const dateServedCaseDetailsWales =
          serviceMethodCaseDetailsWales === 'FIRST_CLASS_POST'
            ? submitPayLoad.notice_PostedDate
            : serviceMethodCaseDetailsWales === 'EMAIL'
              ? submitPayLoad.notice_EmailSentDateTime
              : null;
        const methodOfServiceWales = serviceMethodCaseDetailsWales === 'FIRST_CLASS_POST' ? 'By first class post or other service which provides for delivery on the next business day' : serviceMethodCaseDetailsWales === 'EMAIL' ? 'By Email' : null;
        caseSummary.set('Has notice been served?', formatWord(submitPayLoad.walesNoticeServed));
        caseSummary.set('Type of notice served', submitPayLoad.walesTypeOfNoticeServed);
        caseSummary.set('Method of service', methodOfServiceWales as string);

        if (dateServedCaseDetailsWales) {
          const formattedDate =
            serviceMethodCaseDetailsWales === 'FIRST_CLASS_POST'
              ? formatDate(dateServedCaseDetailsWales, 'DD/MONTH/YYYY')
              : formatDateTime(dateServedCaseDetailsWales);

          caseSummary.set('Date and time notice served (if applicable)', formattedDate);
        }
        caseSummary.set('Are you able to upload a copy of the notice you served?', formatWord(submitPayLoad.notice_AbleToUploadDocument));
        if (submitPayLoad.notice_AbleToUploadDocument === 'No') {
          caseSummary.set('Details of why you cannot upload a copy', submitPayLoad.notice_UnableToUploadReason);
        }
        break;

      case 'Claim details':
        caseSummary.set(`Claimant type`, submitPayLoad.claimantType.value.label);
        caseSummary.set(`Is your claim a trespass claim?`, formatWord(submitPayLoad.claimAgainstTrespassers));
        break;

      case 'Actions taken':
        caseSummary.set(`Pre-action protocol followed?`, formatWord(submitPayLoad.preActionProtocolCompleted));
        caseSummary.set(`Mediation attempted?`, formatWord(submitPayLoad.mediationAttempted));
        caseSummary.set(`Settlement attempted?`, formatWord(submitPayLoad.settlementAttempted));
        break;

      case 'Reasons for possession':
        if (submitPayLoad.introGrounds_IntroductoryDemotedOrOtherGrounds?.includes('ANTI_SOCIAL')) {
          caseSummary.set(`Reasons for claiming possession under Antisocial behaviour`, submitPayLoad.antiSocialBehaviourGround);
        }
        if (submitPayLoad.introGrounds_IntroductoryDemotedOrOtherGrounds?.includes('BREACH_OF_THE_TENANCY')) {
          caseSummary.set(`Reasons for claiming possession under Breach of the tenancy`, submitPayLoad.breachOfTheTenancyGround);
        }
        if (submitPayLoad.introGrounds_IntroductoryDemotedOrOtherGrounds?.includes('ABSOLUTE_GROUNDS')) {
          caseSummary.set(`Reasons for claiming possession under Absolute grounds`, submitPayLoad.absoluteGrounds);
        }
        caseSummary.set(`Do you have any additional reasons for possession?`, formatWord(submitPayLoad.additionalReasonsForPossession.hasReasons));
        if (submitPayLoad.additionalReasonsForPossession.hasReasons === 'YES') {
          caseSummary.set(`Details of additional reasons`, submitPayLoad.additionalReasonsForPossession.reasons);
        }
        break;
      case 'Reasons for possession Wales':
        if (submitPayLoad.secureGroundsWales_DiscretionaryGrounds?.includes('ESTATE_MANAGEMENT_GROUNDS_S160')) {
          caseSummary.set(`Reasons for claiming possession under ground A`, submitPayLoad.walesSecureBuildingWorksReason);
        }
        if (submitPayLoad.secureGroundsWales_MandatoryGrounds?.includes('LANDLORD_NOTICE_S186')) {
          caseSummary.set(`Reasons for claiming possession under section 186`, submitPayLoad.walesSecureLandlordNoticeSection186Reason);
        }
        if (submitPayLoad.additionalReasonsForPossession.hasReasons === 'YES') {
          caseSummary.set(`Details of additional reasons`, submitPayLoad.additionalReasonsForPossession.reasons);
        }
        break;

      case 'Reasons for possession Case details Wales':
        if (submitPayLoad.secureGroundsWales_DiscretionaryGrounds?.includes('ESTATE_MANAGEMENT_GROUNDS_S160')) {
          caseSummary.set(`Reasons for claiming possession under ground A`, submitPayLoad.walesSecureBuildingWorksReason);
        }
        if (submitPayLoad.secureGroundsWales_MandatoryGrounds?.includes('LANDLORD_NOTICE_S186')) {
          caseSummary.set(`Reasons for claiming possession under section 186`, submitPayLoad.walesSecureLandlordNoticeSection186Reason);
        }
        caseSummary.set(`Do you have any additional reasons for possession?`, formatWord(submitPayLoad.additionalReasonsForPossession.hasReasons));
        if (submitPayLoad.additionalReasonsForPossession.hasReasons === 'YES') {
          caseSummary.set(`Details of additional reasons`, submitPayLoad.additionalReasonsForPossession.reasons);
        }
        break;

      case 'Applications':
        caseSummary.set(`Are you planning to make an application at the same time as your claim?`, formatWord(submitPayLoad.applicationWithClaim));
        break;

      case 'Demotion of tenancy':
        if (submitPayLoad.alternativesToPossession?.includes('DEMOTION_OF_TENANCY')) {
          const sectionOfHousingAct = submitPayLoad.demotionOfTenancyActs === 'SECTION_82A_2' ? 'Section 82A(2) of the Housing Act 1985' : 'Section 6A(2) of the Housing Act 1988';
          caseSummary.set(`Section of the Housing Act demotion of tenancy claim made under`, sectionOfHousingAct);
          caseSummary.set(`Have you served the defendants with a statement of the express terms which will apply to the demoted tenancy?`, formatWord(submitPayLoad.demotionOfTenancy_StatementOfExpressTermsServed));
          if (submitPayLoad.demotionOfTenancy_StatementOfExpressTermsServed === 'YES') {
            caseSummary.set(`Details of terms`, submitPayLoad.demotionOfTenancy_StatementOfExpressTermsDetails)
          }
          caseSummary.set(`Reasons for requesting a demotion of tenancy order`, submitPayLoad.demotionOrderReason)
        }
        break;

      case 'Suspension of right to buy':
        if (submitPayLoad.alternativesToPossession?.includes('SUSPENSION_OF_RIGHT_TO_BUY')) {
          const sectionOfHousingActSuspension = submitPayLoad.suspensionOfRightToBuyActs === 'SECTION_82A_2' ? 'Section 82A(2) of the Housing Act 1985' : 'Section 6A(2) of the Housing Act 1988';
          caseSummary.set(`Section of the Housing Act suspension of right to buy claim made under`, sectionOfHousingActSuspension);
          caseSummary.set(`Reasons for requesting suspension of right to buy order`, submitPayLoad.suspensionOrderReason)
        }
        break;

      case 'Underlessee or mortgagee':
        if (submitPayLoad.hasUnderlesseeOrMortgagee === 'YES') {
          caseSummary.set(`Underlessee or mortgagee’s name known?`, formatWord(submitPayLoad.underlesseeOrMortgagee1.nameKnown));
          caseSummary.set(`Name`, submitPayLoad.underlesseeOrMortgagee1.nameKnown === 'YES' ? submitPayLoad.underlesseeOrMortgagee1.name : '');
          caseSummary.set(`Underlessee or mortgagee’s address for service known?`, formatWord(submitPayLoad.underlesseeOrMortgagee1.addressKnown));
          if (submitPayLoad.underlesseeOrMortgagee1.addressKnown === 'YES') {
            caseSummary.set(`Building and Street`, submitPayLoad.underlesseeOrMortgagee1.address.AddressLine1);
            caseSummary.set(`Address Line 2`, submitPayLoad.underlesseeOrMortgagee1.address.AddressLine2);
            caseSummary.set(`Town or City`, submitPayLoad.underlesseeOrMortgagee1.address.PostTown);
            caseSummary.set(`Postcode/Zipcode`, submitPayLoad.underlesseeOrMortgagee1.address.PostCode);
            caseSummary.set('Country', submitPayLoad.underlesseeOrMortgagee1.address.Country);
          }
        }
        break;

      case 'Antisocial behaviour and illegal or prohibited conduct':
        caseSummary.set(`Is there actual or threatened antisocial behaviour?`,formatWord(submitPayLoad.walesAntisocialBehaviour));
        if(submitPayLoad.walesAntisocialBehaviour === 'YES'){
          caseSummary.set(`Details of actual or threatened antisocial behaviour`, submitPayLoad.walesAntisocialBehaviourDetails);
        }
        caseSummary.set(`Is there actual or threatened use of the premises for illegal purposes?`,formatWord(submitPayLoad.walesIllegalPurposesUse));
        if(submitPayLoad.walesIllegalPurposesUse === 'YES'){
          caseSummary.set(`Details of actual or threatened use of the premises for illegal purposes`, submitPayLoad.walesIllegalPurposesUseDetails);
        }
        caseSummary.set(`Has there been other prohibited conduct?`,formatWord(submitPayLoad.walesOtherProhibitedConduct));
        if(submitPayLoad.walesOtherProhibitedConduct === 'YES'){
          caseSummary.set(`Details of other prohibited conduct`, submitPayLoad.walesOtherProhibitedConductDetails);
        }
        break;

      case 'Prohibited conduct standard contract':
        caseSummary.set(`Are you seeking an order imposing a prohibited conduct standard contract?`, formatWord(submitPayLoad.prohibitedConductWalesClaim));
        if (submitPayLoad.prohibitedConductWalesClaim === 'YES') {
          caseSummary.set('Have you and the contract holder agreed terms of the periodic standard contract in addition to those incorporated by statute?', formatWord(submitPayLoad.periodicContractTermsWales.agreedTermsOfPeriodicContract));
          caseSummary.set(`Details of terms`, submitPayLoad.periodicContractTermsWales.detailsOfTerms);
          caseSummary.set(`Why are you making this claim?`, submitPayLoad.prohibitedConductWalesClaimDetails);
        }
        break;

      case 'Required Documents':
        caseSummary.set(`Can the claimant upload a copy of the energy performance certificate?`, formatWord(submitPayLoad.walesDocs_HasEnergyPerformanceCertificate));
        if (submitPayLoad.walesDocs_HasEnergyPerformanceCertificate === 'NO') {
          caseSummary.set(`Why can the claimant not upload a copy of the energy performance certificate?`, submitPayLoad.walesDocs_NoEpcReason);
        } else {
          caseSummary.set(`Energy performance certificate`, formatUploadDocName(submitPayLoad.walesDocs_EnergyPerformance?.[0]?.value?.document_filename));
        }
        caseSummary.set(`Can the claimant upload a copy of the current gas safety report?`, formatWord(submitPayLoad.walesDocs_HasGasSafetyReport));
        if (submitPayLoad.walesDocs_HasGasSafetyReport === 'NO') {
          caseSummary.set(`Why can the claimant not upload a copy of the current gas safety report?`, submitPayLoad.walesDocs_NoGasReportReason);
        } else {
          caseSummary.set(`Gas safety report`, formatUploadDocName(submitPayLoad.walesDocs_GasSafetyReport?.[0]?.value?.document_filename));
        }
        caseSummary.set(`Can the claimant upload a copy of the Electrical Installation Condition Report (EICR)?`, formatWord(submitPayLoad.walesDocs_HasElectricalInstallationConditionReport));
        if (submitPayLoad.walesDocs_HasElectricalInstallationConditionReport === 'NO') {
          caseSummary.set(`Why can the claimant not upload a copy of the Electrical Installation Condition Report (EICR)?`, submitPayLoad.walesDocs_NoEicrReason);
        } else {
          caseSummary.set(`Electrical Installation Condition Report (EICR)`, formatUploadDocName(submitPayLoad.walesDocs_ElectricalInstallation?.[0]?.value?.document_filename));
        }

      default:
        break;
    };

    await this.caseTabTableData(page, caseSummarySection.table as string);

    const misMatchMap = compareMaps(caseSummary, caseTabMap, {
      name1: `${caseSummarySection.section}`,
      name2: 'CaseSummaryDetailsTab',
    })

    if (misMatchMap.size > 0) {
      console.log(`\n❌ Differences found: ${misMatchMap.size}`);
      for (const [key, val] of misMatchMap) {
        const expectedValue = val.a === undefined ? '<missing>' : String(val.a);
        const actualValue = val.b === undefined ? '<missing>' : String(val.b);
        console.log('============================================================');
        console.log(`• key: "${String(key)}" → Expected: ${expectedValue} | Actual: ${actualValue}`);
      }
      console.log(`\n**********  END OF FAILURE LIST. ***************`);
      throw new Error(`Case Summary/Details validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'} in "${caseSummarySection.section}" section`);
    } else {
      console.log(`\n✅ Case Summary/Details VALIDATION for section "${caseSummarySection.section}" PASSED!\n`);
    }

    caseTabMap.clear();

  }

  private async caseTabTableData(page: Page, mainTable: string, subTable?: string) {

    const tableLocator = subTable
      ? `//span[normalize-space()="${mainTable}"]
        /ancestor::div[1]
        //span[normalize-space()="${subTable}"]
        /ancestor::dl/following-sibling::table[1]`
      : `//span[normalize-space()="${mainTable}"]
        /ancestor::div[1]
        //table[@class="complex-panel-table"]`;


    const tables = page.locator(tableLocator);
    const tableCount = await tables.count();

    if (tableCount === 0) {
      throw new Error(
        `Table ${subTable ? `${mainTable} -> ${subTable}` : mainTable
        } not found.`
      );
    }


    for (let i = 0; i < tableCount; i++) {
      const table = tables.nth(i);
      await expect(table).toBeVisible();

      const rows = table.locator('tr');
      const rowCount = await rows.count();

      for (let j = 0; j < rowCount; j++) {
        const row = rows.nth(j);
        if (!(await row.isVisible())) continue;

        const keyQns = row.locator('th span, th');
        const valAns = row.locator('td.case-field-content, td');

        if ((await keyQns.count()) === 0 || (await valAns.count()) === 0) continue;

        const keyText = (await keyQns.first().innerText()).trim();
        let valText = (await valAns.first().innerText()).trim().replace(/\r?\n+/g, ',');

        if (keyText === "Created on") {
          valText = valText.replace(/:\d{2} /, " ");
        }

        if (keyText && keyText.length > 0) {
          caseTabMap.set(keyText ?? '', valText ?? '');
        }
      }
    }
  };

  public async getTableDataValue(page: Page, tableHeader: string): Promise<string> {
    const tdLocator = page.locator(`//span[text()="${tableHeader}"]/ancestor::tr[1]/child::td`);
    return ((await tdLocator.textContent()) || '').trim();
  }

  public async validateCaseFileViewFolders(page: Page, caseFileView: actionData) {
    const folderLocator = page.locator('button.node').filter({ visible: true });
    // Folders behind a LaunchDarkly flag resolve to [] when the flag is off.
    const folder = (await resolveLdFlagged(caseFileView as unknown[])).flat() as string[];
    // The tree renders progressively and allTextContents() does not poll.
    await expect(async () => {
      const folderRetrieved = (await folderLocator.allTextContents()).map(item => item.slice(1));
      const missingFolders = folder.filter(name => !folderRetrieved.some(text => text.includes(name)));
      expect(missingFolders, `Missing folders: ${missingFolders.join(', ')}`).toHaveLength(0);
    }).toPass({ timeout: LONG_TIMEOUT });
  }

  public async validateCaseFileViewIndividualFolder(page: Page, caseFile: actionRecord) {
    const folderName = caseFile.folder as string;
    let submitPayLoad = caseFile.submitPayload as Record<string, any>;
    let ccPayload = caseFile.ccPayload as Record<string, any>;
    let gaPayload = caseFile.gaPayload as Record<string, any>;
    let userInputFiles:string[]= [];
    const file = caseFile.caseWorkerUpload ?? caseFile.caseWorkerAmend ?? caseFile.genApp ?? caseFile.claimantLRUpload ?? caseFile.defendantLRUpload ?? caseFile.caseWorkerHearing ?? caseFile.enforce;

    switch (folderName) {
      case 'Property documents':
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.tenancy_TenancyLicenceDocuments, 'Claimant',caseFile.claimantIndex as number || 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.notice_Documents, 'Claimant',caseFile.claimantIndex as number || 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.rentArrears_StatementDocuments, 'Claimant',caseFile.claimantIndex as number || 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.walesDocs_EnergyPerformance, 'Claimant',caseFile.claimantIndex as number || 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.walesDocs_GasSafetyReport, 'Claimant',caseFile.claimantIndex as number|| 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.walesDocs_ElectricalInstallation, 'Claimant',caseFile.claimantIndex as number || 1);
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.licenceDocuments,'Claimant',caseFile.claimantIndex as number || 1);
        if (caseFile.caseWorkerAmend) {
          userInputFiles.push(...(Array.isArray(caseFile.caseWorkerAmend) ? caseFile.caseWorkerAmend : [caseFile.caseWorkerAmend]));
          userInputFiles = userInputFiles.filter(file => file === caseFile.caseWorkerAmend as string);
        } else if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Statements of case':
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.additionalDocuments, 'Claimant', caseFile.claimantIndex as number || 1 ,'Notice for service out of the jurisdiction');
        if (ccPayload) {
          this.readDocFilesFromPayLoad(
            userInputFiles,
            ccPayload.event_data.possessionClaimResponse?.defendantResponses?.counterClaimDocuments, `CC${caseFile.defendantIndex} - Defendant`, caseFile.defendantIndex as number
          );
        }
        if (caseFile.caseWorkerAmend) {
          let oldFile = this.getFileNameByType(submitPayLoad?.additionalDocuments, 'Other document');
          oldFile = CaseManagementCommonUtils.renameDocument(oldFile as string, caseFile.date as string || '',caseFile.app as string || '', `Claimant ${caseFile.claimantIndex || 1}`);
          userInputFiles = this.updateFiles(userInputFiles, file as string, oldFile as string, caseFile.caseWorkerAmend as string,);
        } else if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Evidence':
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.additionalDocuments,'Claimant', caseFile.claimantIndex as number || 1, 'Inspection or report');
        if (caseFile.caseWorkerAmend) {
          let oldFile = this.getFileNameByType(submitPayLoad?.additionalDocuments, 'Inspection or report');
          oldFile = CaseManagementCommonUtils.renameDocument(oldFile as string, ``, ``, `Claimant ${caseFile.claimantIndex || 1}`);
          userInputFiles = this.updateFiles(userInputFiles, file as string, oldFile as string, caseFile.caseWorkerAmend as string);
        } else if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Correspondence':
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.additionalDocuments,'Claimant', caseFile.claimantIndex as number || 1, 'Legal aid certificate');
        break;

      case 'Uncategorised documents':
        this.readDocFilesFromPayLoad(userInputFiles, submitPayLoad?.additionalDocuments,'Claimant', caseFile.claimantIndex as number || 1, 'Other document');
        if (ccPayload)
          this.readDocFilesFromPayLoad(userInputFiles, ccPayload.event_data.possessionClaimResponse?.defendantResponses?.defendantDocuments, caseFile.partyType as string || 'Defendant', caseFile.defendantIndex as number)
        if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Applications':
        if (gaPayload) {
          this.readDocFilesFromPayLoad(userInputFiles, gaPayload?.xui_genapp_UploadedDocuments, caseFile.partyType as string || '', undefined, 'All Files');
          userInputFiles = this.cleanGenAppFilesArray(userInputFiles, Number(caseFile.defendantIndex ?? defendantUserDetails.length));
        }
        if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Orders and Notice of Hearings':
        if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      case 'Enforcement':
        if (file) {
          userInputFiles.push(...(Array.isArray(file) ? file : [file]));
        }
        break;

      default:
        break;
    }

    let folder = page
      .locator('button.node')
      .filter({ hasText: folderName })
      .first();
    let fileLocator = page.locator('button.node.case-file__node').filter({ visible: true })
    await expect(folder).toBeVisible({ timeout: LONG_TIMEOUT });
    const text = await folder.innerText();
    let fileCount = Number(text.match(/^\d+/)?.[0] ?? 0);

    if (caseFile.allowEmptyFolder) {
      if (fileCount > 0) {
        throw new Error(
          `Expected folder "${folderName}" to be empty, but found ${fileCount} file(s)`
        );
      }
      return;
    }

    if (!caseFile.allowEmptyFolder && (fileCount === 0 || (Array.isArray(file) && fileCount < file.length))) {
      await expect(async () => {
        await performAction('clickTab', home.caseSummary);
        await performAction('clickTab', home.caseFileView);
        await this.checkFolderCount(page);
        const text = await folder.innerText();
        fileCount = Number(text.match(/^\d+/)?.[0] ?? 0);
        if (Array.isArray(file)) {
          expect(fileCount).toEqual(file.length);
        } else {
          expect(fileCount).toBeGreaterThan(0);
        }
      }).toPass({
        timeout: VERY_LONG_TIMEOUT + LONG_TIMEOUT,
      });
    }

    if (fileCount === 0) {
      throw new Error(`For folder "${folderName}" files are not present`);
    }
    await folder.click();
    await expect(async () => {
      expect(await fileLocator.count(), `Files have not rendered for "${folderName}"`).toBeGreaterThan(0);
    }).toPass({
      timeout: MEDIUM_TIMEOUT,
    });
    const expectedFiles = caseFile.expectedFiles as string[] | undefined;
    let fileArray: string[] = [];
    if (expectedFiles) {
      let refreshCaseFile = false;
      await expect(async () => {
        if (refreshCaseFile) {
          await page.reload({ waitUntil: 'domcontentloaded' });
          await performAction('clickTab', home.caseFileView);
          fileCount = Number((await folder.innerText()).match(/^\d+/)?.[0] ?? 0);
          if ((await folder.getAttribute('aria-expanded')) !== 'true') {
            await folder.click();
          }
        }
        refreshCaseFile = true;
        fileArray = (await fileLocator.allTextContents()).map(text => text
          .replace(/\s*\d{1,2} [A-Za-z]{3} \d{4} \d{1,2}:\d{2}\s*$/, '')
          .trim());

        expect(fileArray, 'File count matching').toHaveLength(fileCount);
        expect(fileArray, `validating files for "${folderName}"`).toEqual(expect.arrayContaining(expectedFiles));
      }).toPass({ timeout: LONG_TIMEOUT });
    } else {
      // The tree expands asynchronously, so poll until the rendered file count settles.
      await expect(fileLocator).toHaveCount(fileCount, { timeout: LONG_TIMEOUT });
      const actualFileCount = await fileLocator.count();
      expect(actualFileCount, 'File count matching').toEqual(fileCount);
      fileArray = this.cleanFilesArray(await fileLocator.allTextContents(), !!caseFile.caseWorkerHearing);
      expect(userInputFiles.sort(), `validating files for "${folderName}"`).toEqual(fileArray.sort());
    }
    console.log(`\n✅ The files under section "${folderName}" are \n "${fileArray}"`);

    if ((await folder.first().getAttribute('aria-expanded')) === 'true') {
      await folder.first().click();
      await expect(folder.first()).toHaveAttribute('aria-expanded', 'false');
    }
  }

  public  cleanFilesArray(filesArray: string[],formatting?:boolean): string[] {

    const uniqueFiles = formatting
      ? [...new Set(filesArray.map(text => text.trim()))]
      : [...new Set(
        filesArray.map(f =>
          f
            .replace(/\s+\d{1,2}\s+[A-Za-z]{3}\s+\d{4}\s+\d{2}:\d{2}$/, '')
            .trim()
        )
      )];

    return uniqueFiles;
  }

  public readDocFilesFromPayLoad(mainArray: string[], subArray: any[],party?: string,index?: number, multiDocsLabel?: string) {

    const partyLabel = [party, index].filter(Boolean).join(' ');

    if (subArray && Array.isArray(subArray)) {
      subArray.forEach(doc => {
        if (multiDocsLabel && multiDocsLabel !== 'All Files') {
          const valueLabel = doc.value?.documentType?.valueLabel;
          const filename = doc.value?.document?.document_filename ?? doc.value?.document_filename;

          if (multiDocsLabel === valueLabel && filename) {
            mainArray.push(CaseManagementCommonUtils.renameDocument(filename,'','',partyLabel || undefined));
          }
        } else {
          const filename =
            doc.value?.document?.document_filename ??
            doc.value?.document_filename;

          if (filename) {
            mainArray.push(CaseManagementCommonUtils.renameDocument(filename,'','',partyLabel || undefined));
          }
        }
      });
    }
  }

  public async validateCaseListTable(page: Page, caseList: actionRecord){
    let submitPayLoad = caseList.submitPayload as Record<string, any>;
    let createPayLoad = caseList.createPayload as Record<string, any>;
    const mainTable = page.locator('#search-result thead');
    await expect(mainTable).toBeVisible({ timeout: MEDIUM_TIMEOUT, visible: true });
    const tHeader = mainTable.locator('th');

    const headers = await tHeader.allTextContents();

    const cleanedHeaders = headers
      .map(h => h.replace(/\u200B/g, '').replace(/\s*▼\s*/, '').trim())
      .filter(Boolean);
    expect(cleanedHeaders, 'validating  case list table header').toEqual(home.caseListTableHeader);
    const userInputArray: string[] = [caseInfo.fid, submitPayLoad.claimantName, await this.getDefendantClaimDetails(submitPayLoad), createPayLoad.propertyAddress.PostCode as string, formatCaseStateText(caseInfo.state)];
    const caseValueRetrieved = await this.findCasePagination(page, caseInfo.fid);
    expect(caseValueRetrieved, 'validating  case list table header').toEqual(userInputArray);
  }

  private async findCasePagination(page: Page,caseNumber:string): Promise<string[]>{

    const nextButton = page.locator('.pagination-next');
    const rows = page.locator('#search-result tbody tr');
    let pageNumber = 1;

    while (true) {
      await expect(rows.first()).toBeVisible();
      const rowCount = await rows.count();

      for (let i = 0; i < rowCount; i++) {
        const row = rows.nth(i);
        const rowText = await row.innerText();
        if (rowText.includes(caseNumber)) {
          console.log(`Case number "${caseNumber}" found on page ${pageNumber}, row ${i + 1}`);
          const cells = row.locator('td');
          const values = await cells.allTextContents();
          const formattedTexts = values
            .map(h => h.replace(/\u200B/g, '').trim())
            .filter(Boolean);
            return formattedTexts;
        }
      }

      const hasNextButton = await nextButton.count() > 0;
      const nextButtonState = await nextButton.getAttribute('class');

      if (!hasNextButton || nextButtonState?.includes('disabled')) {
        throw new Error(
          `Case number ${caseNumber} was not found after checking ${pageNumber} page(s).`
        );
      }
      await nextButton.click();
      await page.waitForLoadState();
      await waitForSpinner(page);
      pageNumber++;
    }
  }

  private async getDefendantClaimDetails(defendantsDetails: actionRecord): Promise<string> {

    let originalDefendantDetails: string[] = [];
    const payLoad = defendantsDetails as Record<string, any>;
    if (payLoad.defendant1.nameKnown === 'YES') {
      originalDefendantDetails.push(
        `${payLoad.defendant1.lastName}`
      );
    } else {
      originalDefendantDetails.push(
        `persons unknown`
      );
    }

    if (payLoad.addAnotherDefendant === 'YES') {

      for (const defendant of payLoad.additionalDefendants) {
        if (defendant.value.nameKnown === 'YES') {
          originalDefendantDetails.push(`${defendant.value.lastName}`);
        } else {
          originalDefendantDetails.push(
            `persons unknown`
          );
        }
      }
    }

    let defendantText: string;

    if (originalDefendantDetails.length > 2) {
      defendantText = `${originalDefendantDetails[0]}, ${originalDefendantDetails[1]} and Others`;
    } else {
      defendantText = originalDefendantDetails.join(', ');
    }
    return defendantText;

  }

  public async validateTabAccess(page: Page, tab: actionRecord) {
    await test.step(`Tab access check for user "${tab.user}"`, async () => {
      const user = tab.user as string
      const tabLoc = page.getByRole('tab');
      await expect(tabLoc.first()).toBeVisible({ timeout: SHORT_TIMEOUT });
      const tabs = (await tabLoc.allTextContents()).map(t => t.trim());
      if (['Hearing Centre Administrator', 'Hearing Centre Team Leader'].includes(user)) {
        expect(tabs,`Tabs seen: ${tabs.join(' | ')}`).toEqual(expect.arrayContaining(tabs));
      } else {
        expect(tabs.slice().sort(),`Tabs seen: ${tabs.join(' | ')}`).toEqual(tabs.slice().sort());
      }
    });
  }

  public async validateTabNotPresent(page: Page, tab: actionRecord) {
    await test.step(`Tab access check for user "${tab.user}"`, async () => {
      const tabLoc = page.getByRole('tab');
      await expect(tabLoc.first()).toBeVisible({ timeout: SHORT_TIMEOUT });
      const tabs = (await tabLoc.allTextContents()).map(t => t.trim());
      expect(tabs.slice().sort(), `tabs seen: ${tabs.join(' | ')}`)
        .not.toContain((tab.tabs as string[]));
    });
  }

  public cleanGenAppFilesArray(filesArray: string[], defendantCount: number, party: string = 'Defendant'): string[] {
    const result: string[] = [];


    for (const file of filesArray) {
      result.push(
        ...CaseManagementCommonUtils.getAllGenApplicationFiles(defendantCount, file, party)

      );
    }

    return result;
  }

  private async noticeOfChange(caseReferenceNumber: actionRecord) {
    await performAction('inputText', noc.onlineCaseReferenceNumberTextLabel, caseReferenceNumber.caseRefNo);
    await performAction('clickButton', noc.continueButton);
  }

  private async clientDetails(clientName: actionRecord) {
    await performAction('inputText', clientDetails.firstNameTextLabel, clientName.firstName);
    await performAction('inputText', clientDetails.lastNameTextLabel, clientName.lastName);
    await performAction('clickButton', clientDetails.continueButton);
  }

  private async checkAndSubmit(nocData: actionRecord){
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.caseRefNo,
    });
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.firstName,
    });
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.lastName,
    });
    await performAction('check', checkAndSubmit.iConfirmCheckbox);
    await performAction('check', checkAndSubmit.iHaveServedCheckbox);
    await performAction('clickButton', checkAndSubmit.submitButton);
  }

  private async verifyChangeLink(nocData: actionRecord) {
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.caseRefNo,
    });
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.firstName,
    });
    await performValidation('text', {
      elementType: 'tableElement',
      text: nocData.lastName,
    });
    await performAction('clickButton', checkAndSubmit.changeButton);
  }

  private async validateErrorPage(nocData: actionRecord) {
    await performValidation('text', { elementType: 'heading', text: somethingWentWrong.mainHeader });
    await performValidation('text', { elementType: 'paragraph', text: somethingWentWrong.yourOrganisationParagraph });
    await performValidation('text', { elementType: 'paragraph', text: somethingWentWrong.yourNoticeParagraph });
    await performValidation('text', { elementType: 'paragraph', text: somethingWentWrong.moreInfoParagraph });
    await performValidation('text', { elementType: 'link', text: somethingWentWrong.contactUs });
  }

  private async noticeOfChangeSuccessful(page: Page, nocData: actionRecord) {
    await expect(page.locator('h1.govuk-panel__title')).toHaveText(
      `Notice of change successful You're now representing a client on case ${nocData.caseRefNo}`
    );
  }

  private async createPartialClaimDetails() {
    await performAction('clickTab', home.createCaseTab);
    await performAction('selectJurisdictionCaseTypeEvent');
    await performAction('housingPossessionClaim');
    await performAction('selectAddress', {
      postcode: addressDetails.englandCourtAssignedPostcodeTextInput,
      addressIndex: addressDetails.addressIndex
    });
    await performValidation('mainHeader', addressCheckYourAnswers.mainHeader)
    await performAction('submitAddressCheckYourAnswers');
    await performValidation('bannerAlert', addressCheckYourAnswers.caseCreatedBanner);
    await performAction('extractCaseIdFromAlert');
    await performAction('provideMoreDetailsOfClaim');
    await performAction('selectClaimantName', claimantInformation.yesRadioOption);
    await performValidation('mainHeader', claimantType.mainHeader);
    await performAction('selectClaimantType', claimantType.englandRegisteredProviderForSocialHousingDynamicRadioOption);
    await performAction('selectClaimType', claimType.noRadioOption);
    await performAction('clickButtonAndVerifyPageNavigation', claimType.continueButton, contactPreferences.mainHeader);
  }

  private async resumePartialClaim() {
    await performAction('clickButtonAndVerifyPageNavigation', resumeClaim.continue, resumeClaimOptions.mainHeader);
    await performAction('selectResumeClaimOption', resumeClaimOptions.yes);
    await performValidation('radioButtonChecked', claimantInformation.yesRadioOption, true);
    await performAction('clickButtonAndVerifyPageNavigation', claimantInformation.continueButton, claimantType.mainHeader);
    await performValidation('radioButtonChecked', claimantType.englandRegisteredProviderForSocialHousingDynamicRadioOption, true);
    await performAction('verifyPageAndClickButton', claimantType.continueButton, claimantType.mainHeader);
    await performValidation('radioButtonChecked', claimType.noRadioOption, true);
    await performAction('verifyPageAndClickButton', claimType.continueButton, claimType.mainHeader);
    await performValidation('mainHeader', contactPreferences.mainHeader)
    await performAction('selectContactPreferences', {
      notifications: contactPreferences.yesRadioOption,
      correspondenceAddress: contactPreferences.yesRadioOption,
      phoneNumber: contactPreferences.noRadioOption
    });
    await performAction('addDefendantDetails', {
      nameOption: defendantDetails.yesRadioOption, firstName: defendantDetails.defendantsFirstNameTextInput, lastName: defendantDetails.defendantsLastNameTextInput,
      correspondenceAddressOption: defendantDetails.yesRadioOption, correspondenceAddressSameOption: defendantDetails.noRadioOption, address: defendantDetails.postcodeTextInput,
      addAdditionalDefendantsOption: defendantDetails.noRadioOption
    });
    await performAction('selectTenancyOrLicenceDetails', {
      tenancyOrLicenceType: tenancyLicenceDetails.assuredTenancyRadioOption,
      day: tenancyLicenceDetails.dayTextInput,
      month: tenancyLicenceDetails.monthTextInput,
      year: tenancyLicenceDetails.yearTextInput,
      question: tenancyLicenceDetails.doYouHaveACopyOftenancyQuestion,
      option: tenancyLicenceDetails.noRadioOption,
      reason: tenancyLicenceDetails.reasonForNoCopyInputText
    });
    await performAction('selectGroundsForPossession', { groundsRadioInput: groundsForPossession.noRadioOption });
    await performAction('selectYourPossessionGrounds', {
      mandatory: [whatAreYourGroundsForPossession.mandatory.holidayLet, whatAreYourGroundsForPossession.mandatory.ownerOccupier],
      discretionary: [whatAreYourGroundsForPossession.discretionary.domesticViolence14A, whatAreYourGroundsForPossession.discretionary.rentArrears],
    });
    await performAction('enterReasonForPossession',
      [whatAreYourGroundsForPossession.mandatory.holidayLet, whatAreYourGroundsForPossession.mandatory.ownerOccupier,
      whatAreYourGroundsForPossession.discretionary.domesticViolence14A])
    await performAction('selectPreActionProtocol', preactionProtocol.yesRadioOption);
    await performValidation('mainHeader', mediationAndSettlement.mainHeader);
    await performAction('selectMediationAndSettlement', {
      attemptedMediationWithDefendantsOption: mediationAndSettlement.yesRadioOption,
      settlementWithDefendantsOption: mediationAndSettlement.noRadioOption,
    });
    await performValidation('mainHeader', checkingNotice.mainHeader);
    await performAction('selectNoticeOfYourIntention', {
      question: checkingNotice.haveYouServedNoticeToQuestion,
      option: checkingNotice.noRadioOption
    });
    await performValidation('mainHeader', rentDetails.mainHeader);
    await performAction('provideRentDetails', { rentFrequencyOption: rentDetails.weeklyRadioOption, rentAmount: '800' });
    await performValidation('mainHeader', rentArrears.mainHeader);
    await performAction('provideDetailsOfRentArrears', {
      files: ['rentArrears.pdf'],
      rentArrearsAmountOnStatement: '1000',
      rentPaidByOthersOption: rentArrears.yesRadioOption,
    });
    await performValidation('mainHeader', moneyJudgment.mainHeader);
    await performAction('selectMoneyJudgment', moneyJudgment.yesRadioOption);
    await performValidation('mainHeader', claimantCircumstances.mainHeader);
    await performAction('selectClaimantCircumstances', {
      circumstanceOption: claimantCircumstances.yesRadioOption,
      claimantInput: claimantCircumstances.giveDetailsAboutCircumstancesIsRequiredTextInput
    });
    await performValidation('mainHeader', defendantCircumstances.mainHeader);
    await performAction('selectDefendantCircumstances', {
      defendantCircumstance: defendantCircumstances.yesRadioOption,
      additionalDefendants: false
    });
    await performValidation('mainHeader', alternativesToPossession.mainHeader);
    await performAction('selectAlternativesToPossession');
    await performValidation('mainHeader', additionalReasonsForPossession.mainHeader);
    await performAction('selectAdditionalReasonsForPossession', additionalReasonsForPossession.yesRadioOption);
    await performValidation('mainHeader', underlesseeMortgageeEntitledToClaimRelief.mainHeader);
    await performAction('selectUnderlesseeOrMortgageeEntitledToClaim', {
      question: underlesseeMortgageeEntitledToClaimRelief.isThereAnUnderlesseeQuestion,
      option: underlesseeMortgageeEntitledToClaimRelief.noRadioOption
    });
    await performAction('wantToUploadDocuments', {
      question: wantToUploadDocuments.uploadAnyAdditionalDocumentsQuestion,
      option: wantToUploadDocuments.noRadioOption
    });
    await performAction('selectApplications', generalApplication.yesRadioOption);
    await performValidation('mainHeader', claimLanguageUsed.mainHeader);
    await performAction('selectLanguageUsed', {
      question: claimLanguageUsed.whichLanguageDidYouUseQuestion,
      option: claimLanguageUsed.englishLRadioOption
    });
    await performAction('completingYourClaim', completingYourClaim.submitAndPayForClaimRadioOption);
    await performAction('selectStatementOfTruth', {
      completedBy: statementOfTruth.claimantRadioOption,
      iBelieveCheckbox: statementOfTruth.iBelieveTheFactsHiddenCheckbox,
      fullNameTextInput: statementOfTruth.fullNameHiddenTextInput,
      positionOrOfficeTextInput: statementOfTruth.positionOrOfficeHeldHiddenTextInput
    });
    await performAction('clickButton', checkYourAnswers.submitClaim);
    await performAction('payClaimFee');
    await performValidation('bannerAlert', checkYourAnswers.makeAClaimSuccessBanner);

  }
  private async checkFolderCount(page: Page) {
    let folderLocator = page.locator('button.node').filter({ visible: true })
    await expect(async () => {
      expect(await folderLocator.count()).toBeGreaterThan(0)
    }).toPass({
      timeout: MEDIUM_TIMEOUT,
    });
  }

  private async getAllPartyDetails(allPartiesDetails: actionRecord) {

      let originalDefendantDetails: string[] = [];
      const payLoad = allPartiesDetails.payLoad as Record<string, any>;
      if (allPartiesDetails.defendant1NameKnown === 'YES') {
        originalDefendantDetails.push(
          `${payLoad.defendant1.firstName} ${payLoad.defendant1.lastName} - Defendant 1`
        );
      } else {
        originalDefendantDetails.push(
          `null null`
        );
      }

      if (allPartiesDetails.additionalDefendants === 'YES') {

        for (const [index, defendant] of payLoad.additionalDefendants.entries()) {
          if (defendant.value.nameKnown === 'YES') {
            originalDefendantDetails.push(`${defendant.value.firstName} ${defendant.value.lastName} - Defendant ${index + 2}`);
          } else {
            originalDefendantDetails.push(
              `null null`
            );
          }
        }
      }

      allPartyDetails = [...new Set(originalDefendantDetails.filter(n => n.trim().toLowerCase() !== "null null")),
      ...originalDefendantDetails.filter(n => n.trim().toLowerCase() === "null null")
      ];
      allPartyDetails.push(`${payLoad.claimantName} - Claimant 1`);
    }

  private updateFiles(files: string[], uploadedFile?: string, oldFile?: string, amendedFile?: string): string[] {
    if (oldFile && amendedFile) {
      return files
        .filter(file => file !== oldFile)
        .concat(amendedFile);
    }

    if (uploadedFile) {
      files.push(uploadedFile);
    }

    return files;
  }

  private getFileNameByType(documents: any[], documentType: string): string | undefined {
    return documents.find(
      doc => doc.value?.documentType?.valueLabel === documentType,
    )?.value?.document?.document_filename
      ?? documents.find(
        doc => doc.value?.documentType?.valueLabel === documentType,
      )?.value?.document_filename;
  }

}
