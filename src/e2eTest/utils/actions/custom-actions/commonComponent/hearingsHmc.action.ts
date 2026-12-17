import { Page } from '@playwright/test';
import { actionData, actionRecord, IAction } from '@utils/interfaces';
import { performAction, performValidation } from '@utils/controller';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import {
  cancelHMCHearing,
  hearingAdditionalInstructions,
  hearingAttendance,
  hearingChangeReasons,
  hearingConfirmation,
  hearingCreateEditSummary,
  hearingFacilities,
  hearingJudge,
  hearingLink,
  hearingPanel,
  hearingRequirements,
  hearingsTab,
  hearingStage,
  hearingTiming,
  hearingVenue,
  hearingViewEditSummary,
  hearingWelsh,
} from '@data/page-data-figma';

/*
 * ExUI Hearings tab journeys that go through HMC (HDPI-10359): request, amend and cancel a hearing.
 * ExUI pre-fills the request from pcs-api /serviceHearingValues, so the summary checks cover what pcs-api sends.
 * Every step goes through performAction / performValidation.
 */
export class HearingsHmcAction implements IAction {
  async execute(page: Page, action: string, fieldName?: actionData | actionRecord): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['openHearingsTab', () => this.openHearingsTab()],
      ['requestHearing', () => this.requestHearing((fieldName ?? {}) as actionRecord)],
      ['amendHearingDuration', () => this.amendHearingDuration()],
      ['cancelHearing', () => this.cancelHearing()],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  /**
   * Opens ExUI's HMC Hearings tab by URL. The case also has a PCS "Case hearings" tab, and clickTab's
   * name match is not exact, so clicking "Hearings" could open the wrong one.
   */
  private async openHearingsTab(): Promise<void> {
    await performAction('navigateToUrl',
      `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}/hearings`);
    await performValidation('text', { elementType: 'th', text: hearingsTab.currentAndUpcomingTableHeader });
  }

  /**
   * Walks ExUI's default screen flow, keeps the values pcs-api pre-filled and answers only what has no default.
   * params.priority: expected hearing priority on the summary (Standard or Urgent).
   * params.welshVenue: true when the case is in Wales, which adds the Welsh-language page (region 7).
   * params.partyCount: number of parties on the attendance page; pcs-api sends no hearing channel for them.
   */
  private async requestHearing(params: actionRecord): Promise<void> {
    await performAction('clickButton', hearingsTab.requestAHearingDynamicButton);

    await performValidation('mainHeader', hearingRequirements.mainHeader);
    await performAction('clickButton', hearingRequirements.continueButton);

    await performValidation('mainHeader', hearingFacilities.mainHeader);
    await performAction('clickRadioButton', {
      question: hearingFacilities.additionalSecurityQuestion,
      option: hearingFacilities.noRadioOption,
    });
    await performAction('clickButton', hearingFacilities.continueButton);

    await performValidation('mainHeader', hearingStage.mainHeader);
    await performAction('clickButton', hearingStage.continueButton);

    await performValidation('mainHeader', hearingAttendance.mainHeader);
    for (let i = 0; i < Number(params.partyCount ?? 0); i++) {
      await performAction('select', `${hearingAttendance.partyChannelSelectNameHidden}${i}`,
        hearingAttendance.inPersonDynamicSelectOption);
    }
    await performAction('clickButton', hearingAttendance.continueButton);

    await performValidation('mainHeader', hearingVenue.mainHeader);
    await performAction('clickButton', hearingVenue.continueButton);

    if (params.welshVenue) {
      await performValidation('mainHeader', hearingWelsh.mainHeader);
      await performAction('clickButton', hearingWelsh.continueButton);
    }

    await performValidation('mainHeader', hearingJudge.mainHeader);
    await performAction('clickRadioButton', {
      question: hearingJudge.specificJudgeQuestion,
      option: hearingJudge.noRadioOption,
    });
    await performAction('clickButton', hearingJudge.continueButton);

    await performValidation('mainHeader', hearingPanel.mainHeader);
    await performAction('clickRadioButton', {
      question: hearingPanel.panelQuestion,
      option: hearingPanel.noRadioOption,
    });
    await performAction('clickButton', hearingPanel.continueButton);

    // pcs-api sends no duration, so the length has to be entered
    await performValidation('mainHeader', hearingTiming.mainHeader);
    await performAction('inputText', hearingTiming.hoursTextLabel, hearingTiming.requestHoursInput);
    await performAction('clickButton', hearingTiming.continueButton);

    await performValidation('mainHeader', hearingLink.mainHeader);
    await performAction('clickButton', hearingLink.continueButton);

    await performValidation('mainHeader', hearingAdditionalInstructions.mainHeader);
    await performAction('clickButton', hearingAdditionalInstructions.continueButton);

    // Values pre-filled from pcs-api /serviceHearingValues
    await performValidation('formLabelValue', hearingCreateEditSummary.hearingStageTextLabel,
      hearingCreateEditSummary.firstPossessionHearingDynamic);
    await performValidation('formLabelValue', hearingCreateEditSummary.hearingPriorityTextLabel,
      (params.priority as string) ?? hearingCreateEditSummary.standardPriorityDynamic);
    if (params.welshVenue) {
      await performValidation('formLabelValue', hearingCreateEditSummary.hearingInWelshDynamicTextLabel,
        hearingCreateEditSummary.noDynamic);
    }

    await performAction('clickButton', hearingCreateEditSummary.submitRequestButton);
    await performValidation('mainHeader', hearingConfirmation.mainHeader);
  }

  private async amendHearingDuration(): Promise<void> {
    await performAction('clickButton', hearingsTab.viewDetailsDynamicButton);
    await performAction('clickLinkByAriaLabel', hearingViewEditSummary.hearingLengthChangeDynamicLink);

    await performValidation('mainHeader', hearingTiming.mainHeader);
    await performAction('inputText', hearingTiming.hoursTextLabel, hearingTiming.amendHoursInput);
    await performAction('clickButton', hearingTiming.continueButton);

    await performAction('clickButton', hearingViewEditSummary.submitUpdatedRequestButton);
    await performValidation('mainHeader', hearingChangeReasons.mainHeader);
    await performAction('check', hearingChangeReasons.adminRequestedChangeCheckbox);
    await performAction('clickButton', hearingChangeReasons.submitChangeRequestButton);
    await performValidation('mainHeader', hearingConfirmation.mainHeader);
  }

  /** ExUI returns to the Hearings tab after a cancel; there is no confirmation page. */
  private async cancelHearing(): Promise<void> {
    await performAction('clickButton', hearingsTab.cancelDynamicButton);
    await performValidation('mainHeader', cancelHMCHearing.mainHeader);
    await performAction('check', cancelHMCHearing.courtDisruptionCheckbox);
    await performAction('clickButton', cancelHMCHearing.continueButton);
  }
}
