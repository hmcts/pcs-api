import { test, expect, Page } from '@playwright/test';
import path from 'path';
import { performAction, performActions, performValidation } from '@utils/controller-enforcement';
import { IAction, actionRecord } from '@utils/interfaces/action.interface';
import {
  yourHCEO,
  evidenceUpload
} from '@data/page-data/page-data-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import {
  createCaseApiData,
  paymentApiData,
  submitCaseApiData
} from '@data/api-data';
import {actionRetries, LONG_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT, VERY_SHORT_TIMEOUT} from 'playwright.config';
import { EnforcementCommonUtils } from '@utils/actions/element-actions/enforcementUtils.action';
import { caseSummary, enterPaymentDetails, home, serviceRequest } from '@data/page-data';
import { reviewSupport } from '@data/page-data-figma/page-data-common-component/reviewSupport.page.data';
import {
  propertyAccessDetails,
  livingInTheProperty,
  nameAndAddressForEviction,
  evictionRisksPosed,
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
  statementOfTruth,
  confirmHCEOfficer, defendantInBreathingSpace, missedPayments,
  cannotApplyForWarrantInfo,
  additionalInformation,
  generalApplication
} from '@data/index.selector.enforcement';
import { deleteThisDraftApplication } from '@data/page-data-figma/page-data-enforcement-figma/deleteThisDraftApplication.page.data';
import { draftApplicationDeleted } from '@data/page-data-figma/page-data-enforcement-figma/draftApplicationDeleted.page.data';
import Axios from "axios";
import {checkYourAnswersEnforcement} from "@data/page-data-figma/page-data-enforcement-figma";
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { actionData } from '../custom-actions-caseManagement/caseManagementUtils.action';

export const addressInfo = {
  buildingStreet: createCaseApiData.createCasePayload.propertyAddress.AddressLine1,
  addressLine2: createCaseApiData.createCasePayload.propertyAddress.AddressLine2,
  townCity: createCaseApiData.createCasePayload.propertyAddress.PostTown,
  engOrWalPostcode: createCaseApiData.createCasePayload.propertyAddress.PostCode
};

export let defendantDetails: string[] = [];
export const moneyMap = new Map<string, number>();
export const fieldsMap = new Map<string, string>();

export class EnforcementAction implements IAction{
  async execute(page: Page, action: string, fieldName: string | actionRecord, data?: actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['validateWritOrWarrantFeeAmount', () => this.validateWritOrWarrantFeeAmount(fieldName as actionRecord, page)],
      ['validateGetQuoteFromBailiffLink', () => this.validateGetQuoteFromBailiffLink(fieldName as actionRecord, page)],
      ['selectApplicationType', () => this.selectApplicationType(fieldName as actionRecord, page)],
      ['cannotApplyForWarrantInfo', () => this.validateCannotApplyForWarrant(fieldName as actionRecord)],
      ['confirmClaimTransferredToHighCourt', () => this.confirmClaimTransferredToHighCourt(fieldName as actionRecord, page)],
      ['selectHaveHiredHCEO', () => this.selectHaveHiredHCEO(fieldName as actionRecord, page)],
      ['nameYourHCEO', () => this.nameYourHCEO(fieldName as actionRecord, page)],
      ['selectNameAndAddressForEviction', () => this.selectNameAndAddressForEviction(fieldName as actionRecord, page)],
      ['confirmDefendantsDOB', () => this.confirmDefendantsDOB(fieldName as actionRecord, page)],
      ['enterDefendantsDOB', () => this.enterDefendantsDOB(page, fieldName as actionRecord)],
      ['selectEveryoneLivingAtTheProperty', () => this.selectEveryoneLivingAtTheProperty(fieldName as actionRecord, page)],
      ['selectPermissionFromJudge', () => this.selectPermissionFromJudge(page)],
      ['getDefendantDetails', () => this.getDefendantDetails(fieldName as actionRecord)],
      ['selectPeopleWhoWillBeEvicted', () => this.selectPeopleWhoWillBeEvicted(fieldName as actionRecord, page)],
      ['selectPeopleYouWantToEvict', () => this.selectPeopleYouWantToEvict(fieldName as actionRecord, page)],
      ['selectRiskPosedByEveryoneAtProperty', () => this.selectRiskPosedByEveryoneAtProperty(fieldName as actionRecord, page)],
      ['provideRiskPosedByEveryoneAtProperty', () => this.provideRiskPosedByEveryoneAtProperty(fieldName as actionRecord, page)],
      ['provideHowDefendantReturnToProperty', () => this.provideHowDefendantReturnToProperty(fieldName as actionRecord, page)],
      ['selectVulnerablePeopleInTheProperty', () => this.selectVulnerablePeopleInTheProperty(fieldName as actionRecord, page)],
      ['provideDetailsBasedOnRadioOptionSelection', () => this.provideDetailsBasedOnRadioOptionSelection(fieldName as actionRecord, page)],
      ['provideMoneyOwed', () => this.provideMoneyOwed(fieldName as actionRecord, page)],
      ['provideLegalCosts', () => this.provideLegalCosts(fieldName as actionRecord, page)],
      ['provideLandRegistryFees', () => this.provideLandRegistryFees(fieldName as actionRecord, page)],
      ['provideAmountToRePay', () => this.provideAmountToRePay(fieldName as actionRecord, page)],
      ['validateAmountToRePayTable', () => this.validateAmountToRePayTable(fieldName as actionRecord)],
      ['selectLanguageUsed', () => this.selectLanguageUsed(fieldName as actionRecord, page)],
      ['confirmSuspendedOrder', () => this.confirmSuspendedOrder(fieldName as actionRecord, page)],
      ['selectStatementOfTruth', () => this.selectStatementOfTruth(fieldName as actionRecord, page)],
      ['selectStatementOfTruthWrit', () => this.selectStatementOfTruthWrit(fieldName as actionRecord, page)],
      ['uploadEvidenceThatDefendantsAreAtProperty', () => this.uploadEvidenceThatDefendantsAreAtProperty(fieldName as actionRecord, page)],
      ['inputErrorValidation', () => this.inputErrorValidation(page, fieldName as actionRecord)],
      ['validatePrePopulatedData', () => this.validatePrePopulatedData(fieldName as actionRecord)],
      ['resumeDraftApplication', () => this.resumeDraftApplication(page)],
      ['deleteDraftApplication', () => this.deleteDraftApplication()],
      ['continueFromCYAPage', () => this.continueFromCYAPage(fieldName as actionRecord)],
      ['selectPayClaimFee', () => this.selectPayClaimFee(fieldName as actionRecord, page)],
      ['isDefendantInBreathingSpace', () => this.isDefendantInBreathingSpace(fieldName as actionRecord)],
      ['validateBreathingSpaceNotSurePage', () => this.validateBreathingSpaceNotSurePage(fieldName as actionRecord, page)],
      ['youNeedPermissionFromAJudge', () => this.youNeedPermissionFromAJudge(fieldName as actionRecord)],
      ['validateGeneralApplicationPage', () => this.validateGeneralApplicationPage()],
      ['uploadStatement', () => this.uploadStatement(fieldName as actionRecord, page)],
      ['missedPayments', () => this.missedPayments(fieldName as actionRecord, page)],
      ['payEnforcementFee', () => this.payEnforcementFee(fieldName as actionRecord, page)],
      ['selectPaymentTypePBA', () => this.selectPaymentTypePBA(fieldName as actionRecord, page)],
      ['verifyFeeStatusInServiceTab', () => this.verifyFeeStatusInServiceTab(fieldName as actionRecord, page)],
      ['selectPaymentByCard', () => this.selectPaymentByCard(fieldName as actionRecord, page)],
      ['enterPaymentDetails', () => this.enterPaymentDetails(fieldName as actionRecord)],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async deleteDraftApplication(): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.deleteDraftApplicationEvent,
      nextPage: deleteThisDraftApplication.mainHeader
    });
    await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
    await performAction('clickButton', deleteThisDraftApplication.continueButton);
    await performValidation('errorMessage', {
      header: deleteThisDraftApplication.errorMessageHeader,
      message: deleteThisDraftApplication.deleteDraftApplicationRequiredError,
    });
    await performAction('clickRadioButton', {
      question: deleteThisDraftApplication.deleteDraftApplicationQuestion,
      option: deleteThisDraftApplication.noRadioOption,
    });
    await performAction('clickButton', deleteThisDraftApplication.continueButton);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);
    await performAction('clickTab', home.caseSummary);
    await performValidation('mainHeader', caseSummary.mainHeader);
    await performAction('selectEventAndGo', {
      eventType: caseSummary.deleteDraftApplicationEvent,
      nextPage: deleteThisDraftApplication.mainHeader
    });
    await performValidation('mainHeader', deleteThisDraftApplication.mainHeader);
    await performAction('clickRadioButton', {
      question: deleteThisDraftApplication.deleteDraftApplicationQuestion,
      option: deleteThisDraftApplication.yesRadioOption,
    });
    await performAction('clickButton', deleteThisDraftApplication.continueButton);
    await performValidation('mainHeader', draftApplicationDeleted.mainHeader);
    await performAction('clickButton', draftApplicationDeleted.closeAndReturnToCaseListButton);
    await performValidation('mainHeader', reviewSupport.casePartiesHeader);
  }

  private async resumeDraftApplication(page: Page): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.resumeDraftApplicationEvent
    });
    await expect(page.getByText('Resume draft application', { exact: true })).toBeVisible();
    await performValidation('mainHeader', enforcementApplication.mainHeader);
  }

  private async validateWritOrWarrantFeeAmount(summaryOption: actionRecord, page: Page) {
    await performAction('expandSummary', summaryOption.type);
    // Direct Playwright: fees come from the fees register and change, so the amount is read from the page and matched
    // to a £ pattern; the shared formLabelValue validation only compares exact text.
    const feeText = async (label: string) =>
      (await page.locator(`//p[normalize-space(.)="${label}"]/following-sibling::ul[1]/li[1]`).innerText()).trim();
    const warrantFeeText = await feeText(summaryOption.label1 as string);
    const writFeeText = await feeText(summaryOption.label2 as string);
    expect(warrantFeeText).toMatch(summaryOption.text1 as RegExp);
    expect(writFeeText).toMatch(summaryOption.text2 as RegExp);
    await performAction('expandSummary', summaryOption.type);
    const warrantJourney = summaryOption.journey === enforcementApplication.warrantOfPossessionRadioOption;
    const feeType = warrantJourney
      ? enforcementApplication.typeofFee.warrantOfPossessionFee
      : enforcementApplication.typeofFee.writOfPossessionFee;

    const writOrWarrantFeeAmt = EnforcementCommonUtils.retrieveAmountFromString(warrantJourney ? warrantFeeText : writFeeText);
    moneyMap.set(feeType, writOrWarrantFeeAmt);
  }

  private async validateGetQuoteFromBailiffLink(bailiffQuote: actionRecord, page: Page) {
    await performAction('expandSummary', bailiffQuote.type);
    await this.validateHiddenElements(bailiffQuote.hiddenElements as { elementType: string; text: string | RegExp }[], page);
    await performAction('expandSummary', bailiffQuote.type);
  }

  private async selectApplicationType(applicationType: actionRecord, page: Page) {
    await this.addFieldsToMap(applicationType);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: applicationType.question, option: applicationType.option });
    if (applicationType.option === enforcementApplication.writOfPossessionRadioOption && applicationType.option1 !== enforcementApplication.noRadioOptionHidden) {
      await this.checkClaimTransferredToHighCourt(applicationType.question1 as string, applicationType.question2 as string);
      await performAction('reTryOnCallBackError', enforcementApplication.continueButton, applicationType.nextPage as string);
    } else if (applicationType.option === enforcementApplication.warrantOfPossessionRadioOption || applicationType.option === enforcementApplication.warrantOfRestitutionRadioOptionDynamic) {
      await performAction('reTryOnCallBackError', enforcementApplication.continueButton, applicationType.nextPage as string);
    } else if(applicationType.option === enforcementApplication.writOfPossessionRadioOption && applicationType.option1 === enforcementApplication.noRadioOptionHidden) {
      await performAction('clickRadioButton', { question: applicationType.question1, option: enforcementApplication.noRadioOptionHidden });
      await performAction('reTryOnCallBackError', enforcementApplication.continueButton, applicationType.nextPage as string);
    }
  }

  private async isDefendantInBreathingSpace(breathingSpaceData: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: defendantInBreathingSpace.isDefendantCurrentlyInBreathingSpaceQuestion, option: breathingSpaceData.option });
    await performAction('reTryOnCallBackError', defendantInBreathingSpace.continueButton, breathingSpaceData.nextPage as string);
  }

  private async validateBreathingSpaceNotSurePage(notSureData: actionRecord, page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await this.validateHiddenElements(notSureData.hiddenElements as { elementType: string; text: string | RegExp }[], page);
  }

  private async validateHiddenElements(hiddenElements: { elementType: string; text: string | RegExp }[] = [], page: Page) {
    const tagFor: Record<string, string> = { paragraph: 'p', listItem: 'li', p: 'p' };
    for (const element of hiddenElements) {
      const pattern = element.text;
      if (pattern instanceof RegExp) {
        // Direct Playwright: text with a fee amount is matched to a pattern (fees change), and the shared 'text'
        // validation only takes exact text. Whitespace is normalised because the HTML wraps the text over lines.
        await expect.poll(async () =>
          (await page.locator(tagFor[element.elementType] ?? element.elementType).filter({ visible: true }).allInnerTexts())
            .some(text => pattern.test(text.replace(/\s+/g, ' ').trim())),
          { message: `Expected a visible ${element.elementType} matching ${pattern}` }
        ).toBe(true);
      } else {
        await performValidation('text', { elementType: element.elementType, text: pattern });
      }
    }
  }

  private async missedPayments(missedPaymentsData: actionRecord, page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('expandSummary', missedPayments.iWantToSaveThisApplicationAndReturnToItLaterLink);
    await performValidation('text', { elementType: 'paragraph', text: missedPayments.thisWillSaveHiddenParagraph });
    await performValidation('text', { elementType: 'listItem', text: missedPayments.cancelHiddenListItem });
    await performValidation('text', { elementType: 'listItem', text: missedPayments.chooseHiddenListItem });
    await performValidation('text', { elementType: 'containerText', text: missedPayments.ifYouWantToSaveHiddenText });
    await performAction('expandSummary', missedPayments.iWantToSaveThisApplicationAndReturnToItLaterLink);
    // Direct Playwright: the question has no hint text, and no shared validation checks that a hint is absent.
    await expect(page.locator('.govuk-hint, .form-hint').filter({ visible: true })).toHaveCount(0);
    await performAction('clickRadioButton', { question: missedPayments.haveDefendantsMissedPaymentsQuestion, option: missedPaymentsData.option });
    await performAction('reTryOnCallBackError', missedPayments.continueButton, missedPaymentsData.nextPage as string);
  }

  private async uploadStatement(uploadStatementData: actionRecord, page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    // Direct Playwright: this is a placeholder page with no fields, and no shared validation checks that a page has no inputs.
    await expect(page.locator('form input:not([type="hidden"]), form textarea, form select').filter({ visible: true })).toHaveCount(0);
    // Direct Playwright: the body must be empty (the case header lines sit outside the form), and the shared
    // validations and validateHiddenElements only check that text is present, not that it is absent.
    await expect(page.locator('main form')).toBeVisible();
    await expect(page.locator('main form :is(p, h2, h3, li):not(:has(button))').filter({ visible: true, hasText: /\S/ })).toHaveCount(0);
    await performAction('reTryOnCallBackError', uploadStatementData.continueButton, uploadStatementData.nextPage as string);
  }

  private async validateGeneralApplicationPage() {
    await performValidation('mainHeader', generalApplication.mainHeader);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
  }

  private async validateCannotApplyForWarrant(cannotApplyForWarrantData: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performValidation('text', { elementType: 'paragraph', text: cannotApplyForWarrantInfo.permissionExplanationParagraph });
    await performValidation('text', { elementType: 'paragraph', text: cannotApplyForWarrantInfo.differentTermHeader });
    await performValidation('text', { elementType: 'paragraph', text: cannotApplyForWarrantInfo.differentTermParagraph });
    await performValidation('text', { elementType: 'link', text: cannotApplyForWarrantInfo.askTheJudgeLink });
  }


  private async checkClaimTransferredToHighCourt(question1: string, question2: string) {
    await performAction('clickRadioButton', { question: question1, option: enforcementApplication.yesRadioOptionHidden });
    await performAction('clickRadioButton', { question: question2, option: enforcementApplication.noRadioOptionHidden });
    await performAction('clickButton', enforcementApplication.continueButton);
    await performValidation('errorMessage', { header: enforcementApplication.errorErrorMessageHeader, message: enforcementApplication.errMessageDynamic });
    await performAction('clickButton', enforcementApplication.continueButton);
    await performAction('clickRadioButton', { question: question1, option: enforcementApplication.yesRadioOptionHidden });
    await performAction('clickRadioButton', { question: question2, option: enforcementApplication.yesRadioOptionHidden });
  }

  private async confirmClaimTransferredToHighCourt(transfer: actionRecord, page: Page) {
    await this.addFieldsToMap(transfer);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: transfer.question, option: transfer.option });
    await performAction('reTryOnCallBackError', enforcementApplication.continueButton, transfer.nextPage as string);
  }

  private async getDefendantDetails(defendantsDetails: actionRecord) {

    let originalDefendantDetails: string[] = [];
    const payLoad = defendantsDetails.payLoad as Record<string, any>;
    if (defendantsDetails.defendant1NameKnown === 'YES') {
      originalDefendantDetails.push(
        `${payLoad.defendant1.firstName} ${payLoad.defendant1.lastName}`
      );
    } else {
      originalDefendantDetails.push(
        `Person unknown`
      );
    }

    if (defendantsDetails.additionalDefendants === 'YES') {
      for (const defendant of payLoad.additionalDefendants) {
        if (defendant.value.nameKnown === 'YES') {
          originalDefendantDetails.push(`${defendant.value.firstName} ${defendant.value.lastName}`);
        } else {
          originalDefendantDetails.push(
            `Person unknown`
          );
        };
      };
    }
    defendantDetails = [...new Set(originalDefendantDetails)];
  }

  private async selectHaveHiredHCEO(haveYouHired: actionRecord, page: Page) {
    await this.addFieldsToMap(haveYouHired);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: haveYouHired.question, option: haveYouHired.option });
    await performAction('reTryOnCallBackError', confirmHCEOfficer.continueButton, haveYouHired.nextPage as string);
  }

  private async nameYourHCEO(nameHCEO: actionRecord, page: Page) {
    await this.addFieldsToMap(nameHCEO);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('inputText', nameHCEO.label, nameHCEO.input);
    await performAction('reTryOnCallBackError', yourHCEO.continueButton, nameHCEO.nextPage as string);
  }

  private async selectNameAndAddressForEviction(nameAndAddress: actionRecord, page: Page) {
    await this.addFieldsToMap(nameAndAddress);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    // HDPI-9502, Defendant name and address are not showing up on Welsh page
    if (nameAndAddress.defendant1NameKnown === 'YES' && defendantDetails.length) {
      const defendantField = page.locator(
        nameAndAddress.journey === enforcementApplication.writOfPossessionRadioOption
          ? '#nameAndAddressForEvictionWrit-defendants-value'
          : '#nameAndAddressForEviction-defendants-value'
      );
      const unknownDefendantField = page.locator(
        nameAndAddress.journey === enforcementApplication.writOfPossessionRadioOption
          ? '#nameAndAddressForEvictionWrit-defendants-unknown'
          : '#nameAndAddressForEviction-defendants-unknown'
      );
      for (const defendant of defendantDetails) {
        if (defendant.trim() === 'Person unknown') {
          await expect(unknownDefendantField).toContainText(nameAndAddressForEviction.personsUnknownDynamic);
        } else {
          await expect(defendantField).toContainText(defendant);
        }
      }
    }
    defendantDetails = defendantDetails.map(fullName =>
      fullName?.trim() === 'Person unknown' ? 'Name not known' : fullName
    );
    const addressField = page.locator(
      nameAndAddress.journey === enforcementApplication.writOfPossessionRadioOption
        ? '#nameAndAddressForEvictionWrit-address-value'
        : '#nameAndAddressForEviction-address-value'
    );
    await expect(addressField).toContainText(addressInfo.buildingStreet);
    await expect(addressField).toContainText(addressInfo.addressLine2);
    await expect(addressField).toContainText(addressInfo.townCity);
    await expect(addressField).toContainText(addressInfo.engOrWalPostcode);
    await performAction('clickRadioButton', { question: nameAndAddress.question, option: nameAndAddress.option });
    await performAction('reTryOnCallBackError', nameAndAddressForEviction.continueButton, nameAndAddress.nextPage as string);
  }

  private async youNeedPermissionFromAJudge(permissionFromJudgeData: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performValidation('text', { elementType: 'h2.govuk-heading-s', text: changeNameAddress.ifYouWantToProceedParagraph });
    await performValidation('text', { elementType: 'h2.govuk-heading-s', text: changeNameAddress.ifYouWantToKeepParagraph });
    // Exact match on the warning's text, so a visible "Warning" word would fail it.
    await performValidation('text', { elementType: 'strong.govuk-warning-text__text', text: changeNameAddress.ifTheNameAndAddressParagraph });
    await performAction('reTryOnCallBackError', permissionFromJudgeData.continueButton, permissionFromJudgeData.nextPage as string);
  }

  private async confirmDefendantsDOB(confirmDefendantsDateOfBirth: actionRecord, page: Page) {
    await this.addFieldsToMap(confirmDefendantsDateOfBirth);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: confirmDefendantsDateOfBirth.question, option: confirmDefendantsDateOfBirth.option });
    await performAction('reTryOnCallBackError', confirmDefendantsDOB.continueButton, confirmDefendantsDateOfBirth.nextPage as string);
  }

  private async enterDefendantsDOB(page: Page, defendantsDOB: actionRecord) {
    await this.addFieldsToMap(defendantsDOB);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('inputText', defendantsDOB.label, EnforcementCommonUtils.inputDOB(defendantsDOB.input as Array<string>));
    fieldsMap.set(defendantsDOB.label as string, await page.getByLabel(knownDefendantsDOBInformation.defendantsDOBQuestion).inputValue());
    await performAction('reTryOnCallBackError', knownDefendantsDOBInformation.continueButton, defendantsDOB.nextPage as string);
  }

  private async selectPeopleWhoWillBeEvicted(evictPeople: actionRecord, page: Page) {
    await this.addFieldsToMap(evictPeople);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: evictPeople.question, option: evictPeople.option });
    await performAction('reTryOnCallBackError', peopleWhoWillBeEvicted.continueButton, evictPeople.nextPage as string);
  }

  private async selectPeopleYouWantToEvict(peopleYouWantEvicted: actionRecord, page: Page) {
    await this.addFieldsToMap(peopleYouWantEvicted);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('check', { question: peopleYouWantEvicted.question, option: peopleYouWantEvicted.option });
    await performAction('reTryOnCallBackError', peopleYouWantToEvict.continueButton, peopleYouWantEvicted.nextPage as string);
  }

  private async selectPermissionFromJudge(page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    const [generalApplicationPage] = await Promise.all([
      page.waitForEvent('popup'),
      await performAction('clickButton', changeNameAddress.askTheJudgeParagraph)
    ]);
    await generalApplicationPage.waitForLoadState();
    await expect(generalApplicationPage).toHaveTitle(changeNameAddress.titleDynamic);
    await performValidation('text', {
      'text': changeNameAddress.mainHeader,
      'elementType': 'heading'
    });
    await generalApplicationPage.close();
  }

  private async selectEveryoneLivingAtTheProperty(riskToBailiff: actionRecord, page: Page) {
    await this.addFieldsToMap(riskToBailiff);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: riskToBailiff.question, option: riskToBailiff.option });
    await performAction('reTryOnCallBackError', livingInTheProperty.continueButton, riskToBailiff.nextPage as string);
  }

  private async selectRiskPosedByEveryoneAtProperty(riskCategory: actionRecord, page: Page) {
    await this.addFieldsToMap(riskCategory);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('check', { question: riskCategory.question, option: riskCategory.option });
    await performAction('reTryOnCallBackError', evictionRisksPosed.continueButton, riskCategory.nextPage as string);
  }

  private async provideRiskPosedByEveryoneAtProperty(provideRiskPosed: actionRecord, page: Page) {
    await this.addFieldsToMap(provideRiskPosed);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    const testInput = await EnforcementCommonUtils.generateMoreThanMaxString(page, provideRiskPosed.label as string, provideRiskPosed.input as number);
    await performAction('inputText', provideRiskPosed.label, testInput);
    fieldsMap.set(provideRiskPosed.label as string, testInput);
    await performAction('reTryOnCallBackError', !provideRiskPosed?.button ? provideRiskPosed.button = 'Continue' : provideRiskPosed.button as string, provideRiskPosed.nextPage as string);
  }

  private async selectVulnerablePeopleInTheProperty(vulnerablePeople: actionRecord, page: Page) {
    await this.addFieldsToMap(vulnerablePeople);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: vulnerablePeople.question, option: vulnerablePeople.option });
    if (vulnerablePeople.option === vulnerableAdultsChildren.yesRadioOption) {
      const testInput = await EnforcementCommonUtils.generateMoreThanMaxString(page, vulnerablePeople.label as string, vulnerablePeople.input as number);
      await performAction('clickRadioButton', { question: vulnerablePeople.confirm, option: vulnerablePeople.peopleOption });
      await performAction('inputText', vulnerablePeople.label, testInput);
      fieldsMap.set(vulnerablePeople.label as string, testInput);
    }
    await performAction('reTryOnCallBackError', enforcementApplication.continueButton, vulnerablePeople.nextPage as string);
  }

  private async provideDetailsBasedOnRadioOptionSelection(userInput: actionRecord, page: Page) {
    await this.addFieldsToMap(userInput);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: userInput.question, option: userInput.option });
    if (userInput.option === propertyAccessDetails.yesRadioOption || userInput.option === additionalInformation.yesRadioOption) {
      const testInput = await EnforcementCommonUtils.generateMoreThanMaxString(page, userInput.label as string, userInput.input as number);
      await performAction('inputText', userInput.label, testInput);
      fieldsMap.set(userInput.label as string, testInput);
    };
    await performAction('reTryOnCallBackError', !userInput?.button ? userInput.button = 'Continue' : userInput.button as string, userInput.nextPage as string);
  }

  private async provideMoneyOwed(totalMoneyOwed: actionRecord, page: Page) {
    await this.addFieldsToMap(totalMoneyOwed);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    const moneyOwedEntered = EnforcementCommonUtils.getRandomElementForAnArray(totalMoneyOwed.input as Array<string>)
    await performAction('inputText', totalMoneyOwed.label, moneyOwedEntered);
    const moneyOwedAmt = EnforcementCommonUtils.retrieveAmountFromString(moneyOwedEntered as string);
    moneyMap.set(moneyOwed.arrearsAndOtherCostsDynamic, moneyOwedAmt);
    fieldsMap.set(totalMoneyOwed.label as string, moneyOwedEntered as string);
    await performAction('reTryOnCallBackError', moneyOwed.continueButton, totalMoneyOwed.nextPage as string);
  }

  private async provideLegalCosts(legalCost: actionRecord, page: Page) {
    await this.addFieldsToMap(legalCost);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: legalCost.question, option: legalCost.option });
    if (legalCost.option === legalCosts.yesRadioOption) {
      const legalCostEntered = EnforcementCommonUtils.getRandomElementForAnArray(legalCost.input as Array<string>)
      await performAction('inputText', legalCost.label, legalCostEntered);
      const legalCostAmt = EnforcementCommonUtils.retrieveAmountFromString(legalCostEntered as string);
      moneyMap.set(legalCosts.legalCostsFeeDynamic, legalCostAmt);
      fieldsMap.set(legalCost.label as string, legalCostEntered as string);
    } else {
      moneyMap.set(legalCosts.legalCostsFeeDynamic, 0);
    }
    await performAction('reTryOnCallBackError', legalCosts.continueButton, legalCost.nextPage as string);
  }

  private async provideLandRegistryFees(landRegistry: actionRecord, page: Page) {
    await this.addFieldsToMap(landRegistry);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: landRegistry.question, option: landRegistry.option });
    if (landRegistry.option === propertyAccessDetails.yesRadioOption) {
      const langRegistryAmtEntered = EnforcementCommonUtils.getRandomElementForAnArray(landRegistry.input as Array<string>)
      await performAction('inputText', landRegistry.label, langRegistryAmtEntered);
      const landRegistryFeeAmt = EnforcementCommonUtils.retrieveAmountFromString(langRegistryAmtEntered as string);
      moneyMap.set(landRegistryFees.landRegistryFeeDynamic, landRegistryFeeAmt);
      fieldsMap.set(landRegistry.label as string, langRegistryAmtEntered as string);
    } else {
      moneyMap.set(landRegistryFees.landRegistryFeeDynamic, 0);
    }
    await performAction('reTryOnCallBackError', landRegistryFees.continueButton, landRegistry.nextPage as string);
  }

  private async validateAmountToRePayTable(header: actionRecord) {

    if (header.headerName === repayments.mainHeader) {
      const totalAmt = Array.from(moneyMap.values()).reduce((a, b) => a + b, 0);
      moneyMap.set(repayments.totalTableHeader, totalAmt);
    };
    for (const [moneyField, amount] of moneyMap) {
      await performValidation('formLabelValue', moneyField, `${EnforcementCommonUtils.convertCurrencyToString(amount)}`);
    }
  }
  private async provideAmountToRePay(amtToPay: actionRecord, page: Page) {
    await this.addFieldsToMap(amtToPay);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: amtToPay.question, option: amtToPay.option });
    if (amtToPay.option === repayments.someRadioOptions) {
      const amtToRepayEntered = EnforcementCommonUtils.getRandomElementForAnArray(amtToPay.input as Array<string>)
      await performAction('inputText', amtToPay.label, amtToRepayEntered);
      fieldsMap.set(amtToPay.label as string, amtToRepayEntered as string);
    };
    await performAction('reTryOnCallBackError', repayments.continueButton, amtToPay.nextPage as string);
  }

  private async provideHowDefendantReturnToProperty(provideEvidence: actionRecord, page: Page) {
    await this.addFieldsToMap(provideEvidence);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    const testInput = await EnforcementCommonUtils.generateMoreThanMaxString(page, provideEvidence.label as string, provideEvidence.input as number);
    await performAction('inputText', provideEvidence.label, testInput);
    fieldsMap.set(provideEvidence.label as string, testInput);
    await performAction('reTryOnCallBackError', !provideEvidence?.button ? provideEvidence.button = 'Continue' : provideEvidence.button as string, provideEvidence.nextPage as string);
  }

  private async selectLanguageUsed(languageDetails: actionRecord, page: Page) {
    await this.addFieldsToMap(languageDetails);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: languageDetails.question, option: languageDetails.option });
    await performAction('reTryOnCallBackError', languageUsed.continueButton, languageDetails.nextPage as string);
  }

  private async confirmSuspendedOrder(suspendedOrderPara: actionRecord, page: Page) {
    await this.addFieldsToMap(suspendedOrderPara);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('clickRadioButton', { question: suspendedOrderPara.question, option: suspendedOrderPara.option });
    await performAction('reTryOnCallBackError', suspendedOrder.continueButton, suspendedOrderPara.nextPage as string);
  }

  private async selectStatementOfTruth(claimantDetails: actionRecord, page: Page) {
    await this.addFieldsToMap(claimantDetails);
    await performAction('check', claimantDetails.selectCheckbox);
    await performAction('clickRadioButton', { question: claimantDetails.question, option: claimantDetails.option });
    if (claimantDetails.option === 'Claimant') {
      await performAction('check', claimantDetails.option1);
      await performAction('inputText', claimantDetails.label, !claimantDetails.input ? submitCaseApiData.submitCasePayload().claimantName : claimantDetails.input);
      await performAction('inputText', claimantDetails.label1, claimantDetails.input1);
    }
    if (claimantDetails.option === 'Claimant’s legal representative (as defined by CPR 2.3 (1))') {
      await performAction('check', claimantDetails.option1);
      await performAction('inputText', claimantDetails.label, claimantDetails.input);
      await performAction('inputText', claimantDetails.label1, claimantDetails.input1);
      await performAction('inputText', claimantDetails.label2, claimantDetails.input2);
    }
    await performAction('reTryOnCallBackError', claimantDetails.continueButton, claimantDetails.nextPage as string);
  }

  private async continueFromCYAPage(cyaPageData: actionRecord){
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performAction('reTryOnCallBackError', checkYourAnswersEnforcement.submitApplication, cyaPageData.nextPage as string);
  }

  private async selectPayClaimFee(payClaimFeeDetails: actionRecord, page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    await performValidation('text', { elementType: 'link', text: payClaimFeeDetails.link });
  }

  private async selectStatementOfTruthWrit(claimantSOT: actionRecord, page: Page) {
    await this.addFieldsToMap(claimantSOT);
    await performAction('check', claimantSOT.option1);
    await performAction('clickRadioButton', { option:claimantSOT.option } );
    if (claimantSOT.option === 'Claimant') {
      await performAction('check', claimantSOT.option1);
      await performAction('inputText', claimantSOT.label, !claimantSOT.input ? submitCaseApiData.submitCasePayload().claimantName : claimantSOT.input);
      await performAction('inputText', claimantSOT.label1, claimantSOT.input1);
      await performAction('check', claimantSOT.iBelieveCheckBox);
    }
    if (claimantSOT.option === 'Claimant’s legal representative (as defined by CPR 2.3 (1))') {
      await performAction('inputText', claimantSOT.label, claimantSOT.input);
      await performAction('inputText', claimantSOT.label1, claimantSOT.input1);
      await performAction('inputText', claimantSOT.label2, claimantSOT.input2);
      await performAction('check', claimantSOT.claimantBelieveCheckBox);
    }
    await performAction('reTryOnCallBackError', claimantSOT.continueButton, claimantSOT.nextPage as string);
  }

  private async uploadEvidenceThatDefendantsAreAtProperty(uploadEvidence: actionRecord, page: Page) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', { elementType: 'paragraph', text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}` });
    if (Array.isArray(uploadEvidence.documents)) {
      for (let fileIndex = 0; fileIndex < uploadEvidence.documents.length; fileIndex++) {
        const document = uploadEvidence.documents[fileIndex];
        const testInput = await EnforcementCommonUtils.generateMoreThanMaxString(page, document.label as string, document.description as number);
        await performActions(
          'Add Document',
          ['uploadFile', document.fileName],
          ['select', { dropdown: document.docType, index: fileIndex }, document.type],
          ['inputText', { text: document.label, index: fileIndex }, testInput]
        );
      }
    }
    await performAction('reTryOnCallBackError', evidenceUpload.continueButton, uploadEvidence.nextPage as string);

  }

  private async validatePrePopulatedData(prePopulatedData: actionRecord) {

     await test.step(`PrePopulated data validation`, async () => {
      const page = prePopulatedData?.testPage ?? 'Unknown';
      const count = Array.isArray(prePopulatedData?.inputData)
        ? prePopulatedData.inputData.length
        : prePopulatedData?.inputData ? 1 : 0;
      expect(page, `Validation of prepopulated data started for page => [${page}] and the number of elements getting validated is : [${count}]`).not.toBe('Unknown');
    });
    const items = Array.isArray(prePopulatedData.inputData)
      ? prePopulatedData.inputData
      : [prePopulatedData.inputData];

    for (const item of items) {
      switch (item.type) {
        case 'radio':
          await performValidation('validateRadioButtonValues', { question: item.inputRadioQuestion }, { expected: item.expectedAnswer });
          break;

        case 'inputText':
          await performValidation('validateInputTextValues', { textLabel: item.inputTextLabel }, { expected: item.expectedAnswer });
          break;

        case 'checkBox':
          await performValidation('validateCheckBoxSelection', { question: item.inputCheckBoxQuestion }, { expected: item.expectedAnswer });
          break;

        default:
          break;
      }
    }

  }

  private async inputErrorValidation(page: Page, validationArr: actionRecord) {

    if (Array.isArray(validationArr.inputArray)) {
      for (const item of validationArr.inputArray) {
        switch (validationArr.validationType) {
          case 'moneyFieldAndRadioOption':
            await performAction('clickRadioButton', { question: validationArr.question, option: validationArr.option });
            await performAction('inputText', validationArr.label, item.type === 'moreThanTotal' ? String((moneyMap.get(repayments.totalTableHeader) as number) + 10) : item.input);
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              // await performValidation('errorMessage', { header: !validationArr?.header ? validationArr.header = 'The event could not be created' : validationArr.header, message: item.errMessage });
              await performValidation('inputError', validationArr.label, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            await performAction('clickRadioButton', { question: validationArr.question, option: validationArr.option2 });
            break;

          case 'radioOptions':
            await performAction('clickButton', validationArr.button);
            await performValidation('inputError', !validationArr?.label ? validationArr.question : validationArr.label, item.errInlineMessage);
            await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            if ('isSOT' in validationArr) {
              await performAction('clickRadioButton', { option: validationArr.option });
            } else {
              await performAction('clickRadioButton', { question: validationArr.question, option: validationArr.option });
            }
            break;

          case 'moneyField':
            await performAction('inputText', validationArr.label, item.input);
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              //await performValidation('errorMessage', { header: !validationArr?.header ? validationArr.header = 'The event could not be created' : validationArr.header, message: item.errMessage });
              await performValidation('inputError', validationArr.label, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            break;

          case 'textField':
            await performAction('inputText', validationArr.label, await EnforcementCommonUtils.generateMoreThanMaxString(page, validationArr.label as string, item.input));
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              if (item.type === 'moreThanMax') {
                await performValidation('errorMessage', { header: validationArr.header, message: item.errMessage });
              } else {
                await performValidation('inputError', validationArr.label, item.errMessage);
                await performValidation('errorMessage', validationArr.label, item.errMessage);
              }
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            break;

          case 'checkBox':
            await performAction('clickButton', validationArr.button);
            await performValidation('inputError', !validationArr?.label ? validationArr.question : validationArr.label, item.errMessage);
            await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            await performAction('check', validationArr.checkBox);
            break;

          case 'checkBoxPageLevel':
            await performAction('clickButton', validationArr.button);
            await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            await performAction('check', validationArr.checkBox);
            break;

          case 'pageLevel':
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              await performValidation('text', {
                elementType: 'subHeader',
                text: (validationArr.header ?? 'There is a problem') as string,
              });
              await performValidation('text', { elementType: 'paragraph', text: item.errMessage });
            }).toPass({ timeout: VERY_LONG_TIMEOUT });
            break;

          case 'addDocument':
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            await performAction('clickButton', 'Add new');
            break;

          case 'dropDown':
            await performAction('clickButton', validationArr.button);
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            await performAction('select', validationArr.docType, validationArr.type);
            break;

          case 'upLoad':
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              if (item.type === 'invalid') {
                const fileInput = page.locator('input[type="file"].form-control.bottom-30');
                const filePath = path.resolve(__dirname, '../../../../data/inputFiles', item.file);
                await fileInput.last().setInputFiles(filePath);
                await performValidation('inputError', validationArr.label, item.errMessage);
              } else {
                await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
              }
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            break;

          default:
            throw new Error(`Validation type :"${validationArr.validationType}" is not valid`);
        };
      }
    }
    if (validationArr.buttonRemove) {
      await performAction('removeFile');
    }
  }

  private async addFieldsToMap(fields: actionRecord) {

    const setIfKeyExists = (key?: string, value?: string) => {
      if (key) fieldsMap.set(key, value ?? "");
    };
    setIfKeyExists(fields.question as string, fields.option as string);
    setIfKeyExists(fields.label as string, fields.input as string);
    setIfKeyExists(fields.confirm as string, fields.peopleOption as string);
  }

  private getApplicationFee(applicationType: actionData): number {
    const feeType =
      applicationType === enforcementApplication.warrantOfPossessionRadioOption
        ? enforcementApplication.typeofFee.warrantOfPossessionFee
        : enforcementApplication.typeofFee.writOfPossessionFee;
    const appFee = moneyMap.get(feeType);
    if (appFee === undefined) throw new Error(`Fee not found in moneyMap for application type: ${applicationType}`);
    return appFee;
  }

  private async payEnforcementFee(feeDetails: actionRecord, page: Page) {
    await performValidation('mainHeader', feeDetails.headerName);
    await performValidation('text', { elementType: 'paragraph', text: feeDetails.feePayText });
    await performAction('clickButton', feeDetails.payLink);
    const serviceRequestTab = page.getByRole('tab', { name: caseSummary.serviceRequestTab, exact: true });
    const summaryTab = page.getByRole('tab', { name: home.caseSummary, exact: true });
    await expect(serviceRequestTab).toBeVisible();
    const appFee = this.getApplicationFee(feeDetails.applicationType);
    const fee = EnforcementCommonUtils.convertCurrencyToString(appFee);
    const feeCell = page.locator('td.govuk-table__cell').filter({ hasText: new RegExp(`^${fee.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\.00$`) });
    const row = feeCell.locator('xpath=..');
    let rowFound = false;
    for (let attempt = 1; attempt <= 5; attempt++) {
      try {
        await expect(feeCell).toBeVisible({ timeout: SHORT_TIMEOUT });
        rowFound = true;
        console.log(`Fee row found on attempt ${attempt}`);
        break;
      } catch {
        console.log(`Fee row not found on attempt ${attempt}`);
        if (attempt < 5) {
          await summaryTab.click();
          await expect(summaryTab).toHaveAttribute('aria-selected', 'true');
          await serviceRequestTab.click();
          await expect(serviceRequestTab).toHaveAttribute('aria-selected', 'true');
        }
      }
    }

    if (!rowFound) throw new Error(`Fee row with amount ${fee}.00 not found after 5 attempts`);
    const status = row.locator('td').nth(0);
    await expect(status).toHaveText(serviceRequest.notPaidStatus);
    const reviewLink = row.getByRole('link', { name: serviceRequest.reviewLink });
    await expect(reviewLink).toBeVisible();
    await row.getByRole('link', { name: serviceRequest.payNowLink }).click();
  }

  private async selectPaymentTypePBA(paymentOptions: actionRecord, page: Page) {
    const amountLabel = paymentOptions.amountLabel;
    if (typeof amountLabel === 'string' && amountLabel !== '') {
      await performValidation('elementToBeVisible', amountLabel);
    }
    const expectedAmount = paymentOptions.expectedAmount;
    if (typeof expectedAmount === 'string' && expectedAmount !== '') {
      await expect(page.getByText(expectedAmount, { exact: true })).toBeVisible();
    }
    await performAction('clickRadioButton', { option: paymentOptions.payByOption });
    await performAction('select', paymentOptions.pbaLabel, paymentOptions.pbaValue);
    const locator = page.locator('button', { hasText: 'Confirm payment' });
    await expect(locator).toBeDisabled();
    await performAction('inputText', paymentOptions.referenceLabel, paymentOptions.referenceText);
    await page.click('body');
    await expect(locator).toBeEnabled();
    await performAction('clickButton', paymentOptions.confirmButton);
  }

  private async verifyFeeStatusInServiceTab(statusDetails: actionRecord, page: Page) {
    const appFee = this.getApplicationFee(statusDetails.applicationType);
    const fee = EnforcementCommonUtils.convertCurrencyToString(appFee);
    const feeCell = page.locator('td.govuk-table__cell').filter({ hasText: new RegExp(`^${fee.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}\\.00$`) });
    const row = feeCell.locator('xpath=..');
    const status = row.locator('td').nth(0);
    await expect(status).toHaveText(String(statusDetails.status));
  }

  private async selectPaymentByCard(paymentOptions: actionRecord, page: Page) {
    const amountLabel = paymentOptions.amountLabel;
    if (typeof amountLabel === 'string' && amountLabel !== '') {
      await performValidation('elementToBeVisible', amountLabel);
    }
    const expectedAmount = paymentOptions.expectedAmount;
    if (typeof expectedAmount === 'string' && expectedAmount !== '') {
      await expect(page.getByText(expectedAmount, { exact: true })).toBeVisible();
    }
    await performAction('clickRadioButton', { option: paymentOptions.payByOption });
    await performAction('clickButton', paymentOptions.continueButton);
  }

  private async enterPaymentDetails(payDetails: actionRecord) {
    await performActions(
      'Enter details'
      , ['inputText', enterPaymentDetails.cardNoLabel, payDetails.cardInput]
      , ['inputText', enterPaymentDetails.monthTextLabel, payDetails.monthInput]
      , ['inputText', enterPaymentDetails.yearTextLabel, payDetails.yearInput]
      , ['inputText', enterPaymentDetails.nameOnCardLabel, payDetails.nameInput]
      , ['inputText', enterPaymentDetails.cardSecurityCodeLabel, payDetails.cardSecInput]
      , ['inputText', enterPaymentDetails.addressLine1TextLabel, payDetails.address1Input]
      , ['inputText', enterPaymentDetails.addressLine2TextLabel, payDetails.address2Input]
      , ['inputText', enterPaymentDetails.townOrCityTextLabel, payDetails.townInput]
      , ['inputText', enterPaymentDetails.countryLabel, payDetails.countryInput]
      , ['inputText', enterPaymentDetails.postcodeTextLabel, payDetails.postCodeInput]
      , ['inputText', enterPaymentDetails.emailLabel, payDetails.emailInput]
    );
    await performAction('clickButton', enterPaymentDetails.continueButton);
  }
}
