import test, { expect, Locator, Page } from '@playwright/test';
import { IAction, actionData, actionRecord } from '@utils/interfaces';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { LONG_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';
import { caseSummary, home } from '@data/page-data';
import { escapeRe, generateRandomString, getCurrentDate, normText } from "@utils/common/string.utils";
import { performActions } from "@utils/controller";
import { caseInfo, defendantUserDetails } from '../createCaseAPI.action';
import { makeAnOrder } from "@data/page-data-figma/page-data-judicialOrders-figma";
import { CaseManagementCommonUtils } from '../custom-actions-caseManagement/caseManagementUtils.action';
import { adjournmentItem, compareOrderLines, formatOrderDate, listedForHearingItem } from './hearingAndOrdersUtils.action';
import { AdjournmentDetails, ApplicationSelection, CommonOrderSelections, ExpectedLine, ListedForHearingDetails, ORDINALS, POSSESSION_LIST_OPTION, TimeEstimate } from './hearingsAndOrder.constants';
import { performAction, performValidation } from '@utils/controller-hearingsAndOrders';
import { resolveLdFlagged, whenLdFlag, BAILIFF_MANAGEMENT_ENABLED } from '../launchDarkly.action';
export let addressInfo: { buildingStreet: string; addressLine2: string; townCity: string; country: string; engOrWalPostcode: string; };

export let allPartyDetails: string[] = [];
let applicationSelections: ApplicationSelection[] = [];
let commonOrderSelections: CommonOrderSelections = {};
// Snapshot of the order text the judge sent, used to check the caseworker's review page
let sentOrder: { paragraphs: string[]; orders: string[] } | undefined;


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
      ['makeAnOrderCostsSection', () => this.makeAnOrderCostsSection(page, fieldName as any)],
      ['makeAnOrderNoticeSection', () => this.makeAnOrderNoticeSection(page, fieldName as any)],
      ['validateOrderPreview', () => this.validateOrderPreview(page, fieldName as any)],
      ['verifySavedDraftOrderDetails', () => this.verifySavedDraftOrderDetails(page, fieldName as actionRecord)],
      ['makeAnOrderDetailsProvided', () => this.makeAnOrderDetailsProvided(fieldName as actionRecord)],
      ['confirmMakeJudicialOrder', () => this.confirmMakeJudicialOrder(fieldName as actionRecord)],
      ['inputErrorValidation', () => this.inputErrorValidation(page, fieldName as actionRecord)],
      ['assignTaskToMe', () => this.assignTaskToMe(page, fieldName as string)],
      ['reviewOrderAndValidate', () => this.reviewOrderAndValidate(page, fieldName as string)],
    ]);


    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) {
      throw new Error(`No action found for '${action}'`);
    }
    await actionToPerform();

  }
  private async navigateToSummaryPage(page: Page) {
    await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
    await expect(async () => {
      await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`, { waitUntil: 'domcontentloaded' });
    }).toPass({
      timeout: VERY_LONG_TIMEOUT,
    });
    await page.waitForLoadState();
    await page.locator('.spinner-container').waitFor({ state: 'detached' });
    await performValidation('mainHeader', home.caseSummary);
  }

  private async selectAnEvent(event: actionRecord) {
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

  private async makeAnOrderRecitalSection(recitalData: actionRecord): Promise<void> {
    let submitPayLoad = recitalData.submitPayload as Record<string, any>;

    await performValidation('text', { elementType: 'paragraph', text: 'Case reference: ' + caseInfo.fid });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `${addressInfo.buildingStreet}, ${addressInfo.addressLine2}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}, ${addressInfo.country}`
    });
    await performAction('check', recitalData.recitalCheckBox);
    commonOrderSelections.claimRecital = recitalData.recitalInput as string
    await performAction('inputText', recitalData.textLabel, recitalData.recitalInput);
  }

  private async makeAnOrderApplicationsSection(page: Page, orderData: actionRecord): Promise<void> {
    let hearingDays;
    let timeEstimate;
    let hearingTime: string | undefined;

    await performAction('clickRadioButton', { question: orderData.question, option: orderData.option });

    const appDecision = orderData.option as string;

    const adjournType = makeAnOrder.adjournTypeHiddenOptions[Math.floor(Math.random() * makeAnOrder.adjournTypeHiddenOptions.length)];
    const listedForHearing = makeAnOrder.listedForHearingHiddenOptions[Math.floor(Math.random() * makeAnOrder.listedForHearingHiddenOptions.length)];


    switch (appDecision) {
      case 'Adjourned':
        await this.clickAppRadio(page, orderData.appType as string, makeAnOrder.adjournmentTypeHiddenQuestion, adjournType);
        if (adjournType !== 'Adjourned generally') {
          hearingDays = await this.selectHearingORAdjournDates(page, 'Next available possession list after', orderData.appType as string, 14);
          timeEstimate = await this.selectTimeEstimate(page, orderData.appType as string);
        }
        applicationSelections.push({
          appType: orderData.appType as string,
          decision: appDecision,
          hearingDays,
          timeEstimate,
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
          decision: appDecision,
          hearingDays,
          timeEstimate,
          listedForHearing,
          hearingTime,
        });
        break;

      default:
        // Dismissed / Struck out / Not dealt with: no extra fields, but the decision still drives the preview
        applicationSelections.push({
          appType: orderData.appType as string,
          decision: appDecision,
        });
        break;
    }
  }

  private async makeAnOrderClaimSection(page: Page, claimData: actionRecord): Promise<void> {
    await performAction('check', { question: claimData.question, option: claimData.option });
    await page.getByRole('tab', { name: claimData.decision as string }).click();
    await performAction('check', { question: claimData.adjournQuestion, option: claimData.adjournOption });
    await performAction('clickRadioButton', { question: makeAnOrder.adjournmentTypeHiddenQuestion, option: makeAnOrder.adjournTypeHiddenOptions[1], nth: 'last' });
    commonOrderSelections.claimDecision = claimData.decision as string;
    const claimAdjournment = claimData.decision as string === 'Adjourned Generally' ? 'The claim is adjourned generally with liberty to restore by application by any party on notice to all other parties.' : `The hearing is adjourned to the next available possession list after 18 December 2026 with a time estimate of 1 day, 1 hour and 12 minutes. The hearing will be in person. Further details of the hearing will be provided by the Court.`
    commonOrderSelections.claimAdjournOption = claimAdjournment;
  }

  private async makeAnOrderCostsSection(page: Page, costsData: actionRecord): Promise<void> {
    await performAction('check', makeAnOrder.costCheckBox);
    await performAction('clickRadioButton', { question: costsData.question, option: costsData.option });
    const otherData = CaseManagementCommonUtils.generateRandomString(makeAnOrder.costOrderHiddenTextInput);
    if (costsData.option as string === 'Other') {
      await performAction('inputText', makeAnOrder.costOrderHiddenTextLabel, otherData);
      commonOrderSelections.costOrderText = otherData;
    };
    commonOrderSelections.costsDecision = costsData.option as string === 'No order as to costs' ? `No order for costs.`:costsData.option as string;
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
    commonOrderSelections.noticeDays = getCurrentDate(noticeDays);
  }

  private async validateOrderPreview(page: Page, userData: actionRecord) {
    const editor = page.getByRole('textbox', { name: 'Order' });

    const expectedParagraphs = this.buildExpectedPreviewParagraphs(userData.judicialUser as actionRecord);
    const expectedOrders = await this.buildExpectedPreviewOrders(page);
    let errors: string[] = [];
    // Selections are module-level: clear them so the next test in this worker starts clean
    applicationSelections = [];
    commonOrderSelections = {};

    await expect(async () => {
      await expect(editor).toBeVisible();
      const actualParagraphs = await editor.locator(':scope > p').allInnerTexts();
      const actualOrders = await editor.locator(':scope > ol > li').allInnerTexts();

      errors = [
        ...compareOrderLines('Paragraph', expectedParagraphs, actualParagraphs.filter(t => normText(t))),
        ...compareOrderLines('Order', expectedOrders, actualOrders),
      ];
      expect(errors).toEqual([]);
      sentOrder = {
        paragraphs: actualParagraphs.map(normText).filter(Boolean),
        orders: actualOrders.map(normText),
      };
    }).toPass({ timeout: LONG_TIMEOUT }).catch(() => { /* reported below */ });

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
    let minutes = CaseManagementCommonUtils.getRandomNumberAsString(1, 60)
    await timeEstimate.getByLabel('Minutes').fill(minutes);
    return { days, hours, minutes }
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
      { text: `This order is made by ${user.org} Judge ${user.name} on ${getCurrentDate()} at the ${user.court} ${user.location}.` },
      { text: 'UPON the Court considering the papers without a hearing' },
    ];

    if (s.claimRecital) {
      lines.push({ text: 'The Court records that:' }, { text: s.claimRecital });
    }

    const ordinals = ['First', 'Second', 'Third', 'Fourth', 'Fifth', 'Sixth', 'Seventh', 'Eighth', 'Ninth', 'Tenth'];
    for (const [index] of defendantUserDetails.entries()) {
      lines.push({ text: `AND UPON considering the ${ordinals[index]} Defendant's application dated ${getCurrentDate()}` });
    }

    lines.push({ text: 'IT IS ORDERED THAT:' });

    if (s.noticeType && s.noticeType !== 'Neither') {
      if (s.noticeType.includes('without')) {
        lines.push({
          text: `If you were not notified of the application before this order was made, you may apply to set aside, vary, or stay the order. Any such application must be made by 4pm on ${s.noticeDays}.`,
        });
      } else {
        lines.push({
          text: "As this order was made on the Court's own initiative, any party affected by the order may apply to set aside",
          match: 'startsWith',
          pattern: new RegExp(escapeRe(String(s.noticeDays))),
        });
      }
    }
    return lines;
  };

  private async buildExpectedPreviewOrders(page: Page): Promise<ExpectedLine[]> {
    const s = commonOrderSelections;
    const items: ExpectedLine[] = [];

    if (s.claimDecision) {
      const claim = await this.readAdjournmentDetails(page.locator('[data-claim-order]'));
      items.push({ text: adjournmentItem('claim', claim) });
    }

    if (s.costsDecision) {
      items.push({ text: s.costsDecision === 'Other' ? (s.costOrderText ?? '') : s.costsDecision, match: 'startsWith' });
    }

    for (const [index, app] of applicationSelections.entries()) {
      const container = page.locator('.pcs-application').filter({ has: page.locator(`h3:text-is("${app.appType}")`) });
      const application = `${ORDINALS[index]} Defendant's application dated ${getCurrentDate()}`;
      switch (app.decision) {
        case 'Listed for a hearing':
          items.push({ text: listedForHearingItem(application, await this.readListedForHearingDetails(container)) });
          break;
        case 'Adjourned':
          items.push({ text: adjournmentItem('hearing', await this.readAdjournmentDetails(container)) });
          break;
        case 'Dismissed':
          items.push({ text: `The ${application} is dismissed.` });
          break;
        case 'Struck out':
          items.push({ text: `The ${application} is struck out.` });
          break;
        case 'Not dealt with':
          // an application left as it is adds nothing to the order
          break;
        default:
          throw new Error(`Application decision "${app.decision}" is not supported by validateOrderPreview yet`);
      }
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
      .locator('input[type="radio"]:checked');
    if (await checkedFormat.count() === 0) return undefined;
    const id = await checkedFormat.first().getAttribute('id');
    const label = await container.locator(`label[for="${id}"]`).innerText();
    return normText(label).toLowerCase();   // "In person" -> "in person"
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
  private async reviewOrderAndValidate(page: Page, taskName: string): Promise<void> {
    if (!sentOrder) {
      throw new Error('No sent order captured – run validateOrderPreview before reviewOrderAndValidate');
    }
    const expected = sentOrder;

    const reviewOrderLink = page.locator('exui-case-task')
      .filter({ has: page.locator('p.govuk-body > strong').getByText(taskName, { exact: true }) })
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
    await expect(reviewPage.getByText(`Case reference: ${caseInfo.fid}`)).toBeVisible();

    const editor = reviewPage.getByRole('textbox', { name: /Order/ }).first();
    const toExact = (lines: string[]): ExpectedLine[] => lines.map(text => ({ text }));
    let errors: string[] = [];

    await expect(async () => {
      await expect(editor).toBeVisible();
      const actualParagraphs = await editor.locator(':scope > p').allInnerTexts();
      const actualOrders = await editor.locator(':scope > ol > li').allInnerTexts();
      errors = [
        ...compareOrderLines('Paragraph', toExact(expected.paragraphs), actualParagraphs.filter(t => normText(t))),
        ...compareOrderLines('Order', toExact(expected.orders), actualOrders),
      ];
      expect(errors).toEqual([]);
    }).toPass({ timeout: LONG_TIMEOUT }).catch(() => { /* reported below */ });

    if (errors.length > 0) {
      console.log(`\n❌ Review order differences from the order sent by the judge: ${errors.length}`);
      for (const e of errors) {
        console.log('============================================================');
        console.log(`• ${e}`);
      }
      throw new Error(`Review order validation failed for ${errors.length} ${errors.length === 1 ? 'item' : 'items'}`);
    }
    console.log('\n✅ Review order matches the order sent by the judge\n');
    sentOrder = undefined;
  }

  private async confirmMakeJudicialOrder(confirmOrder: actionRecord): Promise<void> {
    let submitPayLoad = confirmOrder.submitPayload as Record<string, any>;
    await performValidation('mainHeader', makeAnOrder.confirmHeader);
    await this.validateCaseDetails(confirmOrder.submitPayload)
    await performValidation('text', { elementType: 'paragraph', text: makeAnOrder.caseWorkerWillReviewParagraph });
    //await this.confirmationPageValidation(submitPayLoad, `Order sent to caseworker for review`)
    await performAction('clickButton', makeAnOrder.closeAndReturnToCaseDetailsButton);
  }

  private async validateCaseDetails(payLoadInput: any) {
    
      const payLoad = payLoadInput as Record<string, any>;
      const featureFlag = await resolveLdFlagged(
        whenLdFlag(BAILIFF_MANAGEMENT_ENABLED, {
          on: true,
          off: false,
        })
      );
    await test.step(`Validate party details only when feature flag  ${BAILIFF_MANAGEMENT_ENABLED} is ON - It is ${featureFlag} for current run`, async () => {

      // await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseInfo.fid });
      // await performValidation('text', {
      //   elementType: 'paragraph',
      //   text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
      // });
      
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

