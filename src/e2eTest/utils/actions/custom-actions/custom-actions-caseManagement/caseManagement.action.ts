import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';

import test, { errors, expect, Page } from '@playwright/test';
import { waitForSpinner } from '@utils/common/locator.utils';
import { IAction, actionData, actionRecord } from '@utils/interfaces';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { performAction, performValidation } from '@utils/controller-caseManagement';
import { SHORT_TIMEOUT, VERY_LONG_TIMEOUT, VERY_SHORT_TIMEOUT, actionRetries, waitForPageRedirectionTimeout } from 'playwright.config';
import { caseSummary, home } from '@data/page-data';
import { formatDateTimeNonBST, generateRandomString } from "@utils/common/string.utils";
import { performActions } from "@utils/controller";
import {
  addReviewDates,
  confirmReviewDatesAdded,
  cancelHearing,
  changeCaseState,
  confirmCaseStateChange,
  editHearing,
  enterGenappApplication,
  enterGenAppapplicationFee,
  enterGenAppConsentAndNotice,
  enterGenAppHearingDate,
  enterGenAppPreferApplicationToJudge,
  enterGenAppConfirmation,
  partyDetails,
  manageParty,
  confirmManageParties,
  manageHearing,
  selectDocument,
  confirmEditHearing,
  confirmAmend,
  confirmUpload,
  uploadADocument,
  addHearing,
  confirmHearing,
  updatePartyDetails,
  scheduleEviction,
  checkYourAnswersScheduleEviction,
  confirmScheduleEviction,
  confirmCancelHearing,
  confirmJudicialNotes,
  addJudicialNotes,
  checkFullPartyDetails,
  enterBreathingSpace,
  enterBreathingSpacecheckYourAnswers, sendAndReplyMessage,
  confirmSentMessage, sendNewMessage, confirmReplyMessage, replyToMessage, replyToMessageDetails,
  recordWarrantReturn,
  decideEnforcement,
  confirmEnforcementDecision
} from '@data/page-data-figma/page-data-caseManagement-figma';
import { caseInfo } from '../createCaseAPI.action';
import { CaseManagementCommonUtils } from './caseManagementUtils.action';
import {
  MAX_CUMULATIVE_BACKOFF,
  MAX_UPLOAD_BACKOFF,
  POST_UPLOAD_SETTLE,
  UPLOAD_GAP,
  markUploadCompleted,
  rateLimitBanner,
  waitForUploadWindow
} from '@utils/actions/element-actions/uploadFile.action';
import path from 'path';
import { compareMaps } from '@utils/common/compareMaps.util';
import {makeAnOrder} from "@data/page-data-figma/page-data-judicialOrders-figma";
import { manageHearingApiData } from "@data/api-data";
import { checkYourAnswersRecordWarrantOutcome, confirmRecordWarrantOutcome } from '@data/page-data-figma/page-data-caseManagement-figma';
import { resolveLdFlagged, whenLdFlag, LD_FLAGS } from '../launchDarkly.action';
export let addressInfo: { buildingStreet: string; addressLine2: string; townCity: string; country: string; engOrWalPostcode: string; };

export let allPartyDetails: string[] = [];

export const caseTabMap = new Map<string, string>(); 

export class CaseManagementAction implements IAction {
  async execute(page: Page, action: string, fieldName: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['navigateToSummaryPage', () => this.navigateToSummaryPage(page)],
      ['selectAnEvent', () => this.selectAnEvent(page, fieldName as actionRecord)],
      ['selectDocumentToAmend', () => this.selectDocumentToAmend(fieldName as actionRecord)],
      ['addReviewDates', () => this.addReviewDates(fieldName as actionRecord)],
      ['confirmReviewDatesAdded', () => this.confirmReviewDatesAdded(fieldName as actionRecord)],
      ['changeCaseState', () => this.changeCaseState(fieldName as actionRecord)],
      ['confirmCaseStateChange', () => this.confirmCaseStateChange(fieldName as actionRecord)],
      ['getAllPartyDetails', () => this.getAllPartyDetails(fieldName as actionRecord)],
      ['enterApplicationDetails', () => this.enterApplicationDetails(fieldName as actionRecord)],
      ['confirmIfCourtHearingInNext14Days', () => this.confirmIfCourtHearingInNext14Days(fieldName as actionRecord)],
      ['enterApplicationFeeDetails', () => this.enterApplicationFeeDetails(fieldName as actionRecord)],
      ['selectDynamicAppAndPartyDocRelatedTo', () => this.selectDynamicAppAndPartyDocRelatedTo(fieldName as actionRecord)],
      ['confirmUpload', () => this.confirmUpload(fieldName as actionRecord)],
      ['confirmAmend', () => this.confirmAmend(fieldName as actionRecord)],
      ['enterApplicationConsentAndNotice', () => this.enterApplicationConsentAndNotice(fieldName as actionRecord)],
      ['uploadRelativeEvidence', () => this.uploadRelativeEvidence(fieldName as actionRecord)],
      ['uploadADocument', () => this.uploadADocument(page, fieldName as actionRecord)],
      ['verifyReferToJudge', () => this.verifyReferToJudge(fieldName as actionRecord)],
      ['editHearing', () => this.editHearing(page, fieldName as actionRecord)],
      ['confirmHearingEdited', () => this.confirmHearingEdited(fieldName as actionRecord)],
      ['getAddressInfo', () => this.getAddressInfo(fieldName as actionRecord)],
      ['verifyGenAppConfirm', () => this.verifyGenAppConfirm(fieldName as actionRecord)],
      ['updatePartyDetails', () => this.updatePartyDetails(page, fieldName as actionRecord)],
      ['selectParty', () => this.selectParty(fieldName as actionRecord)],
      ['confirmPartyDetailsUpdated', () => this.confirmPartyDetailsUpdated(fieldName as actionRecord)],
      ['selectManageParty', () => this.selectManageParty(fieldName as actionRecord)],
      ['addNewPartyAddress', () => this.addNewPartyAddress(page, fieldName as actionRecord)],
      ['addNewParty', () => this.addNewParty(fieldName as actionRecord)],
      ['confirmAddParty', () => this.confirmAddParty(fieldName as actionRecord)],
      ['validateDefendantDetails', () => this.validateDefendantDetails(page, fieldName as actionRecord)],
      ['validateClaimantDetails', () => this.validateClaimantDetails(page, fieldName as actionRecord)],
      ['selectManageHearing', () => this.selectManageHearing(page, fieldName as actionRecord)],
      ['addAHearing', () => this.addAHearing(fieldName as actionRecord)],
      ['confirmAddHearing', () => this.confirmAddHearing(fieldName as actionRecord)],
      ['cancelHearing', () => this.cancelHearing(page, fieldName as actionRecord)],
      ['confirmHearingCancelled', () => this.confirmHearingCancelled(fieldName as actionRecord)],
      ['validateCaseNotesDetails', () => this.validateCaseNotesDetails(page, fieldName as actionRecord)],
      ['addJudicialNotes', () => this.addJudicialNotes(fieldName as actionRecord)],
      ['confirmAddJudicialNotes', () => this.confirmAddJudicialNotes(fieldName as actionRecord)],
      ['validateEvictionDetails', () => this.validateEvictionDetails(page, fieldName as actionRecord)],
      ['validateScheduleEvictionOnLoad', () => this.validateScheduleEvictionOnLoad(fieldName as actionRecord)],
      ['scheduleEviction', () => this.scheduleEviction(fieldName as actionRecord)],
      ['validateScheduleEvictionCheckYourAnswers', () => this.validateScheduleEvictionCheckYourAnswers(fieldName as actionRecord)],
      ['changeScheduleEviction', () => this.changeScheduleEviction(fieldName as actionRecord)],
      ['previousScheduleEviction', () => this.previousScheduleEviction(fieldName as actionRecord)],
      ['cancelScheduleEviction', () => this.cancelScheduleEviction()],
      ['confirmScheduleEviction', () => this.confirmScheduleEviction(fieldName as actionRecord)],
      ['validateJudgeNotesTab',() => this.validateJudgeNotesTab(page, fieldName as actionRecord)],
      ['validateFullPartyDetails', () => this.validateFullPartyDetails(page, fieldName as actionRecord)],
      ['confirmRemoveParty', () => this.confirmRemoveParty(fieldName as actionRecord)],
      ['verifySavedDraftOrderDetails', () => this.verifySavedDraftOrderDetails(page, fieldName as actionRecord)],
      ['makeAnOrderDetailsProvided', () => this.makeAnOrderDetailsProvided(fieldName as actionRecord)],
      ['verifyPreviewSectionNumberedList',() => this.verifyPreviewSectionNumberedList(page)],
      ['inputErrorValidation', () => this.inputErrorValidation(page, fieldName as actionRecord)],
      ['validateEnterBreathingSpacePage', () => this.validateEnterBreathingSpacePage()],
      ['selectBreathingSpaceType', () => this.selectBreathingSpaceType(fieldName as actionRecord)],
      ['fillExpectedEndDateWithFutureDate', () => this.fillExpectedEndDateWithFutureDate()],
      ['fillBreathingSpaceStartDateWithToday', () => this.fillBreathingSpaceStartDateWithToday()],
      ['completeBreathingSpaceFormHappyPath', () => this.completeBreathingSpaceFormHappyPath(fieldName as any)],
      ['enterBreathingSpaceDetailsAndCancel', () => this.enterBreathingSpaceDetailsAndCancel(fieldName as any)],
      ['reopenBreathingSpaceEvent', () => this.reopenBreathingSpaceEvent()],
      ['validateReferenceNumberLengthError', () => this.validateReferenceNumberLengthError()],
      ['validateFutureStartDateError', () => this.validateFutureStartDateError()],
      ['validateCheckYourAnswersPage', () => this.validateCheckYourAnswersPage(fieldName as any)],
      ['changeReferenceNumberAndValidate', () => this.changeReferenceNumberAndValidate(fieldName as any)],
      ['submitCheckYourAnswers', () => this.submitCheckYourAnswers()],
      ['clickPreviousAndValidateAnswersRetained', () => this.clickPreviousAndValidateAnswersRetained()],
      ['cancelCheckYourAnswersAndValidate', () => this.cancelCheckYourAnswersAndValidate(fieldName as any)],
      ['recordWarrantReturn', () => this.recordWarrantReturn(page, fieldName as actionRecord)],
      ['validateEvictionDetails', () => this.validateEvictionDetails(page, fieldName as actionRecord)],
      ['sendOrReplyMessage', ()=> this.sendOrReplyMessage(fieldName as actionRecord)],
      ['sendNewMessage', ()=> this.sendNewMessage(fieldName as actionRecord)],
      ['confirmSentMessage',()=> this.confirmSentMessage()],
      ['verifyOpenMessageDetails', ()=> this.verifyOpenMessageDetails(page, fieldName as actionRecord)],
      ['selectReplyToMessage', () => this.selectReplyToMessage(page, fieldName as actionRecord)],
      ['replyToMessageWithDetails', ()=> this.replyToMessageWithDetails(fieldName as actionRecord)],
      ['confirmReplyMessage', () => this.confirmReplyMessage()],
      ['decideEnforcementDecision', () => this.decideEnforcementDecision(fieldName as any)],
      ['confirmEnforcementDecision', () => this.confirmEnforcementDecision(page, fieldName as any)],
      ['changeRecordWarrantOutcome', () => this.changeRecordWarrantOutcome(fieldName as actionRecord)],
      ['previousRecordWarrantOutcome', () => this.previousRecordWarrantOutcome(fieldName as actionRecord)],
      ['cancelRecordWarrantOutcome', () => this.cancelRecordWarrantOutcome()],
      ['confirmRecordWarrantOutcome', () => this.confirmRecordWarrantOutcome(fieldName as actionRecord)],
    ]);


    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) {
      throw new Error(`No action found for '${action}'`);
    }
    await actionToPerform();
    
  }

  private async validateCheckYourAnswersPage(data: {
    referenceNumber: string;
    startDateDisplay: string;
    typeDisplayText: string;
    expectedEndDateDisplay: string;
  }) {
    const finalStartDate = this.formatDisplayDate(CaseManagementAction.enteredStartDate);
    const finalEndDate = this.formatDisplayDate(CaseManagementAction.enteredExpectedEndDate);
    enterBreathingSpacecheckYourAnswers.happyPathConfig.startDateDisplay = finalStartDate;
    enterBreathingSpacecheckYourAnswers.happyPathConfig.expectedEndDateDisplay = finalEndDate;
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.subHeader });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.checkInfoText });
    await performValidation('text', { elementType: 'paragraph', text: data.referenceNumber });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.answerLabels.referenceNumber });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.answerLabels.startDate });

    await performValidation('text', {
      elementType: 'paragraph',
      text: finalStartDate,
    });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.answerLabels.expectedEndDate });
    await performValidation('text', {
      elementType: 'paragraph',
      text: finalEndDate,
    });
    await performValidation('text', { elementType: 'paragraph', text: enterBreathingSpacecheckYourAnswers.answerLabels.type });
    console.log('typeDisplayText:', data.typeDisplayText);
    await performValidation('text', { elementType: 'inlineText', text: data.typeDisplayText });
  }

  private async completeBreathingSpaceFormHappyPath(data: { targetType: string; referenceNumber: string }) {
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await performAction('fillBreathingSpaceStartDateWithToday');
    await performAction('selectBreathingSpaceType', { type: data.targetType });
    await performAction('fillExpectedEndDateWithFutureDate');
    await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, data.referenceNumber);
    enterBreathingSpacecheckYourAnswers.happyPathConfig.startDateDisplay = this.formatDisplayDate(CaseManagementAction.enteredStartDate);
    enterBreathingSpacecheckYourAnswers.happyPathConfig.expectedEndDateDisplay = this.formatDisplayDate(CaseManagementAction.enteredExpectedEndDate);
    await performAction('clickButton', enterBreathingSpace.continueButton);
  }

  public async changeReferenceNumberAndValidate(data: { updatedReferenceNumber: string }) {
    await performAction('clickButton', enterBreathingSpacecheckYourAnswers.changeLink);
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.referenceNumberTextLabel });
    await performValidation(
      'validateInputTextValues',
      { textLabel: enterBreathingSpace.referenceNumberTextLabel },
      { expected: enterBreathingSpacecheckYourAnswers.happyPathConfig.referenceNumber }
    );
    await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, data.updatedReferenceNumber);
    enterBreathingSpacecheckYourAnswers.happyPathConfig.referenceNumber = data.updatedReferenceNumber;
    const finalStartDate = this.formatDisplayDate(CaseManagementAction.enteredStartDate);
    const finalEndDate = this.formatDisplayDate(CaseManagementAction.enteredExpectedEndDate);

    enterBreathingSpacecheckYourAnswers.happyPathConfig.startDateDisplay = finalStartDate;
    enterBreathingSpacecheckYourAnswers.happyPathConfig.expectedEndDateDisplay = finalEndDate;
    const storeInstance = CYAStore.getInstance();
    storeInstance.clearStore();
    storeInstance.captureAnswer('inputText', enterBreathingSpacecheckYourAnswers.answerLabels.referenceNumber, data.updatedReferenceNumber);
    storeInstance.captureAnswer('inputDate', enterBreathingSpacecheckYourAnswers.answerLabels.startDate, CaseManagementAction.enteredStartDate);
    storeInstance.captureAnswer('inputDate', enterBreathingSpacecheckYourAnswers.answerLabels.expectedEndDate, CaseManagementAction.enteredExpectedEndDate);
    storeInstance.captureAnswer('select', enterBreathingSpacecheckYourAnswers.answerLabels.type, enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText);
    await performAction('clickButton', enterBreathingSpace.continueButton);
    await this.validateCheckYourAnswersPage({
      referenceNumber: data.updatedReferenceNumber,
      typeDisplayText: enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText,
      startDateDisplay: finalStartDate,
      expectedEndDateDisplay: finalEndDate
    });
  }
  public async submitCheckYourAnswers() {
    await performAction('clickButton', enterBreathingSpacecheckYourAnswers.submitButton);
    await performValidation('text', {
      elementType: 'inlineText',
      text: enterBreathingSpacecheckYourAnswers.confirmationHeader
    });
  }
  private async clickPreviousAndValidateAnswersRetained() {
    await performAction('clickButton', enterBreathingSpacecheckYourAnswers.previousButton);
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await performValidation('validateInputTextValues',
      { textLabel: enterBreathingSpace.referenceNumberTextLabel },
      { expected: enterBreathingSpacecheckYourAnswers.happyPathConfig.referenceNumber }
    );
    const updatedRef = enterBreathingSpacecheckYourAnswers.changeConfig.updatedReferenceNumber;
    await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, updatedRef);
    const storeInstance = CYAStore.getInstance();
    storeInstance.clearStore();
    storeInstance.captureAnswer('inputText', enterBreathingSpacecheckYourAnswers.answerLabels.referenceNumber, updatedRef);
    storeInstance.captureAnswer('inputDate', enterBreathingSpacecheckYourAnswers.answerLabels.startDate, CaseManagementAction.enteredStartDate);
    storeInstance.captureAnswer('inputDate', enterBreathingSpacecheckYourAnswers.answerLabels.expectedEndDate, CaseManagementAction.enteredExpectedEndDate);
    storeInstance.captureAnswer('select', enterBreathingSpacecheckYourAnswers.answerLabels.type, enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText);
    await performAction('clickButton', enterBreathingSpace.continueButton);
    const finalStartDate = this.formatDisplayDate(CaseManagementAction.enteredStartDate);
    const finalEndDate = this.formatDisplayDate(CaseManagementAction.enteredExpectedEndDate);
    await this.validateCheckYourAnswersPage({
      referenceNumber: updatedRef,
      typeDisplayText: enterBreathingSpacecheckYourAnswers.happyPathConfig.typeDisplayText,
      startDateDisplay: finalStartDate,
      expectedEndDateDisplay: finalEndDate
    });
  }

private async cancelCheckYourAnswersAndValidate(data: { referenceNumber: string }) {
  await performAction('clickButton', enterBreathingSpacecheckYourAnswers.cancelLink);
  await performValidation('mainHeader', enterBreathingSpace.cancelReturnHiddenHeader);
  await performValidation('elementNotToBeVisible', { elementType: 'text', text: data.referenceNumber });
}
private async validateReferenceNumberLengthError() {
    await performAction('inputErrorValidation', {
      validationType: enterBreathingSpace.errorValidationType.one,
      inputArray: enterBreathingSpace.errorValidationField.errorTextField,
      label: enterBreathingSpace.referenceNumberTextLabel,
      question: enterBreathingSpace.referenceNumberTextLabel,
      header: enterBreathingSpace.eventCouldNotBeCreatedErrorMessageHeader,
      button: enterBreathingSpace.continueButton,
    });
  }
  private async validateFutureStartDateError() {
    await performAction('inputErrorValidation', {
        validationType: enterBreathingSpace.errorValidationType.five,
        inputArray: enterBreathingSpace.errorValidationField.errorDateField,
        label1: enterBreathingSpace.dayTextLabel,
        label2: enterBreathingSpace.monthTextLabel,
        label3: enterBreathingSpace.yearTextLabel,
        question: enterBreathingSpace.whenDidBreathingSpaceStartQuestion,
        header: enterBreathingSpace.eventCouldNotBeCreatedErrorMessageHeader,
        header1: enterBreathingSpace.eventCouldNotBeCreatedErrorMessageHeader,
        button: enterBreathingSpace.continueButton,
    });
  }
  private async enterBreathingSpaceDetailsAndCancel(data: {
    referenceNumber: string;
    startDate: string;
    targetType: string;
  }) {
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
    await performAction('inputText', enterBreathingSpace.referenceNumberTextLabel, data.referenceNumber);
    await performAction('inputDate', enterBreathingSpace.whenDidBreathingSpaceStartQuestion, data.startDate);
    await performAction('selectBreathingSpaceType', { type: data.targetType });
    await performAction('clickButton', enterBreathingSpace.cancelLink);
  }

  private async reopenBreathingSpaceEvent() {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.enterBreathingSpaceEvent,
      nextPage: enterBreathingSpace.mainHeader
    });
    await performValidation('mainHeader', enterBreathingSpace.mainHeader);
  }
  private static enteredStartDate = '';
  private static enteredExpectedEndDate = '';
  private async fillBreathingSpaceStartDateWithToday(): Promise<void> {
    const today = CaseManagementCommonUtils.getRandomDate('today');
    CaseManagementAction.enteredStartDate = String(today);
    await performAction('inputDate', enterBreathingSpace.whenDidBreathingSpaceStartQuestion, today);
  }
  private async validateEnterBreathingSpacePage(): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.referenceNumberTextLabel });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.whenDidBreathingSpaceStartQuestion });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.youShouldEnterStartDateHintText });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.whichTypeOfBreathingSpace });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.standardBreathingSpaceHintText });
    await performValidation('elementToBeVisible', enterBreathingSpace.mentalHealthRadioOption);
    await performValidation('elementToBeVisible', enterBreathingSpace.standardBreathingSpaceRadioOption);
    await performValidation('elementNotToBeVisible', enterBreathingSpace.previousButton);
  }
  private async selectBreathingSpaceType(details: any): Promise<void> {
    const { type } = details;
    const question = enterBreathingSpace.whichTypeOfBreathingSpace;
    if (type === 'mentalHealthCrisisMoratorium') {
      await performAction('clickRadioButton', { question, option: enterBreathingSpace.mentalHealthRadioOption });
    } else {
      await performAction('clickRadioButton', { question, option: enterBreathingSpace.standardBreathingSpaceRadioOption });
    }
  }
  private async fillExpectedEndDateWithFutureDate(): Promise<void> {
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel });
    await performValidation('text', { elementType: 'inlineText', text: enterBreathingSpace.whenIsExpectedEndDateHiddenHintText });

    const futureDate = CaseManagementCommonUtils.getRandomDate(enterBreathingSpace.dateTypeHiddenUserInput);
     CaseManagementAction.enteredExpectedEndDate = String(futureDate);
    await performAction(
      'inputDate',
      enterBreathingSpace.whenIsExpectedEndDateHiddenTextLabel,
      futureDate
    );
  }

private static readonly months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
private formatDisplayDate(entered: string): string {
  const [d, m, y] = entered.split(/[\/\-\s]/).map(Number);
  return `${d} ${CaseManagementAction.months[m - 1]} ${y}`;
}
  private async navigateToSummaryPage(page: Page) {
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
    await expect(async () => {
      await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`, { waitUntil: 'domcontentloaded' });
    }).toPass({
      timeout: VERY_LONG_TIMEOUT,
    });
    await page.waitForLoadState();
    await waitForSpinner(page);
    await performValidation('mainHeader', home.caseSummary);
  }

  private async selectAnEvent(page: Page, event: actionRecord) {
    await performAction('select', caseSummary.nextStepEventList, event.eventType);

    const summaryHeading = page.locator('h1', { hasText: home.caseSummary });
    for (let attempt = 1; attempt <= actionRetries; attempt++) {
      await performAction('clickButton', caseSummary.go);
      const left = await summaryHeading
        .first()
        .waitFor({ state: 'detached', timeout: waitForPageRedirectionTimeout })
        .then(() => true)
        .catch(() => false);
      if (left) {
        return;
      }
    }
  }

  private async selectDocumentToAmend(selectDoc: actionRecord) {
    await this.validateCaseDetails(selectDoc.submitPayload);
    await performAction('select', selectDoc.question, selectDoc.option);
    await performAction('clickRadioButton', { question: selectDoc.question1, option: selectDoc.option1 });
    await performAction('reTryOnCallBackError', selectDocument.continueButton, selectDoc.nextPage as string);
  }

  private async changeCaseState(caseState: actionRecord) {
    await this.validateCaseDetails(caseState.submitPayload);
    await performAction('select', caseState.question, caseState.option);
    await performAction('reTryOnCallBackError', changeCaseState.continueButton, caseState.nextPage as string);
  }

  private async confirmCaseStateChange(confirmCaseState: actionRecord): Promise<void> {
    await this.validateCaseDetails(confirmCaseState.submitPayload);
    await this.confirmationPageValidation(confirmCaseState.submitPayload, confirmCaseStateChange.caseStateValidation);
    await performValidation('mainHeader', confirmCaseStateChange.mainHeader);
    await performAction('clickButton', confirmCaseStateChange.closeAndReturnToCaseOverviewButton);
  }

  private async addReviewDates(reviewDateData: actionRecord) {
    await this.validateCaseDetails(reviewDateData.submitPayload);
    await performAction('inputDate', reviewDateData.reviewDateLabel as string, reviewDateData.date);
    await performAction('clickRadioButton', { question: reviewDateData.question, option: reviewDateData.option });
    await performAction('inputText', reviewDateData.label, reviewDateData.userInput);
    await performAction('reTryOnCallBackError', addReviewDates.continueButton, reviewDateData.nextPage as string);
  }

  private async confirmReviewDatesAdded(confirmDates: actionRecord): Promise<void> {
    await this.validateCaseDetails(confirmDates.submitPayload);
    await this.confirmationPageValidation(confirmDates.submitPayload, confirmReviewDatesAdded.reviewDatesAdded);
    await performValidation('mainHeader', confirmReviewDatesAdded.mainHeader);
    await performAction('clickButton', confirmReviewDatesAdded.closeAndReturnToCaseOverviewButton);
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

  private async enterApplicationDetails(appDetails: actionRecord) {
    await this.validateCaseDetails(appDetails.submitPayload);
    await performAction('clickRadioButton', { question: appDetails.question1, option: appDetails.option1 });
    await performAction('inputDate', appDetails.label1 as string, appDetails.date);
    await performAction('clickRadioButton', { question: appDetails.question2, option: appDetails.option2 });
    if (appDetails.option2 === 'Something else') {
      performAction('inputText', appDetails.label, CaseManagementCommonUtils.generateRandomString(appDetails.input as number))
    }
    await performAction('reTryOnCallBackError', enterGenappApplication.continueButton, appDetails.nextPage as string);
  }

  private async confirmIfCourtHearingInNext14Days(courtHearing: actionRecord) {
    await this.validateCaseDetails(courtHearing.submitPayload);
    await performAction('clickRadioButton', {
      question: courtHearing.question,
      option: courtHearing.option,
    });
    await performAction('reTryOnCallBackError', enterGenAppHearingDate.continueButton, courtHearing.nextPage as string);
  }

  private async enterApplicationFeeDetails(fee: actionRecord) {
    await this.validateCaseDetails(fee.submitPayload);
    await performAction('clickRadioButton', {
      question: fee.question1,
      option: fee.option1,
    });
    if (fee.option1 === 'Yes') {
      await performAction('inputText', fee.label1, CaseManagementCommonUtils.getRandomNumberAsString(1, 500));
    }
    await performAction('clickRadioButton', {
      question: fee.question2,
      option: fee.option2,
    });

    if (fee.option2 === 'Yes') {
      await performAction('inputText', fee.label2, CaseManagementCommonUtils.generateRandomString(fee.input as number));
    }
    if (fee.option1 === 'No') {
      await performValidation('text', {
        elementType: 'paragraph',
        text: enterGenAppapplicationFee.yourMustRequestPaymentHiddenParagraph
      });
      await performAction('clickButton', enterGenAppapplicationFee.continueButton);
      await performValidation('errorMessage', {
        header: enterGenAppapplicationFee.eventCouldNotBeCreatedErrorMessageHeader,
        message: enterGenAppapplicationFee.yourMustRequestPaymentHiddenParagraph
      });

    } else {
      await performAction('reTryOnCallBackError', enterGenAppHearingDate.continueButton, fee.nextPage as string);
    }
  }

  private async enterApplicationConsentAndNotice(confirmApplicationConsent: actionRecord) {
    await this.validateCaseDetails(confirmApplicationConsent.submitPayload);
    await performAction('clickRadioButton', {
      question: confirmApplicationConsent.question1,
      option: confirmApplicationConsent.option1,
    });
    if (confirmApplicationConsent.option1 === 'No') {
      await performAction('clickRadioButton', {
        question: confirmApplicationConsent.question2,
        option: confirmApplicationConsent.option2,
      });
    }
    await performAction('reTryOnCallBackError', enterGenAppConsentAndNotice.continueButton, confirmApplicationConsent.nextPage as string);
  }

  private async uploadADocument(page: Page, upload: actionRecord): Promise<void> {
    await this.validateCaseDetails(upload.submitPayload);
    const fileInput = page.locator('input[type="file"].form-control.bottom-30');
    const filePath = path.resolve(__dirname, '../../../../data/inputFiles', upload.file as string);
    // Shares uploadFile's timestamp: same XUI session.
    await waitForUploadWindow(page);
    let timeout = UPLOAD_GAP;
    // Nothing dismisses these banners, so only a NEW one means this upload was throttled.
    const bannersBefore = await rateLimitBanner(page).count();
    await fileInput.last().setInputFiles(filePath);
    await performValidation('waitUntilElementDisappears', 'Uploading...');
    const rateLimit = rateLimitBanner(page);
    let backoffSpent = 0;
    while (backoffSpent < MAX_CUMULATIVE_BACKOFF) {
      await page.waitForTimeout(VERY_SHORT_TIMEOUT);
      if ((await rateLimit.count()) <= bannersBefore) {
        break;
      }
      timeout = Math.min(timeout * 2, MAX_UPLOAD_BACKOFF, MAX_CUMULATIVE_BACKOFF - backoffSpent);
      backoffSpent += timeout;
      await page.waitForTimeout(timeout);
      await fileInput.last().setInputFiles(filePath);
      await performValidation('waitUntilElementDisappears', 'Uploading...');
    }
    await expect(rateLimit, 'upload was still rate limited after retrying with backoff')
      .toHaveCount(bannersBefore);
    // CCD keeps committing the row after "Uploading..." goes.
    await page.waitForTimeout(POST_UPLOAD_SETTLE);
    markUploadCompleted();
  }

  private async uploadRelativeEvidence(uploadEvidence: actionRecord): Promise<void> {
    await this.validateCaseDetails(uploadEvidence.submitPayload);
    if (uploadEvidence.files) {
      await performAction('uploadFile', { files: uploadEvidence.files, label: uploadEvidence.label });
    }
    await performAction('reTryOnCallBackError', enterGenAppPreferApplicationToJudge.continueButton, uploadEvidence.nextPage as string);
  }

  private async verifyReferToJudge(referToJudgeData: actionRecord) {
    await performValidation('mainHeader', enterGenAppPreferApplicationToJudge.mainHeader);
    await this.validateCaseDetails(referToJudgeData.submitPayload);
    await performAction('reTryOnCallBackError', enterGenAppPreferApplicationToJudge.continueButton, referToJudgeData.nextPage as string);
  }

  private async verifyGenAppConfirm(confirmGenApp: actionRecord): Promise<void> {

    await this.validateCaseDetails(confirmGenApp.submitPayload);
    await this.confirmationPageValidation(confirmGenApp.submitPayload, enterGenAppConfirmation.applicationEnteredText)
    await performValidation('mainHeader', enterGenAppConfirmation.mainHeader);
    await performAction('clickButton', enterGenAppConfirmation.closeAndReturnToCaseOverviewButton);
  }

  private async selectManageHearing(page: Page, manageHearingOption: actionRecord) {
    await this.validateCaseDetails(manageHearingOption.submitPayload);
    await performAction('clickRadioButton', {
      question: manageHearingOption.question,
      option: manageHearingOption.option,
    });
    if (manageHearingOption.option === manageHearing.editAHearingRadioOption
      || manageHearingOption.option === manageHearing.cancelAHearingRadioOption) {
      const hearingPicker = page.getByRole('combobox', { name: 'Which hearing do you want to manage?' });
      // The flag-off journey has no picker. Allow the flag-on field time to render after the radio changes.
      const pickerVisible = await hearingPicker.waitFor({ state: 'visible', timeout: SHORT_TIMEOUT })
        .then(() => true, error => {
          if (error instanceof errors.TimeoutError) return false;
          throw error;
        });
      if (pickerVisible) {
        const seededHearing = hearingPicker.getByRole('option', { name: /^Application hearing — / });
        await hearingPicker.selectOption(await seededHearing.evaluate((option: HTMLOptionElement) => option.value));
      }
    }
    await performAction('reTryOnCallBackError', manageHearing.continueButton, manageHearingOption.nextPage as string);
  }

  private async editHearing(page: Page, editHearingData: actionRecord) {
    await this.validateCaseDetails(editHearingData.submitPayload);
    await performAction('clickRadioButton', {
      question: editHearingData.typeOfHearingQuestion,
      option: editHearingData.option
    });

    await performAction('select', editHearingData.hearingNoticeLabel, editHearingData.dropDownInput);
    await performAction('inputDate', editHearingData.whenHearingQuestion as string, editHearingData.date);
    await performAction('inputText', editHearingData.daysLabel, CaseManagementCommonUtils.getRandomNumberAsString(1, 10));
    await performAction('inputText', {
      textLabel: editHearingData.hourLabel,
      index: 1
      // From 1: min is inclusive, and a zero-hours duration is not rendered on CYA.
    }, CaseManagementCommonUtils.getRandomNumberAsString(1, 10));
    await performAction('inputText', {
      textLabel: editHearingData.minutesLabel,
      index: 1
    }, CaseManagementCommonUtils.getRandomNumberAsString(1, 59));
    await performAction('inputText', editHearingData.hearingNotesLabel, CaseManagementCommonUtils.generateRandomString(editHearingData.hearingNotesInput as number));
    await performAction('clickRadioButton', {
      question: editHearingData.hearingNotesQuestion,
      option: editHearingData.option2
    });
    if (editHearingData.option2 === 'Yes') {
      await performAction('clickRadioButton', {
        question: editHearingData.hearingWithoutNoticeQuestion,
        option: editHearingData.option3
      });
    }
    if (editHearingData.option2 === 'Yes' && editHearingData.option3 === 'Yes') {
      await performAction('clickRadioButton', {
        question: editHearingData.whoShouldReceiveNoticeQuestion,
        option: editHearingData.option4,
      });
    }
    await performAction('inputText', editHearingData.additionalInformationLabel, CaseManagementCommonUtils.generateRandomString(editHearingData.input as number));
    // The amendment reason is asked for only when the case management release 2 flag is on.
    const amendmentReason = page.getByRole('combobox', { name: editHearing.amendmentReason.dropdownLabel });
    if (await amendmentReason.isVisible()) {
      await amendmentReason.selectOption({ label: editHearing.amendmentReason.option });
      await expect(amendmentReason.locator('option:checked')).toHaveText(editHearing.amendmentReason.option);
    }
    await performAction('reTryOnCallBackError', editHearing.continueButton, editHearingData.nextPage as string);

  }

  private async confirmHearingEdited(confirmEdit: actionRecord): Promise<void> {
    let submitPayLoad = confirmEdit.submitPayload as Record<string, any>;

    await this.validateCaseDetails(submitPayLoad);
    await this.confirmationPageValidation(submitPayLoad, confirmEditHearing.hearingEditedText);
    await performValidation('mainHeader', confirmEditHearing.mainHeader);
    await performAction('clickButton', confirmEditHearing.closeAndReturnToCaseOverviewButton);
  }

  private async cancelHearing(page: Page, cancelHearingData: actionRecord) {
    const hearingInfo = manageHearingApiData.AddHearingPayload;
    const formattedHearingDate = formatDateTimeNonBST(hearingInfo.hearing_Date)
      .replace(':00:00AM', ':00am')
      .replace(':00:00PM', ':00pm');
    await this.validateCaseDetails(cancelHearingData.submitPayload);
    const validations = [
      {
        heading: cancelHearing.hearingLocationHeader,
        value: `${hearingInfo.hearingLocation}`,
      },
      {
        heading: cancelHearing.hearingTypeHeader,
        value: 'Application hearing',
      },
      {
        heading: cancelHearing.hearingDateHeader,
        value: formattedHearingDate,
      },
      {
        heading: cancelHearing.hearingDurationHeader,
        value: `${hearingInfo.hearing_DurationDays} days ${hearingInfo.hearing_DurationHours} hour ${hearingInfo.hearing_DurationMinutes} minutes`,
      },
      {
        heading: cancelHearing.hearingNotesHeader,
        value: hearingInfo.hearing_Notes,
      },
    ];

    for (const validation of validations) {
      await performValidation('text', {
        elementType: 'subHeader',
        text: validation.heading,
      });

      await performValidation('text', {
        elementType: 'paragraph',
        text: validation.value,
      });
    }
    const { textLabel, hint, dropdownLabel, option } = cancelHearing.cancellationReason;
    const dropdown = page.getByRole('combobox', { name: dropdownLabel });
    const textbox = page.getByRole('textbox', { name: textLabel });
    await expect(dropdown.or(textbox)).toHaveCount(1);
    if (await dropdown.isVisible()) {
      await dropdown.selectOption({ label: option });
      await expect(dropdown.locator('option:checked')).toHaveText(option);
    } else {
      await expect(page.getByText(hint, { exact: true })).toBeVisible();
      await performAction('inputText', textLabel, CaseManagementCommonUtils.generateRandomString(cancelHearingData.input as number));
    }
    await performAction('reTryOnCallBackError', cancelHearing.continueButton, cancelHearingData.nextPage as string);
  }

  private async confirmHearingCancelled(confirmCancel: actionRecord) {
    let submitPayLoad = confirmCancel.submitPayload as Record<string, any>;
    await this.validateCaseDetails(submitPayLoad);
    await this.confirmationPageValidation(submitPayLoad, confirmCancelHearing.hearingCancelledText)
    await performValidation('mainHeader', confirmCancelHearing.mainHeader);
    await performAction('clickButton', confirmCancelHearing.closeAndReturnToCaseOverviewButton);
  }

  private async selectDynamicAppAndPartyDocRelatedTo(selectApp: actionRecord) {
    await this.validateCaseDetails(selectApp.submitPayload)
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performAction('clickRadioButton', {
      question: selectApp.question,
      option: selectApp.option,
    });
    if (selectApp.option === 'Not related to an application or counterclaim') {
      await performAction('select', selectApp.dropQn, selectApp.selectOption);
    }
    if (selectApp.date) {
      await performAction('inputDate', selectApp.label as string, selectApp.date as string);
    }

    await performAction('clickRadioButton', { question: selectApp.question1, option: selectApp.option1 });
    await performAction('reTryOnCallBackError', uploadADocument.continueButton, selectApp.nextPage as string);
  }

  private async confirmUpload(confirm: actionRecord): Promise<void> {
    let submitPayLoad = confirm.submitPayload as Record<string, any>;
    let formattedDate;
    await this.validateCaseDetails(submitPayLoad);
    const baseName = String(confirm.fileName).replace(/\.pdf$/i, '');
    const gaNumber = String(confirm.app).match(/\b(GA|CC)\d+\b/i)?.[0] ?? '';
    if (confirm.fileDate) {
      const [day, month, year] = String(confirm.fileDate).split('/');
      formattedDate = `${day.padStart(2, '0')}${month.padStart(2, '0')}${year}`;
    } else {
      formattedDate = '';
    }
    const role = String(confirm.party).split(' - ')[1] ?? '';

    const uploadedFileName = `${baseName} ${formattedDate} ${gaNumber} - ${role}`;
    await this.confirmationPageValidation(submitPayLoad, `‘${uploadedFileName}’ uploaded`)
    await performValidation('mainHeader', confirmUpload.mainHeader);
    await performAction('clickButton', confirmUpload.closeAndReturnToCaseOverviewButton);
  }

  private async addAHearing(addAHearing: actionRecord) {

    await this.validateCaseDetails(addAHearing.submitPayload);
    await performAction('clickRadioButton', {
      question: addAHearing.hearingQuestion,
      option: addAHearing.option,
    });
    await performAction('select', addAHearing.wordingQuestion, addAHearing.option1);
    await performAction('inputDate', addAHearing.whenIsHearingLabel as string, addAHearing.date);
    await performAction('inputText', { textLabel: addAHearing.daysLabel }, CaseManagementCommonUtils.getRandomNumberAsString(1, 10));
    await performAction('inputText', { textLabel: addAHearing.hoursLabel }, CaseManagementCommonUtils.getRandomNumberAsString(1, 5));
    await performAction('inputText', { textLabel: addAHearing.minsLabel }, CaseManagementCommonUtils.getRandomNumberAsString(1, 60));
    await performAction('inputText', addAHearing.hearingNotesLabel, CaseManagementCommonUtils.generateRandomString(addAHearing.hearingNotesInput as number));
    await performAction('clickRadioButton', {
      question: addAHearing.noticeQuestion,
      option: addAHearing.option2,
    });
    if (addAHearing.option2 === 'Yes') {
      await performAction('clickRadioButton', {
        question: addAHearing.withoutNoticeQuestion,
        option: addAHearing.option3,
      });
    }
    if (addAHearing.option2 === 'Yes' && addAHearing.option3 === 'Yes') {
      await performAction('clickRadioButton', {
        question: addAHearing.whoShouldReceiveNoticeQuestion,
        option: addAHearing.option4,
      });
    }
    await performAction('inputText', addAHearing.additionalInfoLabel, CaseManagementCommonUtils.generateRandomString(addAHearing.additionalInfoInput as number));
    await performAction('reTryOnCallBackError', addHearing.continueButton, addAHearing.nextPage as string);
  }

  private async confirmAddHearing(confirmAdd: actionRecord): Promise<void> {
    let submitPayLoad = confirmAdd.submitPayload as Record<string, any>;
    await this.validateCaseDetails(submitPayLoad);
    await this.confirmationPageValidation(submitPayLoad, confirmHearing.addHearingText);
    await performValidation('mainHeader', confirmHearing.mainHeader);
    await performAction('clickButton', confirmHearing.closeAndReturnToCaseOverviewButton);
  }

  private async getDefendantClaimDetails(defendantsDetails: actionRecord): Promise<string> {

    let originalDefendantDetails: string[] = [];
    const payLoad = defendantsDetails as Record<string, any>;
    if (payLoad.defendant1.nameKnown === 'YES') {
      originalDefendantDetails.push(
        `${payLoad.defendant1.firstName} ${payLoad.defendant1.lastName}`
      );
    } else {
      originalDefendantDetails.push(
        `persons unknown`
      );
    }

    if (payLoad.addAnotherDefendant === 'YES') {

      for (const defendant of payLoad.additionalDefendants) {
        if (defendant.value.nameKnown === 'YES') {
          originalDefendantDetails.push(`${defendant.value.firstName} ${defendant.value.lastName}`);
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

  private async confirmAmend(confirm: actionRecord): Promise<void> {
    let formattedDate;
    await this.validateCaseDetails(confirm.submitPayload);
    const baseName = String(confirm.fileName);

    if (confirm.fileDate) {
      const [day, month, year] = String(confirm.fileDate).split('/');
      formattedDate = `${day.padStart(2, '0')}${month.padStart(2, '0')}${year}`;
    } else {
      formattedDate = '';
    }

    const amendedFileName = `${baseName} ${formattedDate}`;
    await this.confirmationPageValidation(confirm.submitPayload, `Document ${amendedFileName} amended`)
    await performValidation('mainHeader', confirmAmend.mainHeader);
    await performAction('clickButton', confirmAmend.closeAndReturnToCaseOverviewButton);
  }

  private async selectParty(partyData: actionRecord): Promise<void> {
    await this.validateCaseDetails(partyData.submitPayload);
    await performAction('clickRadioButton', {
      question: partyData.question1,
      option: partyData.option1
    });

    if (partyData.singleDefendant) {
      await performAction('clickButton', manageParty.continueButton);
      await performValidation('errorMessage', { header: partyData.errorHeader, message: partyData.errorMessage });
      return;
    }

    if (partyData.option1 === manageParty.updatePartyRadioOption || partyData.option1 === manageParty.removePartyRadioOption) {
      await performAction('clickRadioButton', {
        question: partyData.question2,
        option: partyData.option2
      });
    }

    if (partyData.activeApp) {
      await performAction('clickButton', manageParty.continueButton);
      await performValidation('errorMessage', { header: partyData.errorHeader, message: partyData.errorMessage });
      return;
    }
    await performAction('reTryOnCallBackError', manageParty.continueButton, partyData.nextPage as string);
  }

  private async updatePartyDetails(page: Page, updatePartyData: actionRecord): Promise<void> {
    await this.validateCaseDetails(updatePartyData.submitPayload);
    const addLoc = page.locator('button').filter({ hasText: 'Find address' })
    const count = await addLoc.count();
    const dobField = page.locator('span').filter({ hasText: 'Date of birth' }).first();
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    if (await dobField.isVisible()) {
      await performAction('inputDate', updatePartyData.DOBLabel as string, updatePartyData.date);
    }
    await performAction('inputText', updatePartyData.enterUKPostcodeTextLabel, updatePartyData.postcode);
    for (let i = 0; i < count; i++) {
      const button = addLoc.nth(i);
      if (await button.isVisible()) {
        await button.click();
        break;
      }
    }
    await performAction('select', updatePartyData.addressSelectLabel, updatePartyData.addressIndex as number);
    await performAction('inputText', updatePartyDetails.buildingAndStreetHiddenTextLabel, addressInfo.buildingStreet);
    await performAction('inputText', updatePartyDetails.addressLine2HiddenTextLabel, addressInfo.addressLine2);
    await performAction('inputText', updatePartyDetails.townOrCityHiddenTextLabel, addressInfo.townCity);
    await performAction('inputText', updatePartyDetails.countryHiddenTextLabel, addressInfo.country);
    await performAction('inputText', updatePartyDetails.postcodeHiddenTextLabel, addressInfo.engOrWalPostcode);
    await performAction('inputText', updatePartyDetails.emailHiddenTextLabel, updatePartyDetails.emailAddressTextInput);
    await performAction('inputText', updatePartyDetails.phoneNumberHiddenTextLabel, updatePartyDetails.phoneNumberTextInput);
    await performAction('reTryOnCallBackError', updatePartyDetails.continueButton, updatePartyData.nextPage as string);
  }

  private async selectManageParty(manageParties: actionRecord) {
    await this.validateCaseDetails(manageParties.submitPayload);
    await performAction('clickRadioButton', {
      question: manageParties.partyToChangeQn,
      option: manageParties.option,
    });
    await performAction('clickRadioButton', {
      question: manageParties.whichPartyQn,
      option: manageParties.option1,
    });
    await performAction('reTryOnCallBackError', manageParty.continueButton, manageParties.nextPage as string);
  }

  private async addNewParty(partyDetail: actionRecord) {
    await this.validateCaseDetails(partyDetail.submitPayload);
    if (partyDetail.orgLabel) {
      await performAction('inputText', partyDetail.orgLabel, partyDetail.orgInput);
      await performAction('inputText', partyDetail.label1, partyDetail.input1);
      await performAction('inputText', partyDetail.label2, partyDetail.input2);
    } else {
      await performAction('inputText', partyDetail.label1, partyDetail.input1);
      await performAction('inputText', partyDetail.label2, partyDetail.input2);
      await performAction('inputDate', partyDetail.dateLabel as string, partyDetail.date);
    }

  }

  private async addNewPartyAddress(page: Page, partyAddress: actionRecord) {
    const addLoc = page.locator('button').filter({ hasText: 'Find address' })
    const count = await addLoc.count();
    await performAction('inputText', partyAddress.enterUKPostcodeTextLabel, partyAddress.postcode);
    for (let i = 0; i < count; i++) {
      const button = addLoc.nth(i);
      if (await button.isVisible()) {
        await button.click();
        break;
      }
    }
    await performAction('select', partyAddress.addressSelectLabel, partyAddress.addressIndex as number);
    await performAction('inputText', partyDetails.buildingAndStreetHiddenTextLabel, addressInfo.buildingStreet);
    await performAction('inputText', partyDetails.addressLine2HiddenTextLabel, addressInfo.addressLine2);
    await performAction('inputText', partyDetails.townOrCityHiddenTextLabel, addressInfo.townCity);
    await performAction('inputText', partyDetails.countryHiddenTextLabel, addressInfo.country);
    await performAction('inputText', partyDetails.postcodeHiddenTextLabel, addressInfo.engOrWalPostcode);
    await performAction('inputText', partyDetails.emailHiddenTextLabel, partyDetails.emailHiddenTextInput);
    await performAction('inputText', partyDetails.phoneHiddenTextLabel, partyDetails.phoneHiddenTextInput);
    await performAction('reTryOnCallBackError', partyDetails.continueButton, partyAddress.nextPage as string);
  }

  private async confirmPartyDetailsUpdated(confirmParty: actionRecord): Promise<void> {
    let submitPayLoad = confirmParty.submitPayload as Record<string, any>;
    await this.validateCaseDetails(submitPayLoad);
    const newUser = `${confirmParty.userType}`
    await this.confirmationPageValidation(submitPayLoad, `${newUser} updated`)
    await performValidation('mainHeader', confirmManageParties.mainHeader);
    await performAction('clickButton', confirmManageParties.closeAndReturnToCaseOverviewButton);
  }

  private async confirmAddParty(confirmAdd: actionRecord): Promise<void> {
    let submitPayLoad = confirmAdd.submitPayload as Record<string, any>;
    await this.validateCaseDetails(submitPayLoad);
    const newUser = `${confirmAdd.userType} ${confirmAdd.name}`;
    await this.confirmationPageValidation(submitPayLoad, `${newUser} added`)
    await performValidation('mainHeader', confirmManageParties.mainHeader);
    await performAction('clickButton', confirmManageParties.closeAndReturnToCaseOverviewButton);
  }

  private async addJudicialNotes(judicialNotes: actionRecord): Promise<void> {
    await this.validateCaseDetails(judicialNotes.submitPayload);
    await performAction('inputText', judicialNotes.label, judicialNotes.noteTextInput);
    await performAction('reTryOnCallBackError', addJudicialNotes.continueButton, judicialNotes.nextPage as string);
  }

  private async recordWarrantReturn(page: Page, warrantReturn: actionRecord): Promise<void> {
    // await this.validateCaseDetails(warrantReturn.submitPayload);
    await performAction('select', warrantReturn.question, warrantReturn.option);
    if (warrantReturn.outcome) {
      await performAction('select', recordWarrantReturn.outcomeSelectHiddenLabel, warrantReturn.outcome);
    }
    if (warrantReturn.returnName) {
      await performAction('select', recordWarrantReturn.returnNameSelectHiddenLabel, warrantReturn.returnName);
    }
    // Eviction successful asks for an Eviction date and time; Eviction unsuccessful, Eviction cancelled and Interim ask
    // for a Return date and time. evictionDateTime goes into dateAndTimeQuestion (default: Eviction date and time).
    if (warrantReturn.evictionDateTime) {
      const question = (warrantReturn.dateAndTimeQuestion as string) ?? recordWarrantReturn.evictionDateTimeHiddenQuestion;
      await this.enterOutcomeDateTime(page, question, warrantReturn.evictionDateTime as string);
    }
    if (warrantReturn.returnDateTime) {
      await this.enterOutcomeDateTime(page, recordWarrantReturn.returnDateTimeHiddenQuestion, warrantReturn.returnDateTime as string);
    }
    if (warrantReturn.additionalDetails) {
      await performAction('inputText', warrantReturn.label, warrantReturn.additionalDetails);
    }
    if (warrantReturn.nextPage) {
      await performAction('reTryOnCallBackError', recordWarrantReturn.continueButton, warrantReturn.nextPage as string);
    } else {
      await performAction('clickButton', recordWarrantReturn.continueButton);
    }
  }

  // dateTime is DD/MM/YYYY/HH/mm, the same order as the Day, Month, Year, Hour and Minute inputs.
  // Direct locators: the shared inputDate action expects CCD markup (a <span> question), but pcs-frontend renders a
  // <legend>, and the page keeps a hidden "Return date and time" group per return type (role queries skip hidden ones).
  private async enterOutcomeDateTime(page: Page, question: string, dateTime: string, captureForCYA = true): Promise<void> {
    const [day, month, year, hour, minute] = dateTime.split('/');
    const group = page.getByRole('group', { name: question });
    const fields: [string, string][] = [
      [recordWarrantReturn.dayHiddenTextLabel, day],
      [recordWarrantReturn.monthHiddenTextLabel, month],
      [recordWarrantReturn.yearHiddenTextLabel, year],
      [recordWarrantReturn.hourHiddenTextLabel, hour],
      [recordWarrantReturn.minuteHiddenTextLabel, minute],
    ];
    for (const [label, value] of fields) {
      await group.getByLabel(label, { exact: true }).fill(value);
    }
    // These fields bypass the controller, so record the answer for the automatic Check your answers validation here.
    // Error validation types deliberately invalid dates, which must not be recorded.
    if (captureForCYA) {
      CYAStore.getInstance().updateCapturedAnswer(question, CaseManagementCommonUtils.formatOutcomeDateTimeForDisplay(dateTime));
    }
  }

  private async validateEvictionDetails(page: Page, evictionDetails: actionRecord): Promise<void> {
    const payLoad = evictionDetails.submitPayload as Record<string, any>;
    const summaryValue = (key: string) =>
      page.locator('.govuk-summary-list__row')
        .filter({ has: page.locator('.govuk-summary-list__key', { hasText: key }) })
        .locator('.govuk-summary-list__value');

    await expect(summaryValue('Claimant type')).toHaveText(payLoad.claimantType.value.label);
    await expect(summaryValue('Claimant name')).toHaveText(payLoad.claimantName);

    const defendantNames: string[] = [];
    if (payLoad.defendant1.nameKnown === 'YES') {
      defendantNames.push(`${payLoad.defendant1.firstName} ${payLoad.defendant1.lastName}`);
    }
    if (payLoad.addAnotherDefendant === 'YES') {
      for (const defendant of payLoad.additionalDefendants) {
        if (defendant.value.nameKnown === 'YES') {
          defendantNames.push(`${defendant.value.firstName} ${defendant.value.lastName}`);
        }
      }
    }
    for (const name of defendantNames) {
      await expect(summaryValue('Defendant(s) name(s)')).toContainText(name);
    }
  }

  // Schedule eviction (pcs-frontend journey). An eviction is { dispenseWithService, dateTime }, where dateTime comes from
  // CaseManagementCommonUtils.getScheduledEvictionDateTime.
  private async validateScheduleEvictionOnLoad(onLoad: actionRecord): Promise<void> {
    await performValidation('mainHeader', scheduleEviction.mainHeader);
    await this.validateCaseDetails(onLoad.submitPayload);
    await performValidation('radioButtonChecked', scheduleEviction.noRadioOption, true);
    await performValidation('radioButtonChecked', scheduleEviction.yesRadioOption, false);
    for (const label of this.scheduleEvictionDateTimeLabels()) {
      await performValidation('validateLabelledFieldValue', { label }, { expected: '' });
    }
    await performValidation('buttonToBeDisabled', scheduleEviction.previousButton);
  }

  private async scheduleEviction(eviction: actionRecord): Promise<void> {
    await performAction('clickRadioButton', { question: scheduleEviction.dispenseWithServiceQuestion, option: eviction.dispenseWithService });
    await this.enterScheduledEvictionDateTime(eviction.dateTime as actionRecord);
    await performAction('reTryOnCallBackError', scheduleEviction.continueButton, checkYourAnswersScheduleEviction.mainHeader);
  }

  private async validateScheduleEvictionCheckYourAnswers(eviction: actionRecord): Promise<void> {
    await performValidation('mainHeader', checkYourAnswersScheduleEviction.mainHeader);
    await this.validateCaseDetails(eviction.submitPayload);
    await performValidation('formLabelValue', checkYourAnswersScheduleEviction.dispenseWithServiceParagraph, eviction.dispenseWithService);
    await performValidation('formLabelValue', checkYourAnswersScheduleEviction.scheduledEvictionDateParagraph, (eviction.dateTime as actionRecord).cyaDisplay);
  }

  // Change link -> the answers are kept on Schedule eviction -> amend -> Continue -> Check your answers with the new answers.
  private async changeScheduleEviction(change: actionRecord): Promise<void> {
    await performAction('clickLink', change.changeLink);
    await this.validateScheduleEvictionRetained(change.retained as actionRecord);
    await this.scheduleEviction(change.amended as actionRecord);
    await this.validateScheduleEvictionCheckYourAnswers({ ...(change.amended as actionRecord), submitPayload: change.submitPayload });
  }

  // Previous -> the answers are kept on Schedule eviction -> amend -> Continue -> Check your answers with the new answers.
  private async previousScheduleEviction(previous: actionRecord): Promise<void> {
    await performAction('clickButton', checkYourAnswersScheduleEviction.previousButton);
    await this.validateScheduleEvictionRetained(previous.retained as actionRecord);
    await this.scheduleEviction(previous.amended as actionRecord);
    await this.validateScheduleEvictionCheckYourAnswers({ ...(previous.amended as actionRecord), submitPayload: previous.submitPayload });
  }

  private async cancelScheduleEviction(): Promise<void> {
    await performAction('clickLink', checkYourAnswersScheduleEviction.cancelLink);
  }

  private async confirmScheduleEviction(confirm: actionRecord): Promise<void> {
    const dateTime = confirm.dateTime as actionRecord;
    await performValidation('mainHeader', `${confirmScheduleEviction.evictionDateScheduledForHeaderDynamic} ${dateTime.confirmationDisplay}`);
    await performValidation('mainHeader', confirmScheduleEviction.mainHeader);
    await this.validateCaseDetails(confirm.submitPayload);
    await performValidation('text', { elementType: 'listItem', text: confirmScheduleEviction.printTheNoticeOfEvictionParagraph });
    await performAction('clickLinkAndVerifyNewTabTitle', confirmScheduleEviction.goToCaseFileViewLink, confirmScheduleEviction.caseFileViewNewTabTitle);
    await performAction('clickButton', confirmScheduleEviction.closeAndReturnToCaseSummaryButton);
  }

  private async validateScheduleEvictionRetained(retained: actionRecord): Promise<void> {
    await performValidation('mainHeader', scheduleEviction.mainHeader);
    const dispenseWithService = String(retained.dispenseWithService);
    const otherOption = dispenseWithService === scheduleEviction.yesRadioOption ? scheduleEviction.noRadioOption : scheduleEviction.yesRadioOption;
    await performValidation('radioButtonChecked', dispenseWithService, true);
    await performValidation('radioButtonChecked', otherOption, false);
    const dateTime = retained.dateTime as Record<string, string>;
    const values = [dateTime.day, dateTime.month, dateTime.year, dateTime.hour, dateTime.minute];
    for (const [index, label] of this.scheduleEvictionDateTimeLabels().entries()) {
      await performValidation('validateLabelledFieldValue', { label }, { expected: values[index] });
    }
  }

  private async enterScheduledEvictionDateTime(dateTime: actionRecord): Promise<void> {
    const values = [dateTime.day, dateTime.month, dateTime.year, dateTime.hour, dateTime.minute];
    for (const [index, label] of this.scheduleEvictionDateTimeLabels().entries()) {
      await performAction('inputText', label, values[index]);
    }
  }

  private scheduleEvictionDateTimeLabels(): string[] {
    return [scheduleEviction.dayTextLabel, scheduleEviction.monthTextLabel, scheduleEviction.yearTextLabel,
      scheduleEviction.hourTextLabel, scheduleEviction.minuteTextLabel];
  }

  private async confirmAddJudicialNotes(confirmNotes: actionRecord): Promise<void> {
    await this.validateCaseDetails(confirmNotes.submitPayload)
    await performValidation('mainHeader', confirmJudicialNotes.mainHeader);
    await performValidation('text', { elementType: 'inlineText', text: confirmJudicialNotes.judicialNotesAddedParagraph });
    await performValidation('text', { elementType: 'paragraph', text: confirmJudicialNotes.youDoNotNeedParagraph });
    await performAction('clickButton', confirmJudicialNotes.closeAndReturnToCaseOverviewButton);
  }

  private async validateJudgeNotesTab(page: Page, judicialNotes: actionRecord): Promise<void> {
    await this.validateCaseDetails(judicialNotes.submitPayload);
    const judicialNote = new Map<string, string>();

    judicialNote.set('Note', judicialNotes.userInput as string);
    const expectedCreatedOn = judicialNotes.createdOn as string;
    judicialNote.set('Created on', expectedCreatedOn.replace(/:\d{2}(?=\s(?:AM|PM)$)/, ''));

    const noteCards = page.locator('.govuk-summary-card');
    const index = judicialNotes.index !== undefined ? Number(judicialNotes.index) : 0;
    const noteCard = noteCards.nth(index);

    await expect(noteCard).toBeVisible();
    const cardTitle = (await noteCard.locator('.govuk-summary-card__title').textContent())?.trim();
    expect(cardTitle).toBe(judicialNotes.table as string);
    const rows = noteCard.locator('.govuk-summary-list__row');
    const caseTabMap = new Map<string, string>();
    for (let i = 0; i < await rows.count(); i++) {
      const row = rows.nth(i);
      const key = (
        await row.locator('.govuk-summary-list__key').textContent())?.trim();
      let value = (await row.locator('.govuk-summary-list__value').textContent())?.trim();

      if (key === 'Created by') {
        continue;
      }
      if (key === 'Created on' && value) {
        value = value.replace(/:\d{2}(?=\s(?:AM|PM)$)/, '');
      }
      if (key) {
        caseTabMap.set(key, value ?? '');
      }
    }
    const misMatchMap = compareMaps(
      judicialNote,
      caseTabMap,
      {
        name1: 'JudicialNote',
        name2: 'CaseNotesTab',
      }
    );

    if (misMatchMap.size > 0) {
      console.log(
        `\n❌ Differences found: ${misMatchMap.size}`
      );

      for (const [key, val] of misMatchMap) {
        const expectedValue = val.a === undefined ? '<missing>' : String(val.a);

        const actualValue = val.b === undefined ? '<missing>' : String(val.b);

        console.log(
          '============================================================'
        );

        console.log(
          `• key: "${String(key)}" → Expected: ${expectedValue} | Actual: ${actualValue}`
        );
      }

      throw new Error(
        `Judicial Notes validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'}`
      );
    }
    console.log(
      `✅ ${judicialNotes.table} validation passed`
    );
  }
  private async confirmRemoveParty(confirmAdd: actionRecord): Promise<void> {
    let submitPayLoad = confirmAdd.submitPayload as Record<string, any>;
    const newUser = `${confirmAdd.userType} ${confirmAdd.name}`
    await this.confirmationPageValidation(submitPayLoad, `${newUser} removed`)
    await performValidation('mainHeader', confirmManageParties.mainHeader);
    await performAction('clickButton', confirmManageParties.closeAndReturnToCaseOverviewButton);
  }  

  private async sendOrReplyMessage(sendOrReplyMessageData: actionRecord): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
  await performAction('clickRadioButton', {
  question: sendOrReplyMessageData.question,
  option: sendOrReplyMessageData.option,
  });

    if (sendOrReplyMessageData.option === sendAndReplyMessage.sendANewMessageRadioOptions) {
      await performAction('reTryOnCallBackError', sendAndReplyMessage.continueButton, sendOrReplyMessageData.nextPage as string);
    }
}

  private async sendNewMessage(sendMessageData: actionRecord): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
  await performAction('check', {
      question: sendMessageData.question1,
      option: sendMessageData.option1,
    });
    await performAction('select', sendMessageData.dropQn, sendMessageData.dropDownOptions);
    await performAction('inputText', sendMessageData.label1,sendMessageData.input1) ;
    await performAction('clickRadioButton', {
      question: sendMessageData.question2,
      option: sendMessageData.option2,
    });
    await performAction('inputText', sendMessageData.label2, sendMessageData.input2);
    await performAction('reTryOnCallBackError', sendNewMessage.continueButton, sendMessageData.nextPage as string);
  }

  private async confirmSentMessage(): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performValidation('mainHeader', confirmSentMessage.mainHeader);
    await performValidation('text', { elementType: 'confirmationText', text: confirmSentMessage.yourMessageSentParagraph});
    await performAction('clickButton', confirmSentMessage.closeAndReturnToCaseOverviewButton);
  }

  private async verifyOpenMessageDetails(page: Page, messageData: actionRecord): Promise<void> {
    const {messageTitle,
      from,
      to,
      sentDateTime,lastUpdatedDateTime
    } = messageData;
    await expect(
      page.locator('.govuk-details__summary-text')
    ).toHaveText(messageTitle as string);
    const messageDetails = page.locator('span.govuk-body-s').filter({
      hasText: `From ${from} to ${to}`
    });
    await expect(messageDetails).toBeVisible();
    await expect(messageDetails).toContainText(`From ${from}`);
    await expect(messageDetails).toContainText(`to ${to}`);
    // Timestamps are shown to the minute, so accept any minute in the window in which the event was submitted
    const anyOf = (times: unknown) =>
      ([] as string[]).concat(times as string | string[])
        .map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'))
        .join('|');
    await expect(messageDetails).toContainText(new RegExp(`sent (${anyOf(sentDateTime)})`));
    await expect(messageDetails).toContainText(new RegExp(`last updated (${anyOf(lastUpdatedDateTime)})`));
    await performAction('signOutAction');
  }

  private async selectReplyToMessage(page: Page, optionData: actionRecord): Promise<void> {
    await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid});
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    if (optionData.messageSubject) {
      // Option label e.g. "TestSubject, from pcs hearing centre administrator first, 10 Dec 2026, 5:05pm".
      // sentDateTime holds every minute in the window the message was sent ("10 Dec 2026, 5:05 PM"), so
      // build a candidate label for each and select whichever one the dropdown actually contains.
      const candidates = ([] as string[]).concat(optionData.sentDateTime as string | string[])
        .map(t => `${optionData.messageSubject}, from ${optionData.from}, ${t.replace(/\s*(AM|PM)$/i, m => m.trim().toLowerCase())}`);
      const options = page.locator('option');
      await expect(options.filter({hasText: String(optionData.messageSubject)}).first()).toBeAttached();
      const optionTexts = (await options.allTextContents()).map(t => t.trim());
      const match = candidates.find(c => optionTexts.includes(c));
      if (!match) {
        throw new Error(`No reply-to option matched any of [${candidates.join(' | ')}]. Options found: [${optionTexts.join(' | ')}]`);
      }
      await performAction('select', optionData.dropQn, match);
    } else {
      await performAction('select', optionData.dropQn, optionData.dropDownOptions);
    }
    await performAction('reTryOnCallBackError', replyToMessage.continueButton, optionData.nextPage as string);
  }

  private async replyToMessageWithDetails(replyMessageData: actionRecord): Promise<void> {
    await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid});
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performAction('clickRadioButton', {
      question: replyMessageData.question1,
      option: replyMessageData.option1,
    });
    await performAction('clickRadioButton', {
      question: replyMessageData.question2,
      option: replyMessageData.option2,
    });
    await performAction('inputText', replyMessageData.label, CaseManagementCommonUtils.generateRandomString(replyMessageData.input as number));
    await performAction('reTryOnCallBackError', replyToMessageDetails.continueButton, replyMessageData.nextPage as string);
  }

  private async confirmReplyMessage(): Promise<void> {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performValidation('mainHeader', confirmReplyMessage.mainHeader);
    await performValidation('text', { elementType: 'confirmationText', text: confirmReplyMessage.replySentParagraph});
    await performAction('clickButton', confirmReplyMessage.closeAndReturnToCaseOverviewButton);
  }


  private async inputErrorValidation(page: Page, validationArr: actionRecord) {
    if (Array.isArray(validationArr.inputArray)) {
      for (const item of validationArr.inputArray) {

        switch (validationArr.validationType) {

          case 'radioOptions':
            await performAction('clickButton', validationArr.button);
            await performValidation('inputError', !validationArr?.label ? validationArr.question : validationArr.label, item.errInlineMessage);
            await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            await performAction('clickRadioButton', { question: validationArr.question, option: validationArr.option });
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

          case 'dropDown':
            await performAction('clickButton', validationArr.button);
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            await performAction('select', validationArr.dropQn, validationArr.option);
            break;

          case 'textField':
            if (item.type === 'valid') {
              await performAction('inputText', validationArr.label, CaseManagementCommonUtils.generateRandomString(item.input));
            } else {
              await performAction('inputText', validationArr.label, CaseManagementCommonUtils.generateRandomString(item.input));
              await expect(async () => {
                await performAction('clickButton', validationArr.button);
                if (item.type === 'moreThanMax') {
                  await performValidation('errorMessage', { header: validationArr.header, message: item.errMessage });
                  if (item.errDetailMessage) {
                    const detail = item.errDetailMessage;
                    await expect(page.locator('li.ccd-error-summary-li').filter({ hasText: detail })).toBeVisible();
                    await expect(page.locator('#caseEditForm span.error-message').filter({ hasText: detail })).toBeVisible();
                  }
                } else {
                  await performValidation('inputError', validationArr.label, item.errMessage);
                  await performValidation('errorMessage', validationArr.label, item.errMessage);
                }
              }).toPass({
                timeout: VERY_LONG_TIMEOUT,
              });
            }
            break;

          case 'dateField':
            const date: string =
              item.day && item.month && item.year
                ? `${item.day}/${item.month}/${item.year}`
                : CaseManagementCommonUtils.getRandomDate(item.type as string);
            const enterDate = () =>
              performActions(
                'Enter Date',
                ['inputText', validationArr.label1, date.split('/')[0]],
                ['inputText', validationArr.label2, date.split('/')[1]],
                ['inputText', validationArr.label3, date.split('/')[2]]
              );

            if (item.type === 'empty') {
              await performAction('clickButton', validationArr.button);
              await performValidation('inputError', !validationArr?.label ? validationArr.question : validationArr.label, item.errInlineMessage);
              await performValidation('errorMessage', validationArr.header1, item.errMessage);
            } else if (item.type === 'past' || item.type === 'validFuture') {
              await enterDate();
            } else if (item.type === 'invalid') {
              await enterDate();
              await performAction('clickButton', validationArr.button);
              await performValidation('errorMessage', validationArr.header1, item.errMessage);
              await enterDate();
              if (validationArr.button) {
                await page.getByRole('button', { name: String(validationArr.button), exact: false }).first().focus().catch(() => { });
              }
              await performAction('clickButton', validationArr.button);
              await expect(async () => {
                await performValidation('errorMessage', {
                  header: validationArr.header1 || validationArr.header,
                  message: item.errMessage.trim(),
                });
              }).toPass({
                intervals: [1_000, 2_000, 3_000],
                timeout: VERY_LONG_TIMEOUT,
              });
            } else {
              await enterDate();
              if (validationArr.button) {
                await page.getByRole('button', { name: String(validationArr.button), exact: false }).first().focus().catch(() => { });
              }
              await performAction('clickButton', validationArr.button);
              await expect(async () => {
                await performValidation('errorMessage', { header: validationArr.header, message: item.errMessage });
              }).toPass({
                intervals: [1_000, 2_000, 3_000],
                timeout: VERY_LONG_TIMEOUT,
              });
            }
            break;

          case 'dateTimeField': {
            // GOV.UK date and time group (Day, Month, Year, Hour, Minute): item.dateTime is D/M/YYYY/HH/mm; 'empty' clears every field.
            const labels = [validationArr.label1, validationArr.label2, validationArr.label3, validationArr.label4, validationArr.label5];
            const values = item.type === 'empty' ? ['', '', '', '', ''] : String(item.dateTime).split('/');
            for (const [index, label] of labels.entries()) {
              await performAction('inputText', label, values[index]);
            }
            await performAction('clickButton', validationArr.button);
            await performValidation('inputError', validationArr.question, item.errInlineMessage);
            await performValidation('errorMessage', { header: validationArr.header, message: item.errMessage });
            break;
          }

          case 'dateRadioOption':
            let dateOfReview: string = CaseManagementCommonUtils.getRandomDate(item.type as string);
            const enterDateOfReview = () =>
              performActions(
                'Enter Date',
                ['inputText', validationArr.label1, dateOfReview.split('/')[0]],
                ['inputText', validationArr.label2, dateOfReview.split('/')[1]],
                ['inputText', validationArr.label3, dateOfReview.split('/')[2]]
              );
            await enterDateOfReview();
            await performAction('clickRadioButton', {
              question: validationArr.question,
              option: validationArr.option
            });
            await performAction('inputText', validationArr.label, generateRandomString(Number(item.input)));
            await performAction('clickButton', validationArr.button);
            await performValidation('errorMessage', { header: validationArr.header, message: item.errMessage });
            break;

          case 'moneyField':
            // item.index selects the branch but is not forwarded: nth(1) never attaches here.
            if (item.index && validationArr.labelMulti) {
              await performAction('inputText', { textLabel: validationArr.label }, item.input);
              await performAction('inputText', { textLabel: validationArr.label1 }, item.input2);
              await performAction('inputText', { textLabel: validationArr.labelMulti }, item.input1);
            } else if (item.index) {
              await performAction('inputText', { textLabel: validationArr.label }, item.input);
            } else {
              await performAction('inputText', validationArr.label, item.input);
            }

            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              //await performValidation('errorMessage', { header: !validationArr?.header ? validationArr.header = 'The event could not be created' : validationArr.header, message: item.errMessage });
              if (item.errMessage1) {
                await performValidation('inputError', validationArr.labelMulti, item.errMessage1);
              } else if (item.errMessage2) {
                await performValidation('inputError', validationArr.label1, item.errMessage2);
              }
              else {
                await performValidation('inputError', validationArr.label, item.errMessage);
              }
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            break;

          case 'uploadADocument':
            await expect(async () => {
              await performAction('clickButton', validationArr.button);
              await performValidation('errorMessage', !validationArr?.header ? validationArr.header = 'There is a problem' : validationArr.header, item.errMessage);
            }).toPass({
              timeout: VERY_LONG_TIMEOUT,
            });
            break;

          case 'bailiffDateField':
            if (validationArr.option) {
              await performAction('select', validationArr.drpDownQuestion, validationArr.option);
            }

            for (const item of validationArr.inputArray) {
              const dateTimeGroup = page.getByRole('group', {name: String(validationArr.question)});

              if (item.type === 'empty') {
                // Clear all date and time fields
                const labels = [
                  recordWarrantReturn.dayHiddenTextLabel,
                  recordWarrantReturn.monthHiddenTextLabel,
                  recordWarrantReturn.yearHiddenTextLabel,
                  recordWarrantReturn.hourHiddenTextLabel,
                  recordWarrantReturn.minuteHiddenTextLabel
                ];

                for (const label of labels) {
                  await dateTimeGroup
                    .getByLabel(label, { exact: true })
                    .clear();
                }
                await page.getByRole('button', {name: String(validationArr.button), exact: true}).click();
                await expect(dateTimeGroup.locator('.govuk-error-message')).toContainText(item.errInlineMessage);
                await performValidation('errorMessage', validationArr.header1 || validationArr.header, item.errMessage);

              } else if (item.type === 'invalid') {
                await this.enterOutcomeDateTime(page, String(validationArr.question), String(item.dateTime), false);
                await page.getByRole('button', {name: String(validationArr.button), exact: true}).click();
                await expect(async () => {
                  await performValidation('errorMessage', {header: validationArr.header1 || validationArr.header, message: String(item.errMessage).trim()});
                }).toPass({
                  intervals: [1_000, 2_000, 3_000],
                  timeout: VERY_LONG_TIMEOUT
                });
              }
            }
            break;

          default:
            throw new Error(`Validation type :"${validationArr.validationType}" is not valid`);
        }
      }
    }
    if (validationArr.buttonRemove) {
      await performAction('removeFile');
    }
  }

  private async getAddressInfo(address: actionRecord) {
    let createCasePayLoad = address.data as Record<string, any>;
    addressInfo = {
      buildingStreet: createCasePayLoad.propertyAddress.AddressLine1,
      addressLine2: createCasePayLoad.propertyAddress.AddressLine2,
      townCity: createCasePayLoad.propertyAddress.PostTown,
      country: createCasePayLoad.propertyAddress.Country,
      engOrWalPostcode: createCasePayLoad.propertyAddress.PostCode
    };

  }

  private async validateDefendantDetails(page: Page, defendantsDetails: actionRecord) {
    if (defendantsDetails.submitPayload) {
      await this.validateCaseDetails(defendantsDetails.submitPayload);
    }
    const defendant = new Map<string, string>();
    let section = String(`${defendantsDetails.mainTable}-${defendantsDetails.subTable}`);
    let index = section.split('-')[0] !== 'Defendant' ? 'last' : ''
    let defAddress = defendantsDetails.defAddress as any;

    await test.step(`Service address verification for ${defendantsDetails.firstName} `, async () => {
      if (defAddress) {
        defendant.set(`Building and Street`, defAddress.AddressLine1 ?? '');
        defendant.set(`Address Line 2`, defAddress.AddressLine2 ?? '');
        defendant.set(`Town or City`, defAddress.PostTown ?? '');
        defendant.set(`Postcode/Zipcode`, defAddress.PostCode ?? '');
        defendant.set('Country', defAddress.Country ?? '');
      }
    });

    await test.step(`User Name verification for ${defendantsDetails.firstName}`, async () => {
      if (section.split('-')[0] === 'Litigation friend') {
        let actingFor = (defendantsDetails.actingFor as string).split('-')[0].trim()
        expect(await this.getTableDataValue(page, `Name`, 'last')).toEqual(`${defendantsDetails.firstName} ${defendantsDetails.lastName}`);
        expect(await this.getTableDataValue(page, `Acting for`, 'last')).toEqual(actingFor);
      } else {
        expect(await this.getTableDataValue(page, `Defendant’s first name`, index)).toEqual(`${defendantsDetails.firstName}`);
        expect(await this.getTableDataValue(page, `Defendant’s last name`, index)).toEqual(`${defendantsDetails.lastName}`);
      }
    });

    await this.caseTabTableData(page, defendantsDetails.mainTable as string, defendantsDetails.subTable as string);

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
      throw new Error(`Case Parties section "${defendantsDetails.mainTable} ${defendantsDetails.subTable}" validations failed for ${misMatchMap.size} ${misMatchMap.size === 1 ? 'item' : 'items'}`);
    } else {
      console.log(`\n✅ Case Parties section "${defendantsDetails.mainTable} ${defendantsDetails.subTable}" VALIDATIONS PASSED!\n`);
    }

    caseTabMap.clear();

  }

  private async validateClaimantDetails(page: Page, claimantDetails: actionRecord) {
    await this.validateCaseDetails(claimantDetails.submitPayload);
    const claimant = new Map<string, string>();

    claimant.set(`Name`, claimantDetails.orgName as string);
    claimant.set(`Email address`, claimantDetails.email as string);
    claimant.set(`Telephone number`, claimantDetails.phone as string);
    claimant.set(`Building and Street`, addressInfo.buildingStreet);
    claimant.set(`Address Line 2`, addressInfo.addressLine2);
    claimant.set(`Town or City`, addressInfo.townCity);
    claimant.set(`Postcode/Zipcode`, addressInfo.engOrWalPostcode);
    claimant.set('Country', addressInfo.country);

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

        if (keyText === "Created on" || keyText === "Created date") {
          valText = valText.replace(/:\d{2} /, " ");
        }

        if (keyText && keyText.length > 0) {
          caseTabMap.set(keyText ?? '', valText ?? '');
        }
      }
    }
  };

  public async getTableDataValue(page: Page, tableHeader: string, index?: string): Promise<string> {
    const tdLocator = page.locator(`//span[text()="${tableHeader}"]/ancestor::tr[1]/child::td`);
    let ct = await tdLocator.count();
    const locator = ct > 1 && index ? tdLocator.last() : tdLocator.first();
    return ((await locator.textContent()) || '').trim();
  }

  private async validateCaseNotesDetails(page: Page, caseNotes: actionRecord) {

    const caseNote = new Map<string, string>();
    caseNote.set(`Created by`, process.env.Display_NAME as string);
    caseNote.set(`Created date`, caseNotes.createdDate as string);
    caseNote.set(`Date of review`, caseNotes.reviewDate as string);
    caseNote.set(`Reason`, caseNotes.reviewReason as string);
    caseNote.set(`Description of review`, caseNotes.reviewDescription as string);

    await this.caseTabReviewDateTableData(page, caseNotes.table as string);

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

  private async caseTabReviewDateTableData(page: Page, mainTable: string, subTable?: string) {


    const summaryLocator = `//h2[normalize-space()="${mainTable}"]
                             /ancestor::div[@class="govuk-summary-card"]
                             //dl[@class="govuk-summary-list"]`;

    const tables = page.locator(summaryLocator);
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

      const rows = table.locator('.govuk-summary-list__row');
      const rowCount = await rows.count();

      for (let j = 0; j < rowCount; j++) {
        const row = rows.nth(j);
        if (!(await row.isVisible())) continue;

        const keyQns = row.locator('dt');
        const valAns = row.locator('dd');

        if ((await keyQns.count()) === 0 || (await valAns.count()) === 0) continue;

        const keyText = (await keyQns.first().innerText()).trim();
        let valText = (await valAns.first().innerText()).trim().replace(/\r?\n+/g, ',');

        if (keyText === "Created on" || keyText === "Created date") {
          valText = valText.replace(/:\d{2} /, " ");
        }

        if (keyText && keyText.length > 0) {
          caseTabMap.set(keyText ?? '', valText ?? '');
        }
      }
    }
  };
  private async validateFullPartyDetails(page: Page, partyDetails: actionRecord) {

    expect(await this.getCaseFieldValue(page, 'Name')).toEqual(partyDetails.defName);
    expect(await this.getCaseFieldValue(page, 'Date of birth')).toEqual(partyDetails.defDOB);
    expect(await this.getCaseFieldValue(page, 'Address for service')).toEqual(partyDetails.defAddress);

    if (partyDetails.dobVal) return;

    await performAction('clickRadioButton', {
      question: partyDetails.question,
      option: partyDetails.option,
    });

    if (partyDetails.option === 'No') {
      await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
      await performAction('clickButton', checkFullPartyDetails.continueButton);
      await performValidation('errorMessage', { header: partyDetails.errorHeader, message: partyDetails.errorMessage });
      return;
    }
    await performAction('reTryOnCallBackError', checkFullPartyDetails.continueButton, partyDetails.nextPage as string);

  }

  private async getCaseFieldValue(page: Page, label: string): Promise<string> {
    return page
      .locator(`dt.case-field__label:text-is("${label}") + dd.case-field__value`)
      .innerText();
  }

  private async decideEnforcementDecision(enfDecision: actionRecord) {
    await this.validateCaseDetails(enfDecision.submitPayload);
    await performAction('clickRadioButton', { question: enfDecision.acceptOrRejectQn, option: enfDecision.option });

    if (enfDecision.option === 'Reject') {
      const { rejectOption, rejectLabel } = this.checkValueExistence(enfDecision.rejectOption as string);
      await performAction('clickRadioButton', { question: enfDecision.reasonForRejectQn, option: enfDecision.rejectOption });
      if (rejectOption) {
        await performAction('inputText', rejectLabel, enfDecision.rejectTextInput as string);
      } else if (enfDecision.rejectOption === 'Other') {
        await performAction('inputText', decideEnforcement.explainOtherHiddenTextLabel, enfDecision.rejectTextInput as string);
      }
    }
    await performAction('reTryOnCallBackError', decideEnforcement.continueButton, enfDecision.nextPage as string);
  }

  private async confirmEnforcementDecision(page: Page, confirmEnf: actionRecord): Promise<void> {
    const confirm = confirmEnf.confirmData as ReturnType<typeof confirmEnforcementDecision>;
    const submitPayLoad = confirmEnf.submitPayload as Record<string, any>;
    await this.validateCaseDetails(submitPayLoad);
    const text = `Case number #${caseInfo.fid} ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode} ${submitPayLoad.claimantName} vs ${await this.getDefendantClaimDetails(submitPayLoad)}`
    const loc = page.locator(`span:has-Text("${text}")`).filter({ visible: true }).first();

    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });

    await performValidation('mainHeader', confirm.mainHeader);
    await performValidation('text', { elementType: 'inlineText', text: confirmEnf.decisionText });
    const actual = await loc.innerText();

    const normalized = (s: string) => (s ?? '').replace(/\s+/g, ' ').trim();
    expect(normalized(actual ?? ''), `Expected text "${text}"`).toBe(normalized(text));
    await performAction('clickButton', confirm.closeAndReturnToCaseDetailsButton);
  }

  private checkValueExistence(option: string): { rejectOption: boolean; rejectLabel?: string } {
    const reasonMap: Record<string, string> = {
      'Change in party circumstances': 'Provide details about the change in party circumstances',
      'Order not enforceable': 'Provide details about why the order is not enforceable',
      'Possession order set aside or suspended': 'Provide more details about the possession order being set aside or suspended',
    };

    return {
      rejectOption: option in reasonMap,
      rejectLabel: reasonMap[option],
    };
  }

  private async validateCaseDetails(payLoadInput: any) {
    const payLoad = payLoadInput as Record<string, any>;
    const featureFlag = await resolveLdFlagged(
      whenLdFlag(LD_FLAGS.BAILIFF_MANAGEMENT, {
        on: true,
        off: false,
      })
    );
    await test.step(`Validate party details only when feature flag  ${LD_FLAGS.BAILIFF_MANAGEMENT} is ON - It is ${featureFlag} for current run`, async () => {
      await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
      await performValidation('text', {
        elementType: 'paragraph',
        text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
      });

      if (featureFlag) {
        await performValidation('text', { elementType: 'paragraph', text: `${payLoad.claimantName} vs ${await this.getDefendantClaimDetails(payLoad)}` });
      }
    })
  }

  private async makeAnOrderDetailsProvided (orderData: actionRecord ): Promise<void> {
    let submitPayLoad = orderData.submitPayload as Record<string, any>;
    await performValidation('text', { elementType: 'paragraph', text: 'Case reference: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${addressInfo.buildingStreet}, ${addressInfo.addressLine2}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}, ${addressInfo.country}`
    });
    // await performValidation('text', {
    //   elementType: 'paragraph',
    //   text: `${claimantName} vs ${await this.getDefendantClaimDetails(submitPayLoad)}`,
    // });
    // await performAction('clickRadioButton', {
    //   question: makeAnOrder.claimantLabel(claimantName),
    //   option: orderData.claimantRadioOption,
    // });
    // await performAction('clickRadioButton', {
    //   question: makeAnOrder.defendantLabel(firstName, lastName),
    //   option: orderData.defendantRadioOption,
    // });
    await performAction('check', makeAnOrder.recitalCheckBox);
    await performAction('inputText', orderData.label, orderData.recitalInput);
    await performAction('clickRadioButton', { question: orderData.question, option: orderData.option });
    await performAction('clickRadioButton', { question: orderData.question1, option: orderData.option1 });
    await performAction('check', {question: orderData.question2, option: orderData.option2 });
    await performAction('check', makeAnOrder.costCheckBox);
    await performAction('clickRadioButton', { question: orderData.question3, option: orderData.option3 });
    if (orderData.button) {
      await performAction('clickButton', orderData.button);
    }
  }

  private async verifySavedDraftOrderDetails(page: Page, prePopulatedData: actionRecord): Promise<void> {
    const items = Array.isArray(prePopulatedData.inputData)
      ? prePopulatedData.inputData
      : [prePopulatedData.inputData];

    for (const item of items) {
      switch (item.type) {
        case 'radio': {
          const attendanceRow = page.locator('[data-attendance-row]').filter({has: page.getByText(item.inputRadioQuestion, {exact: true})});

          if (await attendanceRow.count() > 0) {
            const selectedRadio = attendanceRow.locator('input[type="radio"]:checked');
            await expect(selectedRadio).toHaveCount(1);
            const selectedValue = await selectedRadio.getAttribute('value');
            const selectedLabel = await selectedRadio.locator('xpath=following-sibling::label').textContent();

            expect(
              selectedLabel?.trim().includes(item.expectedAnswer),
              `Expected ${item.expectedAnswer}, but selected value was ${selectedValue}`
            ).toBe(true);

          } else {
            await performValidation(
              'validateRadioButtonValues',
              {question: item.inputRadioQuestion},
              {expected: item.expectedAnswer}
            );
          }
          break;
        }
        case 'inputText': {
          await performValidation(
            'validateInputTextValues',
            {textLabel: item.inputTextLabel, locatorType: item.locatorType},
            {expected: item.expectedAnswer}
          );
          break;
        }

        case 'checkBox': {
          await performValidation(
            'validateCheckBoxSelection',
            {question: item.inputCheckBoxQuestion, locatorType: item.locatorType},
            {expected: item.expectedAnswer},
          );
          break;
        }
        default:
          throw new Error(`Unsupported pre-populated data type: ${item.type}`);
      }
    }
  }



  private async verifyPreviewSectionNumberedList(page: Page): Promise<void> {
    const orderedList = page
      .getByRole('textbox', { name: 'Order' })
      .locator('ol');

    const listItems = orderedList.locator('li');
    const expectedContent = makeAnOrder.expectedNumberedListContent;

    await expect(orderedList).toBeVisible();

    await expect(orderedList).toHaveAttribute('start', '1');
    await expect(listItems).toHaveCount(expectedContent.length);
    for (const [index, expectedText] of expectedContent.entries()) {
      await expect(listItems.nth(index)).toContainText(expectedText);
    }
    await expect(orderedList.locator('li[value]')).toHaveCount(0);
  }

  private async validateRecordWarrantOutcomeRetained(answers: actionRecord): Promise<void> {
    await performValidation('mainHeader', recordWarrantReturn.mainHeader);
    for (const [label, expected] of Object.entries(answers as Record<string, string>)) {
      await performValidation('validateLabelledFieldValue', { label }, { expected });
    }
  }

  private async changeRecordWarrantOutcome(change: actionRecord): Promise<void> {
    await performAction('clickLink', `${recordWarrantReturn.changeLinkDynamic} ${String(change.cyaLabel).toLowerCase()}`);
    await this.validateRecordWarrantOutcomeRetained(change.retainedAnswers as actionRecord);
    await performAction('select', change.question, change.option);
    CYAStore.getInstance().replaceCapturedAnswer(String(change.question), String(change.option));
    await performAction('reTryOnCallBackError', recordWarrantReturn.continueButton, checkYourAnswersRecordWarrantOutcome.mainHeader);
  }

  private async previousRecordWarrantOutcome(previous: actionRecord): Promise<void> {
    await performAction('clickButton', checkYourAnswersRecordWarrantOutcome.previousButton);
    await this.validateRecordWarrantOutcomeRetained(previous.retainedAnswers as actionRecord);
    await performAction('inputText', recordWarrantReturn.additionalDetailsTextLabel, previous.additionalDetails);
    CYAStore.getInstance().replaceCapturedAnswer(recordWarrantReturn.additionalDetailsTextLabel, String(previous.additionalDetails));
    await performAction('reTryOnCallBackError', recordWarrantReturn.continueButton, checkYourAnswersRecordWarrantOutcome.mainHeader);
  }

  private async cancelRecordWarrantOutcome(): Promise<void> {
    await performAction('clickLink', checkYourAnswersRecordWarrantOutcome.cancelLink);
    CYAStore.getInstance().clearStore();
  }

  private async confirmRecordWarrantOutcome(confirm: actionRecord): Promise<void> {
    await performValidation('mainHeader', `${confirmRecordWarrantOutcome.outcomeRecordedAsHeaderDynamic} ${confirm.returnName}`);
    await performValidation('text', { elementType: 'inlineText', text: confirmRecordWarrantOutcome.recordWarrantReturnCaption });
    await this.validateCaseDetails(confirm.submitPayload);
    await performValidation('text', { elementType: 'paragraph', text: `${confirmRecordWarrantOutcome.caseNumberParagraphDynamic} ${caseInfo.fid}` });
    await performAction('clickButton', confirmRecordWarrantOutcome.closeAndReturnToCaseSummaryButton);
  }

  private async confirmationPageValidation(submitPayLoad: any, validationText: string): Promise<void> {
    const caseNumber = `Case number #${caseInfo.fid}`
    const address = `${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    const parties = `${submitPayLoad.claimantName} vs ${await this.getDefendantClaimDetails(submitPayLoad)}`
    await performValidation('text', { elementType: 'inlineText', text: validationText });
    await performValidation('text', { elementType: 'paragraph', text: caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: address });
    await performValidation('text', { elementType: 'paragraph', text: parties });
  }
}

