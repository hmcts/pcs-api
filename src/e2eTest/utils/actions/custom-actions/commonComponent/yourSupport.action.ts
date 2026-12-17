import { actionData, actionRecord, IAction } from '@utils/interfaces';
import { expect, Page } from '@playwright/test';
import { performAction, performValidation } from '@utils/controller';
import { createCaseApiData } from "@data/api-data";
import { formatTheCaseNumber } from "@utils/common/string.utils";
import { caseSummary } from '@data/page-data';
import { reviewSupport } from '@data/page-data-figma/page-data-common-component/reviewSupport.page.data';
import { SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';

export class YourSupportAction implements IAction {
  async execute(page: Page, action: string, fieldName: actionData | actionRecord, data?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['selectRadioButtonInYourSupport', () => this.selectRadioButtonInYourSupport(fieldName as actionRecord, page)],
      ['takeOnCaseAsLegalRep', () => this.takeOnCaseAsLegalRep(fieldName as actionRecord, page)],
      ['requestSupportForParty', () => this.requestSupportForParty(fieldName as actionRecord)],
    ]);

    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async validateCaseContext(): Promise<void> {
    if (process.env.CASE_NUMBER) {
      await performValidation('text', {
        elementType: 'paragraph',
        text: `Case number: ${formatTheCaseNumber(process.env.CASE_NUMBER)}`
      });
      await performValidation('text', {
        elementType: 'paragraph',
        text: `Property address: ${createCaseApiData.createCasePayload.propertyAddress.AddressLine1}, ${createCaseApiData.createCasePayload.propertyAddress.PostTown}, ${createCaseApiData.createCasePayload.propertyAddress.PostCode}`
      });
    }
  }

  private async selectRadioButtonInYourSupport(selectOptions: actionRecord, page: Page) {
    await this.validateCaseContext();
    const radio = page.locator(`label >> text=${selectOptions.optionToSelect}`);
    await radio.waitFor({ state: 'visible' });

    await performAction('clickRadioButton', { option: selectOptions.optionToSelect });
    await performAction('clickButtonAndWaitForElement', selectOptions.continueButton, selectOptions.headerToCheck);
  }

  // Legal rep (already logged in, on the Notice of Change tab) takes on a defendant and opens the case.
  private async takeOnCaseAsLegalRep(details: actionRecord, page: Page) {
    await performAction('noticeOfChange', { caseRefNo: details.caseRefNo });
    await performAction('clientDetails', { firstName: details.firstName, lastName: details.lastName });
    await performAction('checkAndSubmit', { caseRefNo: details.caseRefNo, firstName: details.firstName, lastName: details.lastName });
    await performAction('noticeOfChangeSuccessful', { caseRefNo: details.caseFid });
    await performAction('clickLink', reviewSupport.viewThisCase);
    // The legal rep's case access is applied asynchronously after Notice of Change, so the case can show
    // "No results found" for a while. Poll by reopening the case summary until its event list loads
    // (no shared action can retry a navigation until a state appears).
    await expect(async () => {
      await performAction('navigateToCaseSummary');
      await expect(page.getByText(caseSummary.nextStepEventList, { exact: true }).first()).toBeVisible({ timeout: SHORT_TIMEOUT });
    }).toPass({ timeout: VERY_LONG_TIMEOUT, intervals: [SHORT_TIMEOUT] });
  }

  // Request support: who the support is for -> support type -> support option -> comment -> submit.
  private async requestSupportForParty(request: actionRecord) {
    await performAction('selectAnEvent', { eventType: caseSummary.requestSupport });
    await performValidation('mainHeader', reviewSupport.mainHeader);
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: `${request.partyName} ${reviewSupport.whoIsTheSupportForOption}`,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.supporTypeHeader
    });
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: request.supportType,
      continueButton: reviewSupport.continueButton,
      headerToCheck: request.supportTypeHeader
    });
    await performAction('selectRadioButtonInYourSupport', {
      optionToSelect: request.supportOption,
      continueButton: reviewSupport.continueButton,
      headerToCheck: reviewSupport.addCommentLabel
    });
    await performAction('inputText', reviewSupport.addCommentLabel, request.comment);
    await performAction('clickButton', reviewSupport.continueButton);
    await performAction('clickButton', reviewSupport.submitButton);
  }
}
