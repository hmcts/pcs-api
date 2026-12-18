import { LoginAction, NavigateToUrlAction, CreateCaseAPIAction, CreateCaseAction } from "@utils/actions/custom-actions";
import { ErrorValidationAction } from "@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementErrorValidation.action";
import { ErrorValidationHOAction, HearingsAndOrdersAction } from "@utils/actions/custom-actions/custom-actions-hearingsAndOrder";
import { LaunchDarklyAction } from "@utils/actions/custom-actions/launchDarkly.action";
import { LinkSolicitorAPIAction } from "@utils/actions/custom-actions/linkSolicitorAPI.action";
import { CheckAction, ClickButtonAction, ClickRadioButtonAction, ClickTabAction, InputDateAction, InputTextAction, SelectAction, UploadFileAction } from "@utils/actions/element-actions";
import { ClickLinkAction } from "@utils/actions/element-actions/clickLink.action";
import { ClickSummaryAction } from "@utils/actions/element-actions/clickSummary.action";
import { RetryOnCallBackError } from "@utils/actions/element-actions/reTryOnCallBackError.action";
import { IAction } from "@utils/interfaces";


export class ActionHORegistry {
  private static actions: Map<string, IAction> = new Map<string, IAction>([
    ['check', new CheckAction()],
    ['uncheck', new CheckAction()],
    ['clickButton', new ClickButtonAction()],
    ['clickSummary', new ClickSummaryAction()],
    ['clickLink', new ClickLinkAction()],
    ['clickLinkAndVerifyNewTabTitle', new ClickLinkAction()],
    ['clickLinkAndVerifySameTabTitle', new ClickLinkAction()],
    ['clickRadioButton', new ClickRadioButtonAction()],
    ['clickTab', new ClickTabAction()],
    ['inputText', new InputTextAction()],
    ['inputDate', new InputDateAction()],
    ['select', new SelectAction()],
    ['uploadFile', new UploadFileAction()],
    ['login', new LoginAction()],
    ['createUser', new LoginAction()],
    ['navigateToUrl', new NavigateToUrlAction()],
    ['createCaseAPI', new CreateCaseAPIAction()],
    ['submitCaseAPI', new CreateCaseAPIAction()],
    ['deleteCaseRole', new CreateCaseAPIAction()],
    ['getCaseAPI', new CreateCaseAPIAction()],
    ['updatePaymentAPI', new CreateCaseAPIAction()],
    ['linkSolicitorAPI', new LinkSolicitorAPIAction()],
    ['makeAnApplicationAPI', new CreateCaseAPIAction()],
    ['manageHearingAPI', new CreateCaseAPIAction()],
    ['fetchCurrentUserAPI', new CreateCaseAPIAction()],
    ['submitPossessionClaimResponseLRAPI', new CreateCaseAPIAction()],
    ['midEventRespondPossessionClaimLRAPI', new CreateCaseAPIAction()],
    ['validateCaseFileViewFolders', new CreateCaseAction()],
    ['validateCaseFileViewIndividualFolder', new CreateCaseAction()],
    ['validateDefendantDetails', new HearingsAndOrdersAction()],
    ['validateClaimantDetails', new HearingsAndOrdersAction()],
    ['validateCaseSummaryDetails', new CreateCaseAction()],
    ['navigateToSummaryPage', new HearingsAndOrdersAction()],
    ['selectAnEvent', new HearingsAndOrdersAction()],
    ['assignTaskToMe', new HearingsAndOrdersAction()],
    ['reviewOrderAndValidate', new HearingsAndOrdersAction()],
    ['recordAndIssueOrder', new HearingsAndOrdersAction()],
    ['checkYourAnswersAndIssueOrder', new HearingsAndOrdersAction()],
    ['confirmOrderIssued', new HearingsAndOrdersAction()],
    ['makeAnOrderSuspendedPossession', new HearingsAndOrdersAction()],
    ['makeAnOrderOutrightPossession', new HearingsAndOrdersAction()],
    ['makeAnOrderStrikeOut', new HearingsAndOrdersAction()],
    ['selectDocumentToAmend', new HearingsAndOrdersAction()],
    ['changeCaseState', new HearingsAndOrdersAction()],
    ['confirmCaseStateChange', new HearingsAndOrdersAction()],
    ['getAllPartyDetails', new HearingsAndOrdersAction()],
    ['enterApplicationDetails', new HearingsAndOrdersAction()],
    ['confirmIfCourtHearingInNext14Days', new HearingsAndOrdersAction()],
    ['enterApplicationFeeDetails', new HearingsAndOrdersAction()],
    ['selectDynamicAppAndPartyDocRelatedTo', new HearingsAndOrdersAction()],
    ['uploadADocument', new HearingsAndOrdersAction()],
    ['confirmUpload', new HearingsAndOrdersAction()],
    ['confirmAmend', new HearingsAndOrdersAction()],
    ['enterApplicationConsentAndNotice', new HearingsAndOrdersAction()],
    ['verifyReferToJudge', new HearingsAndOrdersAction()],
    ['selectManageHearing', new HearingsAndOrdersAction()],
    ['editHearing', new HearingsAndOrdersAction()],
    ['cancelHearing', new HearingsAndOrdersAction()],
    ['confirmHearingCancelled', new HearingsAndOrdersAction()],
    ['verifyGenAppConfirm', new HearingsAndOrdersAction()],
    ['confirmHearingEdited', new HearingsAndOrdersAction()],
    ['uploadRelativeEvidence', new HearingsAndOrdersAction()],
    ['addReviewDates', new HearingsAndOrdersAction()],
    ['confirmReviewDatesAdded', new HearingsAndOrdersAction()],
    ['selectManageParty', new HearingsAndOrdersAction()],
    ['addNewPartyAddress', new HearingsAndOrdersAction()],
    ['addNewParty', new HearingsAndOrdersAction()],
    ['confirmAddParty', new HearingsAndOrdersAction()],
    ['addAHearing', new HearingsAndOrdersAction()],
    ['confirmAddHearing', new HearingsAndOrdersAction()],
    ['inputErrorValidation', new HearingsAndOrdersAction()],
    ['reTryOnCallBackError', new RetryOnCallBackError()],
    ['getAddressInfo', new HearingsAndOrdersAction()],
    ['selectParty', new HearingsAndOrdersAction()],
    ['updatePartyDetails', new HearingsAndOrdersAction()],
    ['verifySavedDraftOrderDetails', new HearingsAndOrdersAction()],
    ['makeAnOrderDetailsProvided', new HearingsAndOrdersAction()],
    ['verifyPreviewSectionNumberedList', new HearingsAndOrdersAction()],
    ['submitCheckYourAnswers', new HearingsAndOrdersAction()],
    ['clickPreviousAndValidateAnswersRetained', new HearingsAndOrdersAction()],
    ['cancelCheckYourAnswersAndValidate', new HearingsAndOrdersAction()],
    ['makeAnOrderRecitalSection', new HearingsAndOrdersAction()],
    ['makeAnOrderApplicationsSection', new HearingsAndOrdersAction()],
    ['makeAnOrderClaimSection', new HearingsAndOrdersAction()],
    ['makeAnOrderCostsSection', new HearingsAndOrdersAction()],
    ['makeAnOrderNoticeSection', new HearingsAndOrdersAction()],
    ['makeAnOrderStaffMessage', new HearingsAndOrdersAction()],
    ['validateMakeAnOrderErrors', new HearingsAndOrdersAction()],
    ['verifyAdjournmentAnswersRetained', new HearingsAndOrdersAction()],
    ['validateOrderPreview', new HearingsAndOrdersAction()],
    ['writeFreeformDecisionsInOrder', new HearingsAndOrdersAction()],
    ['confirmMakeJudicialOrder', new HearingsAndOrdersAction()],
    ['skipTestIfFlagOff', new LaunchDarklyAction()],
    ['errorValidationAddJudicialNotes', new ErrorValidationHOAction()],
      ]);

  static getAction(actionName: string): IAction {
    const action = this.actions.get(actionName);
    if (!action) {
      throw new Error(
        `Action '${actionName}' is not registered. Available actions: ${Array.from(this.actions.keys()).join(', ')}`
      );
    }
    return action;
  }

  static getAvailableActions(): string[] {
    return Array.from(this.actions.keys());
  }
}
