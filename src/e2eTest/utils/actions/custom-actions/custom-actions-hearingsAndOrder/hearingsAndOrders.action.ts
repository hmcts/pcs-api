import test, { expect, Locator, Page } from '@playwright/test';
import { IAction, actionData, actionRecord } from '@utils/interfaces';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { hasPageHeading, waitForSpinner } from '@utils/common/locator.utils';
import { LONG_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';
import { caseSummary, home } from '@data/page-data-figma';
import { escapeRe, generateRandomString, getCurrentDate, getWorkingDate, normText } from "@utils/common/string.utils";
import { performActions } from "@utils/controller";
import { caseInfo, defendantUserDetails } from '../createCaseAPI.action';
import { confirmOrderReview, makeAnOrder } from "@data/page-data-figma/page-data-judicialOrders-figma";
import { CaseManagementCommonUtils } from '../custom-actions-caseManagement/caseManagementUtils.action';
import { ADJ_DATE_IDS, adjournmentItem, calendarDaysFromToday, claimAdjournmentItems, compareOrderLines, costsItem, formatOrderDate, HEARING_FORMAT_WORDING, listedForHearingItem, outrightPossessionItems, suspendedPossessionItems, transferToHighCourtItems, withoutInsertedClauseMarker } from './hearingAndOrdersUtils.action';
import { AdjournmentDetails, ApplicationSelection, ClaimAdjournmentInput, CommonOrderSelections, CostsSelection, DateEntry, ExpectedLine, ListedForHearingDetails, ORDINALS, OutrightPossessionInput, OutrightPossessionSelection, POSSESSION_LIST_OPTION, SuspendedPossessionInput, SuspendedPossessionSelection, TimeEstimate } from './hearingsAndOrder.constants';
import { performAction, performValidation } from '@utils/controller-hearingsAndOrders';
import { resolveLdFlagged, whenLdFlag, LD_FLAGS } from '../launchDarkly.action';
export let addressInfo: { buildingStreet: string; addressLine2: string; townCity: string; country: string; engOrWalPostcode: string; };

export let allPartyDetails: string[] = [];
/** Each order-type tab's label -> the id of its panel on the Make an order page. */
const ORDER_TYPE_PANEL_IDS: Record<string, string> = {
  [makeAnOrder.outrightPossessionTab]: 'tab-outright',
  [makeAnOrder.suspendedPossessionTab]: 'tab-suspended',
  [makeAnOrder.adjournmentTab]: 'tab-adjournment',
  [makeAnOrder.strikeOutTab]: 'tab-strike-out',
};
let applicationSelections: ApplicationSelection[] = [];
let commonOrderSelections: CommonOrderSelections = {};
// Snapshot of the order text the judge sent, used to check the caseworker's review page
let sentOrder: { paragraphs: string[]; orders: string[] } | undefined;
// The tab the caseworker's order review opened in, carried from reviewOrderAndValidate to recordAndIssueOrder
let orderReviewPage: Page | undefined;
// The judge's selections behind the sent order, kept for the caseworker's "About this order" summary
let sentSelections: { applications: ApplicationSelection[]; common: CommonOrderSelections } | undefined;
// The caseworker's answers on Record and issue, checked again on Check your answers
let issueAnswers: Record<string, string> | undefined;


export class HearingsAndOrdersAction implements IAction {
  async execute(page: Page, action: string, fieldName: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['navigateToSummaryPage', () => this.navigateToSummaryPage(page)],
      ['selectAnEvent', () => this.selectAnEvent(fieldName as actionRecord)],
      ['getAddressInfo', () => this.getAddressInfo(fieldName as actionRecord)],
      ['getAllPartyDetails', () => this.getAllPartyDetails(fieldName as actionRecord)],
      ['makeAnOrderRecitalSection', () => this.makeAnOrderRecitalSection(fieldName as any)],
      ['makeAnOrderApplicationsSection', () => this.makeAnOrderApplicationsSection(page, fieldName as any)],
      ['makeAnOrderClaimSection', () => this.makeAnOrderClaimSection(page, fieldName as any)],
      ['makeAnOrderSuspendedPossession', () => this.makeAnOrderSuspendedPossession(page, fieldName as any)],
      ['makeAnOrderOutrightPossession', () => this.makeAnOrderOutrightPossession(page, fieldName as any)],
      ['makeAnOrderStrikeOut', () => this.makeAnOrderStrikeOut(page, fieldName as actionRecord)],
      ['makeAnOrderCostsSection', () => this.makeAnOrderCostsSection(page, fieldName as any)],
      ['makeAnOrderNoticeSection', () => this.makeAnOrderNoticeSection(page, fieldName as any)],
      ['makeAnOrderStaffMessage', () => this.makeAnOrderStaffMessage(page, fieldName as actionRecord)],
      ['validateMakeAnOrderErrors', () => this.validateMakeAnOrderErrors(page, fieldName as actionRecord)],
      ['verifyAdjournmentAnswersRetained', () => this.verifyAdjournmentAnswersRetained(page, fieldName as actionRecord)],
      ['writeFreeformDecisionsInOrder', () => this.writeFreeformDecisionsInOrder(page)],
      ['validateOrderPreview', () => this.validateOrderPreview(page, fieldName as any)],
      ['verifySavedDraftOrderDetails', () => this.verifySavedDraftOrderDetails(page, fieldName as actionRecord)],
      ['makeAnOrderDetailsProvided', () => this.makeAnOrderDetailsProvided(fieldName as actionRecord)],
      ['confirmMakeJudicialOrder', () => this.confirmMakeJudicialOrder(fieldName as actionRecord)],
      ['inputErrorValidation', () => this.inputErrorValidation(page, fieldName as actionRecord)],
      ['assignTaskToMe', () => this.assignTaskToMe(page, fieldName as string)],
      ['reviewOrderAndValidate', () => this.reviewOrderAndValidate(page, fieldName as actionRecord)],
      ['recordAndIssueOrder', () => this.recordAndIssueOrder(page, (fieldName ?? {}) as actionRecord)],
      ['checkYourAnswersAndIssueOrder', () => this.checkYourAnswersAndIssueOrder(page, fieldName as actionRecord)],
      ['confirmOrderIssued', () => this.confirmOrderIssued(page, fieldName as actionRecord)],
    ]);


    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) {
      throw new Error(`No action found for '${action}'`);
    }
    await actionToPerform();

  }
  /**
   * Under parallel load the case details page can come back blank (no heading) or still loading,
   * and `.spinner-container` may not be attached yet, so waiting for it to detach proves nothing.
   * Wait for the Summary heading itself, reloading the page if it does not render in time.
   */
  private async navigateToSummaryPage(page: Page) {
    const summaryUrl = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;
    const maxAttempts = 3;

    await performAction('navigateToUrl', summaryUrl);
    for (let attempt = 1; attempt <= maxAttempts; attempt++) {
      await page.waitForURL(summaryUrl, { waitUntil: 'domcontentloaded', timeout: VERY_LONG_TIMEOUT }).catch(() => undefined);
      await page.waitForLoadState('load').catch(() => undefined);
      await waitForSpinner(page);
      if (await hasPageHeading(page, home.caseSummary, LONG_TIMEOUT)) {
        break;
      }
      if (attempt < maxAttempts) {
        console.warn(`[navigateToSummaryPage] "${home.caseSummary}" heading not rendered (attempt ${attempt}/${maxAttempts}); reloading the case page`);
        // A reload can land off the case page (e.g. a redirect); go back to the case URL directly
        await page.goto(summaryUrl, { waitUntil: 'domcontentloaded' }).catch(() => undefined);
      }
    }
    await performValidation('mainHeader', home.caseSummary);
  }

  private async selectAnEvent(event: actionRecord) {
    if (event.eventType === caseSummary.makeAnOrder) {
      // A new order: forget the selections of any order made earlier in this worker
      applicationSelections = [];
      commonOrderSelections = {};
    }
    await performAction('select', caseSummary.nextStepEventList, event.eventType);
    await performAction('clickButton', caseSummary.go);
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
            if (item.index && validationArr.labelMulti) {
              await performAction('inputText', { textLabel: validationArr.label, index: item.index }, item.input);
              await performAction('inputText', { textLabel: validationArr.label1, index: item.index }, item.input2);
              await performAction('inputText', { textLabel: validationArr.labelMulti, index: item.index }, item.input1);
            } else if (item.index) {
              await performAction('inputText', { textLabel: validationArr.label, index: item.index }, item.input);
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

          default:
            throw new Error(`Validation type :"${validationArr.validationType}" is not valid`);
        }
      }
    }
    if (validationArr.buttonRemove) {
      await performAction('removeFile');
      await page.waitForTimeout(6000);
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
  };

  private async makeAnOrderDetailsProvided(orderData: actionRecord): Promise<void> {
    let submitPayLoad = orderData.submitPayload as Record<string, any>;
    const claimantName = submitPayLoad.claimantName;
    const firstName = submitPayLoad.defendant1.firstName;
    const lastName = submitPayLoad.defendant1.lastName;
    await performValidation('text', { elementType: 'paragraph', text: 'Case reference: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${addressInfo.buildingStreet}, ${addressInfo.addressLine2}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}, ${addressInfo.country}`
    });
    await performAction('check', makeAnOrder.recitalCheckBox);
    await performAction('inputText', orderData.label, orderData.recitalInput);
    await performAction('clickRadioButton', { question: orderData.question, option: orderData.option });
    await performAction('clickRadioButton', { question: orderData.question1, option: orderData.option1 });
    await performAction('check', { question: orderData.question2, option: orderData.option2 });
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
          const attendanceRow = page.locator('[data-attendance-row]').filter({ has: page.getByText(item.inputRadioQuestion, { exact: true }) });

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
              { question: item.inputRadioQuestion },
              { expected: item.expectedAnswer }
            );
          }
          break;
        }
        case 'inputText': {
          await performValidation(
            'validateInputTextValues',
            { textLabel: item.inputTextLabel, locatorType: item.locatorType },
            { expected: item.expectedAnswer }
          );
          break;
        }

        case 'checkBox': {
          await performValidation(
            'validateCheckBoxSelection',
            { question: item.inputCheckBoxQuestion, locatorType: item.locatorType },
            { expected: item.expectedAnswer },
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
      .getByRole('textbox', { name: 'Order', exact: true })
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

  private async makeAnOrderRecitalSection(recitalData: actionRecord): Promise<void> {
    let submitPayLoad = recitalData.submitPayload as Record<string, any>;

    await this.validateCaseDetails(submitPayLoad)
    await performAction('check', recitalData.recitalCheckBox);
    commonOrderSelections.claimRecital = recitalData.recitalInput as string
    await performAction('inputText', recitalData.textLabel, recitalData.recitalInput);
  }

  private async makeAnOrderApplicationsSection(page: Page, orderData: actionRecord): Promise<void> {
    let hearingDays;
    let timeEstimate;
    let hearingTime: string | undefined;
    let hearingFormat: string | undefined;

    await performAction('clickRadioButton', { question: orderData.question, option: orderData.option });

    const appDecision = orderData.option as string;
    // Which defendant made this application: the order names it after them ("the Second Defendant's application")
    const defendantIndex = Number(orderData.defendantIndex ?? orderData.index ?? applicationSelections.length);

    const adjournType = makeAnOrder.adjournTypeHiddenOptions[Math.floor(Math.random() * makeAnOrder.adjournTypeHiddenOptions.length)];
    const listedForHearing = makeAnOrder.listedForHearingHiddenOptions[Math.floor(Math.random() * makeAnOrder.listedForHearingHiddenOptions.length)];


    switch (appDecision) {
      case 'Adjourned':
        await this.clickAppRadio(page, orderData.appType as string, makeAnOrder.adjournmentTypeHiddenQuestion, adjournType);
        if (adjournType !== 'Adjourned generally') {
          hearingDays = await this.selectHearingORAdjournDates(page, 'Next available possession list after', orderData.appType as string, 14);
          timeEstimate = await this.selectTimeEstimate(page, orderData.appType as string);
          hearingFormat = await this.selectHearingFormat(page, orderData.appType as string);
        }
        applicationSelections.push({
          appType: orderData.appType as string,
          defendantIndex,
          decision: appDecision,
          hearingDays,
          timeEstimate,
          hearingFormat,
        });
        break;
      case 'Listed for a hearing':
        await this.clickAppRadio(page, orderData.appType as string, makeAnOrder.whenIsTheHearingQuestion, listedForHearing);
        hearingDays = await this.selectHearingORAdjournDates(page, listedForHearing, orderData.appType as string, 28);
              
        if (listedForHearing === 'Specific date') {
          hearingTime = await this.enterTimeOfHearing(page, orderData.appType as string);
        }
        timeEstimate = await this.selectTimeEstimate(page, orderData.appType as string);
        applicationSelections.push({
          appType: orderData.appType as string,
          defendantIndex,
          decision: appDecision,
          hearingDays,
          timeEstimate,
          listedForHearing,
          hearingTime,
        });
        break;

      case 'Freeform':
        // A freeform decision generates no wording: the judge writes it in the order (writeFreeformDecisionsInOrder)
        applicationSelections.push({
          appType: orderData.appType as string,
          defendantIndex,
          decision: appDecision,
          freeformWording: (orderData.freeformWording as string | undefined)
            ?? `The ${defendantLabel(defendantIndex)}'s application dated ${getCurrentDate()} is decided as follows: ${generateRandomString(20)}.`,
        });
        break;

      default:
        // Dismissed / Struck out / Not dealt with: no extra fields, but the decision still drives the preview
        applicationSelections.push({
          appType: orderData.appType as string,
          defendantIndex,
          decision: appDecision,
        });
        break;
    }
  }

  /**
   * Makes an order on the claim from the given order-type tab. For the Adjournment tab, `adjournment`
   * (a ClaimAdjournmentInput) says what to enter; omitted, the claim is adjourned generally with no conditions.
   * `submitPayload` gives the number of defendants, which changes the order wording.
   */
  private async makeAnOrderClaimSection(page: Page, claimData: actionRecord): Promise<void> {
    // "Do you wish to make an order on the main claim?" is only asked when the case has applications;
    // without any, the claim's tabs are shown straight away
    if (claimData.question) {
      await performAction('check', { question: claimData.question, option: claimData.option });
    }
    await page.getByRole('tab', { name: claimData.decision as string }).click();
    // "What is adjourned" is only asked on a case with an open counterclaim
    const whatIsAdjourned = page.locator('#tab-adjournment').getByRole('group', { name: claimData.adjournQuestion as string });
    const subjects: string[] = [];
    if (claimData.adjournQuestion && await whatIsAdjourned.isVisible()) {
      await whatIsAdjourned.getByRole('checkbox', { name: claimData.adjournOption as string, exact: true }).check();
      subjects.push((claimData.adjournOption as string).toLowerCase());
    }
    const input = (claimData.adjournment as unknown as ClaimAdjournmentInput | undefined)
      ?? { type: 'Adjourned generally', currentRent: false };
    const dates = await this.fillClaimAdjournment(page, input);

    const payLoad = (claimData.submitPayload ?? {}) as Record<string, any>;
    const defendants = 1 + (payLoad.addAnotherDefendant === 'YES' ? (payLoad.additionalDefendants?.length ?? 0) : 0);
    commonOrderSelections.claimDecision = claimData.decision as string;
    commonOrderSelections.claimAdjournment = { input, dates, defendants, subjects };
  }

  /** Fills the claim's Adjournment tab and returns each date entered, keyed by its field id, as the order words it. */
  private async fillClaimAdjournment(page: Page, input: ClaimAdjournmentInput): Promise<Record<string, string>> {
    const tab = page.locator('#tab-adjournment');
    const dates: Record<string, string> = {};
    const fillDate = async (id: string, entry: DateEntry) => { dates[id] = await this.fillAdjournmentDate(tab, id, entry); };

    // Adjournment type: both options offered
    for (const option of makeAnOrder.adjournTypeHiddenOptions) {
      await expect(tab.getByRole('radio', { name: option, exact: true })).toBeVisible();
    }
    await tab.getByRole('radio', { name: input.type, exact: true }).check();

    if (input.type === 'Adjourned for further hearing') {
      const conditions = tab.getByRole('group', { name: makeAnOrder.furtherHearingConditionsQuestion });
      for (const option of makeAnOrder.furtherHearingConditionOptions) {
        await expect(conditions.getByRole('radio', { name: option, exact: true })).toBeVisible();
      }
      // Hearing format: In person is chosen by default, and can be changed
      const format = tab.getByRole('group', { name: makeAnOrder.hearingFormatQuestion, exact: true });
      await expect(format.getByRole('radio', { name: makeAnOrder.defaultHearingFormat, exact: true })).toBeChecked();

      if (input.when) {
        await conditions.getByRole('radio', { name: input.when, exact: true }).check();
        if (input.date) await fillDate(ADJ_DATE_IDS.hearing(input.when), input.date);
      }
      if (input.time) {
        await tab.locator('#adj-specific-time').fill(input.time);
      }
      if (input.timeEstimate) {
        await tab.locator('#adj-time-estimate-days').fill(input.timeEstimate.days);
        await tab.locator('#adj-time-estimate-hours').fill(input.timeEstimate.hours);
        await tab.locator('#adj-time-estimate-minutes').fill(input.timeEstimate.minutes);
      }
      if (input.hearingFormat) {
        await format.getByRole('radio', { name: input.hearingFormat, exact: true }).check();
      }
      for (const direction of input.directions ?? []) {
        await tab.getByRole('checkbox', { name: direction.option, exact: true }).check();
        if (direction.date) await fillDate(ADJ_DATE_IDS.direction(direction.option), direction.date);
      }
      return dates;
    }

    // Adjourned generally: every condition is optional
    await tab.getByRole('checkbox', { name: makeAnOrder.currentRentCheckBox, exact: true }).setChecked(input.currentRent ?? true);
    if (input.oneOff) {
      await tab.getByRole('checkbox', { name: makeAnOrder.oneOffPaymentCheckBox, exact: true }).check();
      if (input.oneOff.amount !== undefined) await tab.locator('#adj-gen-oneoff-amount').fill(input.oneOff.amount);
      if (input.oneOff.date) await fillDate(ADJ_DATE_IDS.oneOff, input.oneOff.date);
    }
    if (input.regular) {
      await tab.getByRole('checkbox', { name: makeAnOrder.regularPaymentsCheckBox, exact: true }).check();
      if (input.regular.amount !== undefined) await tab.locator('#adj-gen-instalment-amount').fill(input.regular.amount);
      const frequency = tab.locator('#adj-gen-instalment-frequency');
      for (const option of makeAnOrder.paymentFrequencyOptions) {
        await expect(frequency.locator('option', { hasText: option })).toHaveCount(1);
      }
      if (input.regular.frequency) await frequency.selectOption({ label: input.regular.frequency });
      if (input.regular.date) await fillDate(ADJ_DATE_IDS.regular, input.regular.date);
    }
    if (input.restore) {
      await tab.getByRole('checkbox', { name: makeAnOrder.struckOutCheckBox, exact: true }).check();
      if (input.restore.date) await fillDate(ADJ_DATE_IDS.restore, input.restore.date);
    }
    return dates;
  }

  /**
   * Fills one Day/Month/Year date on the Adjournment tab, from a 14/28/42 day pill or typed in, and returns it as the
   * order words it ("1 October 2026"). The field starts empty; a pill fills today plus that many calendar days.
   */
  private async fillAdjournmentDate(container: Locator, id: string, entry: DateEntry): Promise<string> {
    const day = container.locator(`#${id}-day`);
    const month = container.locator(`#${id}-month`);
    const year = container.locator(`#${id}-year`);
    let expected: { day: string; month: string; year: string };
    if ('pillDays' in entry) {
      await expect(day, `${id} should start empty`).toHaveValue('');
      const pills = container.locator(`#${id}-pills`);
      for (const days of makeAnOrder.datePillDays) {
        await expect(pills.getByRole('button', { name: `${days} days` })).toBeVisible();
      }
      await pills.getByRole('button', { name: `${entry.pillDays} days` }).click();
      expected = calendarDaysFromToday(entry.pillDays);
      // Calendar days: weekends and bank holidays are not skipped
      await expect(day).toHaveValue(new RegExp(`^0?${expected.day}$`));
      await expect(month).toHaveValue(new RegExp(`^0?${expected.month}$`));
      await expect(year).toHaveValue(expected.year);
    } else {
      expected = entry;
      await day.fill(entry.day);
      await month.fill(entry.month);
      await year.fill(entry.year);
    }
    return formatOrderDate(expected.day, expected.month, expected.year);
  }

  /** Ticks "Staff message" and enters the message. It goes to court staff, not into the order. */
  private async makeAnOrderStaffMessage(page: Page, data: actionRecord): Promise<void> {
    await page.getByRole('checkbox', { name: makeAnOrder.staffMessageCheckBox, exact: true }).check();
    const text = page.locator('#staff-message-text');
    await expect(text).toBeVisible();
    await text.fill(String(data.message ?? ''));
  }

  /**
   * Clicks "Send order to caseworker for review" and checks the page comes back with the expected errors, each in the
   * error summary and next to its field. `absent` lists messages that must not be shown.
   */
  private async validateMakeAnOrderErrors(page: Page, data: actionRecord): Promise<void> {
    const expected = (data.expected as string[]) ?? [];
    const absent = (data.absent as string[]) ?? [];
    await page.locator('#submit-order-for-review').click();
    const summary = page.locator('#make-order-error-summary');
    await expect(summary).toBeVisible({ timeout: LONG_TIMEOUT });
    await expect(summary).toContainText(makeAnOrder.errorSummaryHeader);
    for (const message of expected) {
      await expect(summary.getByRole('link', { name: message, exact: true }), `"${message}" in the error summary`).toBeVisible();
      await expect(page.locator('.govuk-error-message').filter({ hasText: message }).first(), `"${message}" next to its field`).toBeAttached();
    }
    for (const message of absent) {
      await expect(summary.getByRole('link', { name: message, exact: true }), `"${message}" should not be shown`).toHaveCount(0);
    }
    // The page reloads with the answers kept; reopen the order-type tab (Adjournment unless named) for the next step
    if (data.reopenTab !== false) {
      const tabName = typeof data.reopenTab === 'string' ? data.reopenTab : makeAnOrder.adjournmentTab;
      await page.getByRole('tab', { name: tabName, exact: true }).click();
    }
  }

  /**
   * Checks the Adjournment tab keeps what the judge entered when a ticked condition is unticked and ticked again, and
   * when they move to another order-type tab and back.
   */
  private async verifyAdjournmentAnswersRetained(page: Page, data: actionRecord): Promise<void> {
    const tabName = (data.tab as string) ?? makeAnOrder.adjournmentTab;
    const tab = page.locator(`#${ORDER_TYPE_PANEL_IDS[tabName]}`);
    const snapshot = () => tab.locator('input, select, textarea').evaluateAll(els =>
      els.map(el => {
        const f = el as HTMLInputElement;
        return `${f.name || f.id}=${f.type === 'radio' || f.type === 'checkbox' ? `${f.value}:${f.checked}` : f.value}`;
      }));
    const before = await snapshot();

    if (data.checkBox) {
      const box = tab.getByRole('checkbox', { name: data.checkBox as string, exact: true });
      await box.uncheck();
      await box.check();
      expect(await snapshot(), `Answers under "${data.checkBox}" should be kept after unticking and ticking it again`).toEqual(before);
    }

    await page.getByRole('tab', { name: (data.otherTab as string) ?? makeAnOrder.suspendedPossessionTab, exact: true }).click();
    await expect(tab).toBeHidden();
    await page.getByRole('tab', { name: tabName, exact: true }).click();
    await expect(tab).toBeVisible();
    expect(await snapshot(), `${tabName} answers should be kept after moving to another tab and back`).toEqual(before);
  }

  /**
   * Ticks Costs and chooses a costs order. `amount` fills the amount a fixed or summarily assessed costs order asks for;
   * `sameTerms` answers "Suspended on the same terms as the possession order", which only a suspended order asks
   * when the defendant pays the claimant's costs, ticked by default.
   */
  private async makeAnOrderCostsSection(page: Page, costsData: actionRecord): Promise<void> {
    const option = costsData.option as string;
    await performAction('check', makeAnOrder.costCheckBox);
    await performAction('clickRadioButton', { question: costsData.question, option });
    const costs: CostsSelection = { option };
    const otherData = CaseManagementCommonUtils.generateRandomString(makeAnOrder.costOrderHiddenTextInput);
    if (option === 'Other') {
      await performAction('inputText', makeAnOrder.costOrderHiddenTextLabel, otherData);
      commonOrderSelections.costOrderText = otherData;
      costs.otherText = otherData;
    };
    if (costsData.amount !== undefined) {
      const amount = page.getByRole('textbox', { name: makeAnOrder.costsAmountLabels[option], exact: true }).filter({ visible: true });
      await amount.fill(String(costsData.amount));
      costs.amount = String(costsData.amount);
    }
    const sameTerms = page.getByRole('checkbox', { name: makeAnOrder.costsSameTermsCheckBox, exact: true });
    if (costsData.sameTerms !== undefined) {
      await expect(sameTerms, `"${makeAnOrder.costsSameTermsCheckBox}" should be asked`).toBeVisible();
      await expect(sameTerms, `"${makeAnOrder.costsSameTermsCheckBox}" should be ticked by default`).toBeChecked();
      await sameTerms.setChecked(Boolean(costsData.sameTerms));
      costs.sameTerms = Boolean(costsData.sameTerms);
    }
    commonOrderSelections.costs = costs;
    commonOrderSelections.costsDecision = option === 'No order as to costs' ? `No order for costs.` : option;
  }

  /**
   * Makes a suspended possession order on the claim from its Suspended possession tab (HDPI-7447). Checks the tab's
   * defaults as it goes: "Possession by" is filled with the +14 day quick date, the time is optional, payment dates
   * start empty with 14/28/42 day quick dates, and the frequency offers weekly, fortnightly or monthly.
   */
  private async makeAnOrderSuspendedPossession(page: Page, data: actionRecord): Promise<void> {
    const input = (data.suspended ?? {}) as unknown as SuspendedPossessionInput;
    const tab = page.locator(`#${ORDER_TYPE_PANEL_IDS[makeAnOrder.suspendedPossessionTab]}`);
    const firstVisit = !commonOrderSelections.suspendedPossession;

    if (firstVisit) {
      await performAction('check', { question: makeAnOrder.makeAnOrderOnTheClaimQuestion, option: makeAnOrder.claimOrderRadioOption });
    }
    await page.getByRole('tab', { name: makeAnOrder.suspendedPossessionTab, exact: true }).click();
    await expect(tab).toBeVisible();
    await expect(tab.getByRole('heading', { name: makeAnOrder.suspendedPossessionHeader, exact: true })).toBeVisible();

    const payLoad = (data.submitPayload ?? {}) as Record<string, any>;
    const state: SuspendedPossessionSelection = commonOrderSelections.suspendedPossession ?? {
      possessionByDate: '',
      moneyClaimAdjourned: false,
      warrantOnNotice: false,
      defendants: 1 + (payLoad.addAnotherDefendant === 'YES' ? (payLoad.additionalDefendants?.length ?? 0) : 0),
    };

    // Possession by: the +14 day quick date is filled in when the tab opens (from the hearing, or today without one)
    const byId = 'suspended-by-date';
    const by = this.possessionByDate(tab, byId);
    if (firstVisit) {
      await by.expectDefault();
      state.possessionByDate = await this.readDate(tab, byId);
    }
    if (input.checkPossessionByPills) {
      await by.checkPills();
    }
    if (input.possessionBy === 'clear') {
      await by.clear();
    } else if (input.possessionBy) {
      await by.enter(input.possessionBy);
      state.possessionByDate = await this.readDate(tab, byId);
    }

    // Time (optional), with 16:00 as the example
    const time = tab.getByRole('textbox', { name: makeAnOrder.possessionByTimeLabel, exact: true });
    if (firstVisit) {
      await expect(time).toBeVisible();
      await expect(tab.getByText(makeAnOrder.possessionByTimeHint, { exact: true })).toBeVisible();
    }
    if (input.time !== undefined) {
      await time.fill(input.time);
      state.time = input.time || undefined;
    }

    // Suspended on condition of: current rent plus any arrears, paid by a one-off payment, regular payments or both
    const conditions = tab.getByRole('group', { name: makeAnOrder.suspendedOnConditionOfLegend });
    if (input.arrears !== undefined) {
      await conditions.getByRole('textbox', { name: makeAnOrder.arrearsLabel, exact: true }).fill(input.arrears);
      state.arrears = input.arrears || undefined;
    }
    const paymentDates: Record<string, string> = {};
    const fillDate = async (id: string, entry: DateEntry) => { paymentDates[id] = await this.fillAdjournmentDate(tab, id, entry); };
    if (input.oneOff !== undefined) {
      const box = conditions.getByRole('checkbox', { name: makeAnOrder.oneOffPaymentCheckBox, exact: true });
      if (input.oneOff === false) {
        await box.uncheck();
        state.oneOff = undefined;
      } else {
        await box.check();
        if (input.oneOff.amount !== undefined) await tab.locator('#suspended-oneoff-amount').fill(input.oneOff.amount);
        if (input.oneOff.date) await fillDate('suspended-oneoff-date', input.oneOff.date);
        state.oneOff = {
          amount: input.oneOff.amount ?? state.oneOff?.amount ?? '',
          date: paymentDates['suspended-oneoff-date'] ?? state.oneOff?.date ?? '',
        };
      }
    }
    if (input.instalments !== undefined) {
      const box = conditions.getByRole('checkbox', { name: makeAnOrder.regularPaymentsCheckBox, exact: true });
      if (input.instalments === false) {
        await box.uncheck();
        state.instalments = undefined;
      } else {
        await box.check();
        if (input.instalments.amount !== undefined) await tab.locator('#suspended-instalment-amount').fill(input.instalments.amount);
        const frequency = tab.getByRole('combobox', { name: makeAnOrder.paymentFrequencyLabel, exact: true });
        await expect(frequency.locator('option')).toHaveText(makeAnOrder.paymentFrequencyOptions);
        if (!state.instalments) {
          await expect(frequency.locator('option:checked')).toHaveText(makeAnOrder.defaultPaymentFrequency);
        }
        if (input.instalments.frequency) await frequency.selectOption({ label: input.instalments.frequency });
        if (input.instalments.date) await fillDate('suspended-instalment-date', input.instalments.date);
        state.instalments = {
          amount: input.instalments.amount ?? state.instalments?.amount ?? '',
          frequency: input.instalments.frequency ?? state.instalments?.frequency ?? makeAnOrder.defaultPaymentFrequency,
          date: paymentDates['suspended-instalment-date'] ?? state.instalments?.date ?? '',
        };
      }
    }

    // Additional orders: a money judgment for the arrears and the money claim adjourned are alternatives
    const additional = tab.getByRole('group', { name: makeAnOrder.suspendedAdditionalOrdersLegend, exact: true });
    const judgment = additional.getByRole('checkbox', { name: makeAnOrder.moneyJudgmentForArrearsCheckBox, exact: true });
    const adjourned = additional.getByRole('checkbox', { name: makeAnOrder.moneyClaimAdjournedCheckBox, exact: true });
    const sameTerms = additional.getByRole('checkbox', { name: makeAnOrder.moneyJudgmentSameTermsCheckBox, exact: true });
    if (input.checkMoneyOptionsExclusive) {
      await judgment.check();
      await adjourned.check();
      await expect(judgment, 'Choosing the money claim adjourned should clear the money judgment').not.toBeChecked();
      await judgment.check();
      await expect(adjourned, 'Choosing the money judgment should clear the money claim adjourned').not.toBeChecked();
      await judgment.uncheck();
    }
    if (input.moneyClaimAdjourned !== undefined) {
      await adjourned.setChecked(input.moneyClaimAdjourned);
      state.moneyClaimAdjourned = input.moneyClaimAdjourned;
      if (input.moneyClaimAdjourned) state.moneyJudgment = undefined;
    }
    if (input.moneyJudgment !== undefined) {
      if (input.moneyJudgment === false) {
        await judgment.uncheck();
        state.moneyJudgment = undefined;
      } else {
        await judgment.check();
        await expect(sameTerms).toBeEnabled();
        if (!state.moneyJudgment) {
          await expect(sameTerms, `"${makeAnOrder.moneyJudgmentSameTermsCheckBox}" should be ticked by default`).toBeChecked();
        }
        if (input.moneyJudgment.sameTerms !== undefined) await sameTerms.setChecked(input.moneyJudgment.sameTerms);
        state.moneyJudgment = { sameTerms: input.moneyJudgment.sameTerms ?? state.moneyJudgment?.sameTerms ?? true };
        state.moneyClaimAdjourned = false;
      }
    }
    if (input.warrantOnNotice !== undefined) {
      await additional.getByRole('checkbox', { name: makeAnOrder.warrantOnNoticeCheckBox, exact: true }).setChecked(input.warrantOnNotice);
      state.warrantOnNotice = input.warrantOnNotice;
    }

    if (input.transferToHighCourt !== undefined) {
      await this.setTransferToHighCourt(page, input.transferToHighCourt);
    }

    commonOrderSelections.claimDecision = makeAnOrder.suspendedPossessionTab;
    commonOrderSelections.suspendedPossession = state;
  }

  /**
   * The "Possession by" / "Possession on or before" date of a possession tab: Day/Month/Year with +14/+28/+42 day quick
   * dates counted from the hearing (today without one), +14 days chosen by default.
   */
  private possessionByDate(container: Locator, id: string) {
    const day = container.locator(`#${id}-day`);
    const month = container.locator(`#${id}-month`);
    const year = container.locator(`#${id}-year`);
    const pills = container.locator(`#${id}-pills`);
    const expectDate = async (expected: { day: string; month: string; year: string }) => {
      await expect(day).toHaveValue(new RegExp(`^0?${expected.day}$`));
      await expect(month).toHaveValue(new RegExp(`^0?${expected.month}$`));
      await expect(year).toHaveValue(expected.year);
    };
    const typeDate = async (d: { day: string; month: string; year: string }) => {
      await day.fill(d.day);
      await month.fill(d.month);
      await year.fill(d.year);
      // A typed date is the judge's own: no quick date stays selected
      await expect(pills).not.toHaveAttribute('data-quick-days');
      await expectDate(d);
    };
    const clickPill = async (days: number) => {
      await pills.getByRole('button', { name: new RegExp(`^${days} days`) }).click();
      await expect(pills).toHaveAttribute('data-quick-days', String(days));
      // Calendar days: weekends and bank holidays are not skipped
      await expectDate(calendarDaysFromToday(days));
    };
    return {
      expectDefault: async () => {
        await expect(pills).toHaveAttribute('data-quick-days', String(makeAnOrder.possessionByDatePillDays));
        await expectDate(calendarDaysFromToday(makeAnOrder.possessionByDatePillDays));
      },
      checkPills: async () => {
        for (const days of makeAnOrder.datePillDays) {
          await clickPill(days);
        }
        // A historic date, today's date and a future date can all be typed in
        for (const offset of [-30, 0, 60]) {
          await typeDate(calendarDaysFromToday(offset));
        }
      },
      enter: async (entry: DateEntry) => {
        if ('pillDays' in entry) await clickPill(entry.pillDays);
        else await typeDate(entry);
      },
      clear: async () => {
        await day.fill('');
        await month.fill('');
        await year.fill('');
      },
    };
  }

  /** Transfer to the High Court is asked under Enforcement, below the tabs, whatever the order type. */
  private async setTransferToHighCourt(page: Page, transferToHighCourt: false | { limitToBailiffsFees?: boolean }): Promise<void> {
    const transfer = page.getByRole('checkbox', { name: makeAnOrder.transferToTheHighCourtCheckBox, exact: true });
    if (transferToHighCourt === false) {
      await transfer.uncheck();
      commonOrderSelections.transferToHighCourt = undefined;
      return;
    }
    await transfer.check();
    const limit = Boolean(transferToHighCourt.limitToBailiffsFees);
    await page.getByRole('checkbox', { name: makeAnOrder.limitCostsToBailiffsFeesCheckBox, exact: true }).setChecked(limit);
    commonOrderSelections.transferToHighCourt = { limitToBailiffsFees: limit };
  }

  /**
   * Makes an outright possession order on the claim from its Outright possession tab (HDPI-7447). Checks the tab's
   * defaults and the fields each answer reveals as it goes: "Possession on or before" is filled with the +14 day quick
   * date, the time is optional, grounds details are optional, money judgment and damages dates start empty with
   * 14/28/42 day quick dates, and the payment frequency offers weekly, fortnightly or monthly, monthly by default.
   */
  private async makeAnOrderOutrightPossession(page: Page, data: actionRecord): Promise<void> {
    const input = (data.outright ?? {}) as unknown as OutrightPossessionInput;
    const tabName = makeAnOrder.outrightPossessionTab;
    const tab = page.locator(`#${ORDER_TYPE_PANEL_IDS[tabName]}`);
    const firstVisit = !commonOrderSelections.outrightPossession;

    if (firstVisit) {
      await performAction('check', { question: makeAnOrder.makeAnOrderOnTheClaimQuestion, option: makeAnOrder.claimOrderRadioOption });
      if (input.checkDefaultTab) {
        // Outright possession is the order type open when the claim's order types are first shown
        //await expect(page.getByRole('tab', { name: tabName, exact: true }), `"${tabName}" should be selected by default`).toHaveAttribute('aria-selected', 'true');
        //await expect(tab).toBeVisible();
      }
    }
    await page.getByRole('tab', { name: tabName, exact: true }).click();
    await expect(tab).toBeVisible();
    await expect(tab.getByRole('heading', { name: makeAnOrder.outrightPossessionHeader, exact: true })).toBeVisible();

    const payLoad = (data.submitPayload ?? {}) as Record<string, any>;
    const state: OutrightPossessionSelection = commonOrderSelections.outrightPossession ?? {
      defendants: 1 + (payLoad.addAnotherDefendant === 'YES' ? (payLoad.additionalDefendants?.length ?? 0) : 0),
    };

    // Possession: forthwith or on or before a date, both offered and neither chosen on a new order
    const possession = tab.getByRole('group', { name: makeAnOrder.possessionLabel, exact: true });
    const grounds = tab.getByRole('group', { name: makeAnOrder.groundsLabel, exact: true });
    if (firstVisit) {
      for (const option of makeAnOrder.possessionOptions) {
        await expect(possession.getByRole('radio', { name: option, exact: true })).not.toBeChecked();
      }
      for (const option of makeAnOrder.groundsOptions) {
        await expect(grounds.getByRole('radio', { name: option, exact: true })).not.toBeChecked();
      }
    }
    const byId = 'outright-by-date';
    const by = this.possessionByDate(tab, byId);
    if (input.possession === 'forthwith') {
      await possession.getByRole('radio', { name: makeAnOrder.forthwithRadioOption, exact: true }).check();
      state.possession = 'forthwith';
    } else if (input.possession) {
      await possession.getByRole('radio', { name: makeAnOrder.onOrBeforeRadioOption, exact: true }).check();
      state.possession = 'by';
      const time = tab.getByRole('textbox', { name: makeAnOrder.possessionByTimeLabel, exact: true });
      if (!state.possessionByDate) {
        // Shown for the first time: +14 days is chosen, and the optional time asked for
        await by.expectDefault();
        state.possessionByDate = await this.readDate(tab, byId);
        await expect(time).toBeVisible();
        await expect(tab.getByText(makeAnOrder.possessionByTimeHint, { exact: true })).toBeVisible();
      }
      if (input.possession.checkPills) {
        await by.checkPills();
      }
      if (input.possession.by && input.possession.by !== 'clear') {
        await by.enter(input.possession.by);
        state.possessionByDate = await this.readDate(tab, byId);
      }
      if (input.possession.time !== undefined) {
        await time.fill(input.possession.time);
        state.time = input.possession.time || undefined;
      }
    }

    // Grounds: mandatory or discretionary, with optional details of up to 100 characters
    if (input.grounds) {
      const details = tab.locator('#outright-grounds-details');
      if (input.grounds.type) {
        await grounds.getByRole('radio', { name: input.grounds.type, exact: true }).check();
        state.grounds = input.grounds.type.toLowerCase();
        await expect(details).toBeVisible();
      }
      if (input.grounds.details !== undefined) {
        await details.fill(input.grounds.details);
        state.groundsDetails = input.grounds.details || undefined;
      }
    }

    const box = (name: string) => tab.getByRole('checkbox', { name, exact: true });
    const additional = tab.getByRole('group', { name: makeAnOrder.outrightAdditionalOrdersLegend, exact: true });
    const fillDate = (id: string, entry: DateEntry) => this.fillAdjournmentDate(tab, id, entry);

    // Money judgment: a judgment for arrears (arrears, and optional interest), and how the sums must be paid
    if (input.moneyJudgment !== undefined) {
      const judgment = additional.getByRole('checkbox', { name: makeAnOrder.moneyJudgmentCheckBox, exact: true });
      if (input.moneyJudgment === false) {
        await judgment.uncheck();
        state.moneyJudgment = undefined;
      } else {
        await judgment.check();
        await expect(box(makeAnOrder.judgmentForArrearsCheckBox)).toBeVisible();
        await expect(box(makeAnOrder.aboveSumsPaidByCheckBox)).toBeVisible();
        const mj = state.moneyJudgment ?? {};

        const arrears = input.moneyJudgment.arrears;
        if (arrears === false) {
          await box(makeAnOrder.judgmentForArrearsCheckBox).uncheck();
          mj.arrears = undefined;
        } else if (arrears) {
          await box(makeAnOrder.judgmentForArrearsCheckBox).check();
          const arrearsField = tab.locator('#outright-mj-arrears');
          const interestField = tab.locator('#outright-mj-interest');
          await expect(arrearsField).toBeVisible();
          await expect(interestField).toBeVisible();
          if (arrears.arrears !== undefined) await arrearsField.fill(arrears.arrears);
          if (arrears.interest !== undefined) await interestField.fill(arrears.interest);
          mj.arrears = {
            arrears: arrears.arrears ?? mj.arrears?.arrears ?? '',
            interest: (arrears.interest ?? mj.arrears?.interest) || undefined,
          };
        }

        const paidBy = input.moneyJudgment.paidBy;
        if (paidBy === false) {
          await box(makeAnOrder.aboveSumsPaidByCheckBox).uncheck();
          mj.paidBy = undefined;
        } else if (paidBy) {
          await box(makeAnOrder.aboveSumsPaidByCheckBox).check();
          await expect(box(makeAnOrder.initialPaymentCheckBox)).toBeVisible();
          await expect(box(makeAnOrder.regularPaymentCheckBox)).toBeVisible();
          const plan = mj.paidBy ?? {};

          if (paidBy.initial === false) {
            await box(makeAnOrder.initialPaymentCheckBox).uncheck();
            plan.initial = undefined;
          } else if (paidBy.initial) {
            await box(makeAnOrder.initialPaymentCheckBox).check();
            const amountField = tab.locator('#outright-mj-lump-amount');
            await expect(amountField).toBeVisible();
            await expect(box(makeAnOrder.balanceByCheckBox)).toBeVisible();
            if (paidBy.initial.amount !== undefined) await amountField.fill(paidBy.initial.amount);
            const date = paidBy.initial.date ? await fillDate('outright-mj-lump-date', paidBy.initial.date) : undefined;
            let balanceDate = plan.initial?.balanceDate;
            if (paidBy.initial.balance === false) {
              await box(makeAnOrder.balanceByCheckBox).uncheck();
              balanceDate = undefined;
            } else if (paidBy.initial.balance) {
              await box(makeAnOrder.balanceByCheckBox).check();
              await expect(tab.locator('#outright-mj-balance-date-day')).toBeVisible();
              if (paidBy.initial.balance.date) balanceDate = await fillDate('outright-mj-balance-date', paidBy.initial.balance.date);
            }
            plan.initial = {
              amount: paidBy.initial.amount ?? plan.initial?.amount ?? '',
              date: date ?? plan.initial?.date ?? '',
              balanceDate,
            };
          }

          if (paidBy.regular === false) {
            await box(makeAnOrder.regularPaymentCheckBox).uncheck();
            plan.regular = undefined;
          } else if (paidBy.regular) {
            await box(makeAnOrder.regularPaymentCheckBox).check();
            const amountField = tab.locator('#outright-mj-inst-amount');
            const frequency = tab.locator('#outright-mj-inst-freq');
            await expect(amountField).toBeVisible();
            await expect(frequency.locator('option')).toHaveText(makeAnOrder.paymentFrequencyOptions);
            if (!plan.regular) {
              await expect(frequency.locator('option:checked')).toHaveText(makeAnOrder.defaultPaymentFrequency);
            }
            if (paidBy.regular.amount !== undefined) await amountField.fill(paidBy.regular.amount);
            if (paidBy.regular.frequency) await frequency.selectOption({ label: paidBy.regular.frequency });
            const date = paidBy.regular.date ? await fillDate('outright-mj-inst-date', paidBy.regular.date) : undefined;
            plan.regular = {
              amount: paidBy.regular.amount ?? plan.regular?.amount ?? '',
              frequency: paidBy.regular.frequency ?? plan.regular?.frequency ?? makeAnOrder.defaultPaymentFrequency,
              date: date ?? plan.regular?.date ?? '',
            };
          }
          mj.paidBy = plan;
        }
        state.moneyJudgment = mj;
      }
    }

    // Damages for unlawful occupation: a daily rate from a date
    if (input.useOccupation !== undefined) {
      const damages = additional.getByRole('checkbox', { name: makeAnOrder.damagesForUnlawfulCheckBox, exact: true });
      if (input.useOccupation === false) {
        await damages.uncheck();
        state.useOccupation = undefined;
      } else {
        await damages.check();
        const rate = tab.locator('#outright-use-occupation-rate');
        await expect(rate).toBeVisible();
        if (input.useOccupation.rate !== undefined) await rate.fill(input.useOccupation.rate);
        const from = input.useOccupation.from ? await fillDate('outright-use-occupation-from-date', input.useOccupation.from) : undefined;
        state.useOccupation = {
          rate: input.useOccupation.rate ?? state.useOccupation?.rate ?? '',
          from: from ?? state.useOccupation?.from ?? '',
        };
      }
    }

    if (input.transferToHighCourt !== undefined) {
      await this.setTransferToHighCourt(page, input.transferToHighCourt);
    }

    // Cleared last: ticking any box or radio fills an empty "on or before" date with the 14 day default again
    if (typeof input.possession === 'object' && input.possession.by === 'clear') {
      await by.clear();
    }

    commonOrderSelections.claimDecision = tabName;
    commonOrderSelections.outrightPossession = state;
  }

  /**
   * Makes the order on the claim from its Strike out/dismiss tab (HDPI-7447). `checkDefaults` checks the Claim box is
   * ticked by default with both outcomes offered and neither chosen. `claim` ticks the Claim box and chooses an outcome
   * ('' leaves the outcome unanswered); `claim: false` unticks the box.
   */
  private async makeAnOrderStrikeOut(page: Page, data: actionRecord): Promise<void> {
    const tabName = makeAnOrder.strikeOutTab;
    const tab = page.locator(`#${ORDER_TYPE_PANEL_IDS[tabName]}`);

    if (commonOrderSelections.claimDecision !== tabName) {
      await performAction('check', { question: makeAnOrder.makeAnOrderOnTheClaimQuestion, option: makeAnOrder.claimOrderRadioOption });
    }
    await page.getByRole('tab', { name: tabName, exact: true }).click();
    await expect(tab).toBeVisible();
    await expect(tab.getByRole('heading', { name: makeAnOrder.strikeOutHeader, exact: true })).toBeVisible();

    const claimBox = tab.getByRole('checkbox', { name: makeAnOrder.strikeOutClaimCheckBox, exact: true });
    if (data.checkDefaults) {
      await expect(claimBox, `"${makeAnOrder.strikeOutClaimCheckBox}" should be ticked by default`).toBeChecked();
      for (const option of makeAnOrder.strikeOutClaimOptions) {
        const radio = tab.getByRole('radio', { name: option, exact: true });
        await expect(radio, `"${option}" should be offered`).toBeVisible();
        await expect(radio, `"${option}" should not be chosen by default`).not.toBeChecked();
      }
    }

    if (data.claim === false) {
      await claimBox.uncheck();
      commonOrderSelections.strikeOutClaim = undefined;
    } else if (data.claim !== undefined) {
      await claimBox.check();
      const outcome = String(data.claim);
      if (outcome) {
        await tab.getByRole('radio', { name: outcome, exact: true }).check();
      }
      commonOrderSelections.strikeOutClaim = outcome || undefined;
    }
    commonOrderSelections.claimDecision = tabName;
  }

  /** A Day/Month/Year date field's value as the order words it, e.g. "7 January 2027". */
  private async readDate(container: Locator, id: string): Promise<string> {
    return formatOrderDate(
      await container.locator(`#${id}-day`).inputValue(),
      await container.locator(`#${id}-month`).inputValue(),
      await container.locator(`#${id}-year`).inputValue(),
    );
  }

  private async makeAnOrderNoticeSection(page: Page, noticeData: actionRecord): Promise<void> {
    await performAction('clickRadioButton', { question: noticeData.question, option: noticeData.option });
    let noticeDays: number | undefined;
    if (noticeData.option !== 'Neither') {
      const id = String(noticeData.option).includes('without') ? `without-notice-by-pills` : `own-initiative-by-pills`
      const dayOptions = [10, 14, 28];
      noticeDays = await this.appToBeMadeDate(page, id, dayOptions[Math.floor(Math.random() * dayOptions.length)]);
    }

    commonOrderSelections.noticeType = noticeData.option as string;
    commonOrderSelections.noticeDays = await getWorkingDate(noticeDays);
  }

  /**
   * Writes the judge's wording for each application decided "Freeform" into the order, as new paragraphs straight
   * after "IT IS ORDERED THAT:". The order cannot be sent without it: a freeform decision generates no wording.
   */
  private async writeFreeformDecisionsInOrder(page: Page): Promise<void> {
    const wordings = applicationSelections
      .filter(app => app.decision === 'Freeform' && app.freeformWording)
      .map(app => app.freeformWording as string);
    if (wordings.length === 0) {
      throw new Error('No application was decided "Freeform", so there is no wording to write in the order');
    }
    const editor = page.getByRole('textbox', { name: 'Order', exact: true });
    const orderedThat = editor.locator(':scope > p', { hasText: 'IT IS ORDERED THAT:' });
    await expect(orderedThat).toBeVisible();
    // Leaving the last form field answered (e.g. a date box) fires its "change", and the form re-renders the order
    // on change. If that happens on the click into the order, the cursor is moved off "IT IS ORDERED THAT:" and the
    // wording lands in the last numbered list. So leave the field first, letting the order re-render before the click.
    await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());

    // Docweave's Enter adds a new paragraph straight after the clause holding the cursor, wherever in it the cursor is
    // (other than its very start). So put the cursor inside "IT IS ORDERED THAT:" by clicking on "IS" (not at its very
    // start, where Enter would add the paragraph before it).
    // Don't press End to reach the line end: on macOS it moves to the end of the whole order.
    const cursorInOrderedThat = () =>
      orderedThat.evaluate(p => {
        const node = document.getSelection()?.anchorNode;
        return !!node && p.contains(node);
      });
    await expect(async () => {
      const box = await orderedThat.boundingBox();
      if (!box) {
        throw new Error('"IT IS ORDERED THAT:" has no position on the page to click');
      }
      await orderedThat.click({ position: { x: 40, y: box.height / 2 } });
      expect(await cursorInOrderedThat(), 'The cursor is not in "IT IS ORDERED THAT:"').toBe(true);
    }).toPass({ timeout: LONG_TIMEOUT });
    for (const wording of wordings) {
      await page.keyboard.press('Enter');
      await page.keyboard.type(wording);
    }
    for (const wording of wordings) {
      await expect(editor.locator(':scope > p', { hasText: wording })).toBeVisible();
    }
  }

  private async validateOrderPreview(page: Page, userData: actionRecord) {
    const editor = page.getByRole('textbox', { name: 'Order', exact: true });

    const expectedParagraphs = this.buildExpectedPreviewParagraphs(userData.judicialUser as actionRecord);
    const expectedOrders = await this.buildExpectedPreviewOrders(page);
    let errors: string[] = [];
    let captured: { paragraphs: string[]; orders: string[] } | undefined;
    // Selections are module-level: keep a copy for the caseworker's Check your answers, then
    // clear them so the next test in this worker starts clean
    sentSelections = { applications: [...applicationSelections], common: { ...commonOrderSelections } };
    issueAnswers = undefined;
    applicationSelections = [];
    commonOrderSelections = {};
    sentOrder = undefined;
    orderReviewPage = undefined;

    const outcome = await expect(async () => {
      // Reset each attempt so a failure before the comparison (e.g. editor not visible)
      // can't leave a stale empty error list that reads as a pass
      errors = [];
      captured = undefined;
      await expect(editor).toBeVisible();
      const actualParagraphs = (await editor.locator(':scope > p').allInnerTexts()).map(withoutInsertedClauseMarker);
      const actualOrders = (await editor.locator(':scope > ol > li').allInnerTexts()).map(withoutInsertedClauseMarker);

      errors = [
        ...compareOrderLines('Paragraph', expectedParagraphs, actualParagraphs.filter(t => normText(t))),
        ...compareOrderLines('Order', expectedOrders, actualOrders),
      ];
      captured = {
        paragraphs: actualParagraphs.map(normText).filter(Boolean),
        orders: actualOrders.map(normText),
      };
      expect(errors).toEqual([]);
    }).toPass({ timeout: LONG_TIMEOUT }).then(() => null, (e: unknown) => e);

    if (outcome && errors.length === 0) {
      // toPass failed for a reason other than a text mismatch: surface it instead of passing silently
      throw new Error(`Order preview could not be read: ${(outcome as Error).message ?? outcome}`);
    }

    if (errors.length > 0) {
      console.log(`\n❌ Order preview differences found: ${errors.length}`);
      for (const e of errors) {
        console.log('============================================================');
        console.log(`• ${e}`);
      }
      console.log(`\n**********  END OF FAILURE LIST. ***************`);
      throw new Error(`Order preview validation failed for ${errors.length} ${errors.length === 1 ? 'item' : 'items'}`);
    }
    console.log('\n✅ Order preview VALIDATION PASSED!\n');
    sentOrder = captured;

    await performAction('clickButton', makeAnOrder.sendOrder)


  }

  // Clicks a radio inside one application's block (e.g. "GA3: Adjourn the hearing"),
  // so the same question repeated in GA1/GA2 can't be matched instead.
  async clickAppRadio(page: Page, appType: string, question: string, option: string): Promise<void> {
    const radio = page
      .locator('.pcs-application')
      .filter({ has: page.locator(`h3:text-is("${appType}")`) })
      .locator(`legend:has-text("${question}")`)
      .locator('..')
      .getByRole('radio', { name: option, exact: true });
    await radio.check();
    await expect(radio).toBeChecked();
  }

  async selectHearingORAdjournDates(page: Page, option: string, appType: string, days: 14 | 28 | 42): Promise<number> {
    await page
      .locator('.pcs-application')
      .filter({
        has: page.locator(`h3:text-is("${appType}")`)
      })
      .locator('.pcs-option-row', { hasText: option })
      .getByRole('button', { name: `${days} days` })
      .click();
    return days
  }

  async enterTimeOfHearing(page: Page, appType: string): Promise<string> {
    const hours = Math.floor(Math.random() * 8) + 9; // 09–16
    const minutes = [0, 15, 30, 45][Math.floor(Math.random() * 4)];
    const time = `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`;
    await page
      .locator('.pcs-application')
      .filter({
        has: page.locator(`h3:text-is("${appType}")`)
      })
      .locator('.pcs-option-row', { hasText: 'Specific date' })
      .getByLabel(/Time of hearing/)
      .filter({ visible: true })
      .fill(time);
    if (hours === 12 && minutes === 0) {
      return 'Midday';
    }
    return `${hours < 12 ? hours : hours - 12}${hours < 12 ? 'am' : ''}`;
  }

  async selectTimeEstimate(page: Page, appType: string): Promise<{ days: string; hours: string; minutes: string }> {
    const app = page
      .locator('.pcs-application')
      .filter({
        has: page.locator(`h3:text-is("${appType}")`)
      })
    const timeEstimate = app.getByRole('group', {
      name: 'Time estimate',
    });
    let days = CaseManagementCommonUtils.getRandomNumberAsString(1, 10)
    await timeEstimate.getByLabel('Days').fill(days);
    let hours = CaseManagementCommonUtils.getRandomNumberAsString(1, 10)
    await timeEstimate.getByLabel('Hours').fill(hours);
    let minutes = CaseManagementCommonUtils.getRandomNumberAsString(1, 59) // minutes must be under 60
    await timeEstimate.getByLabel('Minutes').fill(minutes);
    return { days, hours, minutes }
  }

  /**
   * Picks a random "Hearing format" in one application's block. The order wording follows the option chosen
   * ("Not specified" leaves the sentence out), so the choice is made explicitly rather than relying on the
   * pre-checked "In person" default.
   */
  async selectHearingFormat(page: Page, appType: string): Promise<string> {
    const format = page
      .locator('.pcs-application')
      .filter({ has: page.locator(`h3:text-is("${appType}")`) })
      .getByRole('group', { name: makeAnOrder.hearingFormatQuestion, exact: true })
      .filter({ visible: true });
    const options = makeAnOrder.hearingFormatOptions;
    const option = options[Math.floor(Math.random() * options.length)];
    const radio = format.getByRole('radio', { name: option, exact: true });
    if (await radio.isChecked()) {
      // Already checked by default: move off and back so the choice is registered as made by the judge
      const other = options.find(o => o !== option)!;
      await format.getByRole('radio', { name: other, exact: true }).check();
    }
    await radio.check();
    await expect(radio).toBeChecked();
    return option;
  }

  async appToBeMadeDate(page: Page, id: string, days: number): Promise<number> {
    await page
      .locator(`#${id}`)
      .getByRole('button', { name: `${days} days` })
      .click();

    return days;
  }

  private buildExpectedPreviewParagraphs(user: actionRecord): ExpectedLine[] {
    const s = commonOrderSelections;
    const lines: ExpectedLine[] = [
      { text: `This order is made by ${user.org} Judge ${user.name} sitting at the ${user.court} on ${getCurrentDate()}.` },
      { text: 'UPON the Court considering the papers without a hearing' },
    ];

    if (s.claimRecital) {
      lines.push({ text: 'The Court records that:' }, { text: s.claimRecital });
    }

    // One recital per application the judge is deciding, named after the defendant who made it.
    // An application left "Not dealt with" is not considered by the order, so it has no recital.
    for (const app of applicationSelections) {
      if (app.decision === 'Not dealt with') {
        continue;
      }
      lines.push({ text: `AND UPON considering the ${defendantLabel(app.defendantIndex)}'s application dated ${getCurrentDate()}` });
    }

    lines.push({ text: 'IT IS ORDERED THAT:' });
    // The judge's own wording for each freeform decision, written straight after "IT IS ORDERED THAT:"
    for (const app of applicationSelections) {
      if (app.decision === 'Freeform' && app.freeformWording) {
        lines.push({ text: app.freeformWording });
      }
    }
    return lines;
  };

  private async buildExpectedPreviewOrders(page: Page): Promise<ExpectedLine[]> {
    const s = commonOrderSelections;
    const items: ExpectedLine[] = [];

    if (s.outrightPossession && s.claimDecision === makeAnOrder.outrightPossessionTab) {
      // An outright possession order places its own costs among its clauses
      items.push(...outrightPossessionItems(s.outrightPossession, s.costs));
    } else if (s.suspendedPossession) {
      // A suspended possession order places its own costs among its clauses
      items.push(...suspendedPossessionItems(s.suspendedPossession, s.costs));
    } else {
      if (s.claimDecision === makeAnOrder.strikeOutTab && s.strikeOutClaim) {
        // "Claim struck out" -> "The Claimant's claim is struck out."
        items.push({ text: `The Claimant's claim is ${s.strikeOutClaim.replace(/^Claim /, '')}.` });
      } else if (s.claimAdjournment) {
        items.push(...claimAdjournmentItems(s.claimAdjournment));
      }
      if (s.costs?.amount !== undefined) {
        // Worded for the case's defendants: "the Defendants" when there is more than one
        items.push({ text: costsItem(s.costs, Math.max(1, defendantUserDetails.length), false) });
      } else if (s.costsDecision) {
        items.push({ text: s.costsDecision === 'Other' ? (s.costOrderText ?? '') : s.costsDecision, match: 'startsWith' });
      }
    }

    // The transfer to the High Court follows the claim's clauses and costs
    if (s.transferToHighCourt) {
      items.push(...transferToHighCourtItems(s.transferToHighCourt));
    }

    for (const app of applicationSelections) {
      const container = page.locator('.pcs-application').filter({ has: page.locator(`h3:text-is("${app.appType}")`) });
      const application = `${defendantLabel(app.defendantIndex)}'s application dated ${getCurrentDate()}`;
      switch (app.decision) {
        case 'Listed for a hearing':
          items.push({ text: listedForHearingItem(application, await this.readListedForHearingDetails(container)) });
          break;
        case 'Adjourned': {
          const details = await this.readAdjournmentDetails(container);
          // The format sentence follows the option the judge chose: "in person", "by video", "by telephone" or none
          if (!details.generally && app.hearingFormat) {
            details.hearingFormat = HEARING_FORMAT_WORDING[app.hearingFormat];
          }
          items.push({ text: adjournmentItem('hearing', details) });
          break;
        }
        case 'Dismissed':
          items.push({ text: `The ${application} is dismissed.` });
          break;
        case 'Struck out':
          items.push({ text: `The ${application} is struck out.` });
          break;
        case 'Not dealt with':
          // an application left as it is adds nothing to the order
          break;
        case 'Freeform':
          // the order generates no clause: the judge's wording is a paragraph after "IT IS ORDERED THAT:"
          break;
        default:
          throw new Error(`Application decision "${app.decision}" is not supported by validateOrderPreview yet`);
      }
    }

    // The notice statement is the order's last numbered clause (its own <ol>, numbering running on)
    if (s.noticeType && s.noticeType !== 'Neither') {
      const statement = s.noticeType.includes('without')
        ? 'If you were not notified of the application or the order was made without a hearing, you may apply to set aside, vary, or stay the order.'
        : "As this order was made of the Court's own initiative, any party affected by the order may apply to set aside, vary, or stay the order.";
      items.push({ text: `${statement} Any such application must be made by 4pm on ${s.noticeDays}.` });
    }
    return items;
  };

  private async readAdjournmentDetails(container: Locator): Promise<AdjournmentDetails> {
    const generally = await container
      .getByRole('radio', { name: 'Adjourned generally', exact: true }).first().isChecked();
    if (generally) return { generally: true };

    const row = container.locator('.pcs-option-row', { hasText: POSSESSION_LIST_OPTION }).first();
    if (!(await row.getByRole('radio').first().isChecked())) {
      throw new Error(`Only "${POSSESSION_LIST_OPTION}" is supported by validateOrderPreview so far`);
    }
    const listDate = formatOrderDate(
      await row.getByLabel('Day', { exact: true }).inputValue(),
      await row.getByLabel('Month', { exact: true }).inputValue(),
      await row.getByLabel('Year', { exact: true }).inputValue(),
    );

    const timeEstimate = await this.readTimeEstimate(container);
    const hearingFormat = await this.readHearingFormat(container);

    return { generally: false, listDate, timeEstimate, hearingFormat };
  }

  private async readListedForHearingDetails(container: Locator): Promise<ListedForHearingDetails> {
    // Find the checked "When the hearing is" row. Match rows by their radio's exact name, because a
    // plain hasText filter would also hit the hidden "Adjourned to next available possession list after" row.
    let option: string | undefined;
    let row: Locator | undefined;
    for (const candidate of makeAnOrder.listedForHearingHiddenOptions) {
      const radio = container.getByRole('radio', { name: candidate, exact: true }).first();
      if (await radio.count() > 0 && await radio.isChecked()) {
        option = candidate;
        // Walk up from the radio itself: a `has:` filter resolves its locator relative to each row,
        // so a container-rooted radio locator (starting at .pcs-application) would never match.
        row = radio.locator('xpath=ancestor::*[contains(concat(" ", normalize-space(@class), " "), " pcs-option-row ")][1]');
        break;
      }
    }
    if (!option || !row) {
      throw new Error(`No "${makeAnOrder.whenIsTheHearingQuestion}" option is selected`);
    }

    const listDate = formatOrderDate(
      await row.getByLabel('Day', { exact: true }).inputValue(),
      await row.getByLabel('Month', { exact: true }).inputValue(),
      await row.getByLabel('Year', { exact: true }).inputValue(),
    );

    // "Time of hearing" only exists on the "Specific date" row and is optional
    let hearingTime: string | undefined;
    const timeField = row.getByLabel(/Time of hearing/);
    if (await timeField.count() > 0) {
      hearingTime = normText(await timeField.first().inputValue()) || undefined;
    }

    const withoutNotice = await container
      .getByRole('checkbox', { name: 'Without notice to the other parties' }).first().isChecked();

    const timeEstimate = await this.readTimeEstimate(container);
    const hearingFormat = await this.readHearingFormat(container);

    return { option, withoutNotice, listDate, hearingTime, timeEstimate, hearingFormat };
  }

  private async readTimeEstimate(container: Locator): Promise<TimeEstimate> {
    const te = container.getByRole('group', { name: 'Time estimate' });
    return {
      days: await te.getByLabel('Days').inputValue(),
      hours: await te.getByLabel('Hours').inputValue(),
      minutes: await te.getByLabel('Minutes').inputValue(),
    };
  }

  /** "Hearing format (optional)" – only appears in the order when something is selected. */
  private async readHearingFormat(container: Locator): Promise<string | undefined> {
    const checkedFormat = container
      .getByRole('group', { name: /Hearing format/ })
      .filter({ visible: true })
      .locator('input[type="radio"]:checked');
    if (await checkedFormat.count() === 0) return undefined;
    const id = await checkedFormat.first().getAttribute('id');
    const label = normText(await container.locator(`label[for="${id}"]`).innerText());
    return HEARING_FORMAT_WORDING[label];
  }

  // On the case Tasks tab, clicks "Assign to me" on the first unassigned task with the given name
  private async assignTaskToMe(page: Page, taskName: string): Promise<void> {
    // ExUI renders "Assign to me" as an <a> without href, so it has no "link" role – match by text
    const assignLink = page.getByText('Assign to me', { exact: true });
    const unassignedTasks = page.locator('exui-case-task')
      .filter({ has: page.locator('p.govuk-body > strong').getByText(taskName, { exact: true }) })
      .filter({ has: assignLink });

    // Tasks are created asynchronously by WA, so reload until the task shows up
    await expect(async () => {
      await page.reload({ waitUntil: 'domcontentloaded' });
      //await performAction('clickTab', home.tasks);
      await expect(unassignedTasks.first()).toBeVisible({ timeout: 5000 });
    }).toPass({ timeout: LONG_TIMEOUT });

    const countBefore = await unassignedTasks.count();
    await unassignedTasks.first().locator(assignLink).click();
    await expect(unassignedTasks, `"${taskName}" task should be assigned to the current user`).toHaveCount(countBefore - 1, { timeout: LONG_TIMEOUT });

    await this.validateTaskNextSteps(page, taskName);
  }

  // Validates the "Next steps" row of the task now assigned to the current user (has "Unassign task")
  private async validateTaskNextSteps(page: Page, taskName: string): Promise<void> {
    const assignedTask = page.locator('exui-case-task')
      .filter({ has: page.locator('p.govuk-body > strong').getByText(taskName, { exact: true }) })
      .filter({ has: page.getByText('Unassign task', { exact: true }) })
      .first();
    await expect(assignedTask).toBeVisible({ timeout: LONG_TIMEOUT });

    const nextStepsRow = assignedTask.locator('.govuk-summary-list__row, tr, dl > div')
      .filter({ hasText: makeAnOrder.nextStepsLabel })
      .first();
    await expect(nextStepsRow, `"${makeAnOrder.nextStepsLabel}" should be shown for "${taskName}"`).toBeVisible();
    await expect(nextStepsRow.getByText(taskName, { exact: true })).toBeVisible();

    // Judge name and order type vary per run, so match them loosely
    const reviewOrderLink = nextStepsRow.getByRole('link', { name: new RegExp(`^${escapeRe(makeAnOrder.reviewOrderLinkPrefix)} .+ order$`) });
    await expect(reviewOrderLink).toBeVisible();
    // Regex matching isn't whitespace-normalised and the UI wraps lines, so let any whitespace run match
    const ws = (s: string) => escapeRe(s).replace(/\s+/g, '\\s+');
    await expect(nextStepsRow).toContainText(new RegExp(
      `\\S.*\\s+${ws(makeAnOrder.orderSubmittedForReviewText)}\\s*` +
      `${ws(makeAnOrder.reviewOrderLinkPrefix)}\\s+[\\s\\S]+?\\s+order,\\s*` +
      ws(makeAnOrder.returnOrIssueOrderText)
    ));
  }

  // From the assigned task's "Next steps", clicks "Review the <type> order" and checks the order
  // shown to the caseworker is the same as the one the judge sent (captured in validateOrderPreview)
  private async reviewOrderAndValidate(page: Page, reviewOrder: actionRecord): Promise<void> {
    if (!sentOrder) {
      throw new Error('No sent order captured – run validateOrderPreview before reviewOrderAndValidate');
    }
    const expected = sentOrder;

    const reviewOrderLink = page.locator('exui-case-task')
      .filter({ has: page.locator('p.govuk-body > strong').getByText(reviewOrder.taskName as string, { exact: true }) })
      .filter({ has: page.getByText('Unassign task', { exact: true }) })
      .first()
      .getByRole('link', { name: new RegExp(`^${escapeRe(makeAnOrder.reviewOrderLinkPrefix)} .+ order$`) });
    await expect(reviewOrderLink).toBeVisible({ timeout: LONG_TIMEOUT });

    // The link may open in a new tab or the same one
    const [newTab] = await Promise.all([
      page.context().waitForEvent('page', { timeout: 5000 }).catch(() => null),
      reviewOrderLink.click(),
    ]);
    const reviewPage = newTab ?? page;
    await reviewPage.waitForLoadState('domcontentloaded');

    await expect(reviewPage.getByRole('heading', { name: makeAnOrder.reviewOrderHeader, exact: true })).toBeVisible({ timeout: LONG_TIMEOUT });
    await expect(reviewPage.getByRole('heading', { name: makeAnOrder.orderToIssueHeader, exact: true })).toBeVisible();
    await this.validateCaseDetails(reviewOrder.submitPayload);
    //await expect(reviewPage.getByText(`Case reference: ${caseInfo.fid}`)).toBeVisible();

    const editor = reviewPage.getByRole('textbox', { name: /Order/ }).first();
    const toExact = (lines: string[]): ExpectedLine[] => lines.map(text => ({ text }));
    let errors: string[] = [];

    const outcome = await expect(async () => {
      errors = [];
      await expect(editor).toBeVisible();
      const actualParagraphs = (await editor.locator(':scope > p').allInnerTexts()).map(withoutInsertedClauseMarker);
      const actualOrders = (await editor.locator(':scope > ol > li').allInnerTexts()).map(withoutInsertedClauseMarker);
      errors = [
        ...compareOrderLines('Paragraph', toExact(expected.paragraphs), actualParagraphs.filter(t => normText(t))),
        ...compareOrderLines('Order', toExact(expected.orders), actualOrders),
      ];
      expect(errors).toEqual([]);
    }).toPass({ timeout: LONG_TIMEOUT }).then(() => null, (e: unknown) => e);

    if (outcome && errors.length === 0) {
      throw new Error(`Review order could not be read: ${(outcome as Error).message ?? outcome}`);
    }

    if (errors.length > 0) {
      console.log(`\n❌ Review order differences from the order sent by the judge: ${errors.length}`);
      for (const e of errors) {
        console.log('============================================================');
        console.log(`• ${e}`);
      }
      throw new Error(`Review order validation failed for ${errors.length} ${errors.length === 1 ? 'item' : 'items'}`);
    }
    console.log('\n✅ Review order matches the order sent by the judge\n');
    // Kept for recordAndIssueOrder, which checks the order again on the Record and issue page
    orderReviewPage = reviewPage;

    await performAction('clickButton', confirmOrderReview.continueButton);
  }

  // Order text on a read-only order panel ("Order to issue" on Record and issue / Check your answers)
  private async validateIssuingOrder(container: Locator, pageName: string): Promise<void> {
    const expected = sentOrder!;
    const toExact = (lines: string[]): ExpectedLine[] => lines.map(text => ({ text }));
    let errors: string[] = [];

    const outcome = await expect(async () => {
      errors = [];
      await expect(container).toBeVisible();
      const actualParagraphs = await container.locator('xpath=.//p[not(ancestor::li)]').allInnerTexts();
      const actualOrders = await container.locator('xpath=.//ol[not(ancestor::ol)]/li').allInnerTexts();
      errors = [
        ...compareOrderLines('Paragraph', toExact(expected.paragraphs), actualParagraphs.filter(t => normText(t))),
        ...compareOrderLines('Order', toExact(expected.orders), actualOrders),
      ];
      expect(errors).toEqual([]);
    }).toPass({ timeout: LONG_TIMEOUT }).then(() => null, (e: unknown) => e);

    if (outcome && errors.length === 0) {
      throw new Error(`${pageName}: order to issue could not be read: ${(outcome as Error).message ?? outcome}`);
    }
    if (errors.length > 0) {
      console.log(`\n❌ ${pageName}: order to issue differs from the order sent by the judge: ${errors.length}`);
      for (const e of errors) {
        console.log('============================================================');
        console.log(`• ${e}`);
      }
      throw new Error(`${pageName}: order to issue validation failed for ${errors.length} ${errors.length === 1 ? 'item' : 'items'}`);
    }
    console.log(`\n✅ ${pageName}: order to issue matches the order sent by the judge\n`);
  }

  /**
   * Continues from "Review the order" to "Record and issue", checks the order to issue is the one the judge sent,
   * answers the remaining questions and continues to "Check your answers", where the order is checked again.
   * All fields are optional:
   *  reviewDate       – { daysFromToday, reason, description }; omitted ticks "The order needs no review dates"
   *  serveAllParties  – 'Yes' (default) | 'No'; with 'No', partiesToServe lists the party names to tick
   *  finalOrder       – 'Yes' | 'No' (default)
   *  restitution      – 'Yes' | 'No' (default)
   *  seal             – seal option text, default County Court seal
   */
  private async recordAndIssueOrder(page: Page, data: actionRecord): Promise<void> {
    if (!sentOrder) {
      throw new Error('No sent order captured – run validateOrderPreview and reviewOrderAndValidate before recordAndIssueOrder');
    }
    const p = orderReviewPage ?? page;
    const radio = (question: string, option: string) =>
      p.getByRole('group', { name: question, exact: true }).getByRole('radio', { name: option, exact: true }).check();

    // reviewOrderAndValidate normally continues already; only click Continue if still on Review the order
    const recordHeader = p.getByRole('heading', { level: 1, name: confirmOrderReview.recordAndIssueHeader, exact: true });
    const reviewHeader = p.getByRole('heading', { name: makeAnOrder.reviewOrderHeader, exact: true });
    await expect(recordHeader.or(reviewHeader).first()).toBeVisible({ timeout: LONG_TIMEOUT });
    if (!(await recordHeader.isVisible())) {
      await p.getByRole('button', { name: confirmOrderReview.continueButton, exact: true }).click();
    }
    await expect(recordHeader).toBeVisible({ timeout: LONG_TIMEOUT });
    await expect(p.getByText(confirmOrderReview.confirmOrderReviewCaption, { exact: true })).toBeVisible();
    await this.validateCaseDetails(data.submitPayload);
    //await expect(p.getByText(`Case reference: ${caseInfo.fid}`)).toBeVisible();
    await this.validateIssuingOrder(p.locator('#issuing-order'), confirmOrderReview.recordAndIssueHeader);

    // Money judgments
    await expect(p.getByRole('heading', { name: confirmOrderReview.moneyJudgmentsHeader, exact: true })).toBeVisible();
    const noMoneyJudgment = p.getByRole('checkbox', { name: confirmOrderReview.noMoneyJudgmentCheckbox, exact: true });
    if (await noMoneyJudgment.isVisible()) {
      await noMoneyJudgment.check();
    }

    // Review dates
    await expect(p.getByRole('heading', { name: confirmOrderReview.reviewDatesHeader, exact: true })).toBeVisible();
    const reviewDate = data.reviewDate as { daysFromToday: number; reason: string; description: string } | undefined;
    if (reviewDate) {
      const row = p.locator('#review-date-1');
      if (!(await row.isVisible())) {
        await p.getByRole('button', { name: 'Add review date', exact: true }).click();
        await expect(row).toBeVisible({ timeout: LONG_TIMEOUT });
      }
      const d = new Date();
      d.setDate(d.getDate() + reviewDate.daysFromToday);
      await row.locator('#review-date-1-date-day').fill(String(d.getDate()));
      await row.locator('#review-date-1-date-month').fill(String(d.getMonth() + 1));
      await row.locator('#review-date-1-date-year').fill(String(d.getFullYear()));
      await row.getByLabel(confirmOrderReview.reviewDateReasonLabel, { exact: true }).selectOption({ label: reviewDate.reason });
      await row.getByLabel(confirmOrderReview.reviewDateDescriptionLabel, { exact: true }).fill(reviewDate.description);
    } else if (!(await p.locator('#review-date-1').isVisible())) {
      // Some orders (e.g. Dismiss) pre-fill a review date from the judge's order; keep it and don't tick "no review dates"
      await p.getByRole('checkbox', { name: confirmOrderReview.noReviewDatesCheckbox, exact: true }).check();
    }

    // Service and seal
    await expect(p.getByRole('heading', { name: confirmOrderReview.serviceAndSealHeader, exact: true })).toBeVisible();
    const serveAll = (data.serveAllParties as string) ?? 'Yes';
    await radio(confirmOrderReview.serveAllPartiesQuestion, serveAll);
    if (serveAll === 'No') {
      const partiesGroup = p.getByRole('group', { name: confirmOrderReview.partiesToServeQuestion, exact: true });
      for (const party of (data.partiesToServe as string[]) ?? []) {
        await partiesGroup.getByRole('checkbox', { name: party, exact: true }).check();
      }
    }
    await radio(confirmOrderReview.finalOrderQuestion, (data.finalOrder as string) ?? 'No');
    await radio(confirmOrderReview.restitutionQuestion, (data.restitution as string) ?? 'No');
    await radio(confirmOrderReview.sealQuestion, (data.seal as string) ?? confirmOrderReview.sealOptions[0]);
    await p.getByRole('checkbox', { name: confirmOrderReview.nextStepsCompleteCheckbox }).check();
    issueAnswers = {
      [confirmOrderReview.nextStepsCompletedRow]: 'Yes',
      [confirmOrderReview.finalOrderQuestion]: (data.finalOrder as string) ?? 'No',
      [confirmOrderReview.restitutionQuestion]: (data.restitution as string) ?? 'No',
      [confirmOrderReview.serveAllPartiesQuestion]: serveAll,
      [confirmOrderReview.sealQuestion]: (data.seal as string) ?? confirmOrderReview.sealOptions[0],
    };

    await p.getByRole('button', { name: confirmOrderReview.continueButton, exact: true }).click();
    await expect(p.getByRole('heading', { level: 1, name: confirmOrderReview.checkYourAnswersHeader, exact: true })).toBeVisible({ timeout: LONG_TIMEOUT });
  }

  /**
   * On the caseworker's "Check your answers" (confirm-order-review/check-your-answers): checks the order to issue
   * is the one the judge sent, checks "About this order" against the judge's selections and the answers given on
   * Record and issue, then clicks "Issue order". Run recordAndIssueOrder first.
   */
  private async checkYourAnswersAndIssueOrder(page: Page, payload: actionRecord): Promise<void> {
    if (!sentOrder || !sentSelections || !issueAnswers) {
      throw new Error('Nothing to check – run validateOrderPreview, reviewOrderAndValidate and recordAndIssueOrder before checkYourAnswersAndIssueOrder');
    }
    const p = orderReviewPage ?? page;
    const { applications, common } = sentSelections;

    await expect(p.getByRole('heading', { level: 1, name: confirmOrderReview.checkYourAnswersHeader, exact: true })).toBeVisible({ timeout: LONG_TIMEOUT });
    await expect(p.getByText(confirmOrderReview.confirmOrderReviewCaption, { exact: true })).toBeVisible();
    await this.validateCaseDetails(payload.submitPayload)
    await expect(p.getByRole('heading', { name: makeAnOrder.orderToIssueHeader, exact: true })).toBeVisible();
    await this.validateIssuingOrder(p.locator('#issuing-order'), confirmOrderReview.checkYourAnswersHeader);

    // About this order
    await expect(p.getByRole('heading', { name: confirmOrderReview.aboutThisOrderHeader, exact: true })).toBeVisible();
    await expect(p.getByText(confirmOrderReview.aboutThisOrderHint, { exact: true })).toBeVisible();
    const row = (key: string) => p.locator('.govuk-summary-list__row')
      .filter({ has: p.locator('.govuk-summary-list__key').getByText(key, { exact: true }) })
      .locator('.govuk-summary-list__value');
    const errors: string[] = [];
    const checkRow = async (key: string, expected: string | RegExp) => {
      const value = row(key);
      const outcome = await expect(value).toHaveText(expected, { timeout: LONG_TIMEOUT }).then(() => null, (e: unknown) => e);
      if (outcome) {
        const actual = (await value.count()) ? normText(await value.first().innerText()) : '<row not found>';
        errors.push(`${key}: expected "${expected}", got "${actual}"`);
      }
    };

    await checkRow(confirmOrderReview.orderMadeRow, /\S/);
    if (common.noticeType && common.noticeType !== 'Neither') {
      await checkRow(confirmOrderReview.statementSelectedRow, confirmOrderReview.statementSelectedValues[common.noticeType] ?? common.noticeType);
      await checkRow(confirmOrderReview.applyByDateRow, String(common.noticeDays));
    }
    // An application left "Not dealt with" is not decided by the order, so it is not listed;
    // when no application is decided, the row is not shown at all.
    const decidedApps = applications.filter(app => app.decision !== 'Not dealt with');
    for (const app of decidedApps) {
      // e.g. "GA1: Adjourn the hearing – Dismissed – Notice request not recorded"
      await checkRow(confirmOrderReview.applicationsDecidedRow, new RegExp(`${escapeRe(app.appType)}\\s*–\\s*${escapeRe(app.decision)}`));
    }
    if (decidedApps.length === 0) {
      const outcome = await expect(row(confirmOrderReview.applicationsDecidedRow)).toHaveCount(0).then(() => null, (e: unknown) => e);
      if (outcome) {
        errors.push(`${confirmOrderReview.applicationsDecidedRow}: expected no row as no application was decided, but the row is shown`);
      }
    }
    for (const [key, answer] of Object.entries(issueAnswers)) {
      await checkRow(key, answer);
    }

    if (errors.length > 0) {
      console.log(`\n❌ Check your answers: About this order differences: ${errors.length}`);
      for (const e of errors) {
        console.log('============================================================');
        console.log(`• ${e}`);
      }
      throw new Error(`Check your answers validation failed for ${errors.length} ${errors.length === 1 ? 'item' : 'items'}`);
    }
    console.log('\n✅ Check your answers: About this order matches the answers given\n');

    const cyaUrl = p.url();
    await p.getByRole('button', { name: confirmOrderReview.issueOrderButton, exact: true }).click();
    await expect(p).not.toHaveURL(cyaUrl, { timeout: VERY_LONG_TIMEOUT });

    sentOrder = undefined;
    sentSelections = undefined;
    issueAnswers = undefined;
    // orderReviewPage is kept for confirmOrderIssued, which reads the "Order issued" page in the same tab
  }

  /**
   * Validates the caseworker's "Order issued" confirmation page (case number, property address and parties)
   * and clicks "Close and return to case summary". Run checkYourAnswersAndIssueOrder first.
   */
  private async confirmOrderIssued(page: Page, confirmOrder: actionRecord): Promise<void> {
    const p = orderReviewPage ?? page;
    const payLoad = confirmOrder.submitPayload as Record<string, any>;

    await expect(p.getByRole('heading', { level: 1, name: confirmOrderReview.orderIssuedHeader, exact: true })).toBeVisible({ timeout: LONG_TIMEOUT });
    // Case number, address and parties are rendered inside a single text block (no separate elements),
    // so an exact getByText per line never matches — assert each part is contained in the main region instead.
    const main = p.getByRole('main');
    await expect(main).toContainText(`${confirmOrderReview.caseNumberPrefix} ${caseInfo.fid}`);

    const address = [addressInfo.buildingStreet, addressInfo.addressLine2, addressInfo.townCity, addressInfo.engOrWalPostcode, addressInfo.country]
      .filter(part => part && String(part).trim())
      .join(', ');
    await expect(main).toContainText(address);

    if (payLoad) {
      await expect(main).toContainText(`${payLoad.claimantName} vs ${await this.getDefendantClaimDetails(payLoad)}`);
    }

    await p.getByRole('button', { name: confirmOrderReview.closeAndReturnToCaseSummaryButton, exact: true }).click();
    orderReviewPage = undefined;
  }

  private async confirmMakeJudicialOrder(confirmOrder: actionRecord): Promise<void> {
    let submitPayLoad = confirmOrder.submitPayload as Record<string, any>;
    await performValidation('mainHeader', makeAnOrder.confirmHeader);
   // await this.validateCaseDetails(submitPayLoad)
    await performValidation('text', { elementType: 'paragraph', text: makeAnOrder.caseWorkerWillReviewParagraph });
    //await this.confirmationPageValidation(submitPayLoad, `Order sent to caseworker for review`)
    await performAction('clickButton', makeAnOrder.closeAndReturnToCaseDetailsButton);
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
        text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.addressLine2}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}, ${addressInfo.country}`
      });
      
      if (featureFlag) {
        await performValidation('text', { elementType: 'paragraph', text: `${payLoad.claimantName} vs ${await this.getDefendantClaimDetails(payLoad)}` });
      }
    })
  }

  private async confirmationPageValidation(submitPayLoad: any, validationText: string): Promise<void> {
    const caseNumber = `Case number #${caseInfo.fid}`
    const address = `${addressInfo.buildingStreet}, ${addressInfo.addressLine2}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    const parties = `${submitPayLoad.claimantName} vs ${await this.getDefendantClaimDetails(submitPayLoad)}`
    //await performValidation('text', { elementType: 'paragraph', text: caseNumber });
    await performValidation('text', { elementType: 'paragraph', text: address });
    await performValidation('text', { elementType: 'paragraph', text: parties });
  }
}

// The order names a sole defendant "the Defendant", and numbers them ("the First Defendant") only when there are several
function defendantLabel(defendantIndex: number): string {
  if (defendantUserDetails.length <= 1) {
    return 'Defendant';
  }
  const ordinal = ORDINALS[defendantIndex];
  if (!ordinal) {
    throw new Error(`No ordinal for defendant index ${defendantIndex}: ORDINALS covers ${ORDINALS.length} defendants`);
  }
  return `${ordinal} Defendant`;
}
