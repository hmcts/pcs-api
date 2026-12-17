import {IAction} from '@utils/interfaces';
import {ClickTabAction} from '@utils/actions/element-actions/clickTab.action';
import {InputTextAction} from '@utils/actions/element-actions/inputText.action';
import {CheckAction} from '@utils/actions/element-actions/check.action';
import {SelectAction} from '@utils/actions/element-actions/select.action';
import {LoginAction} from '@utils/actions/custom-actions/login.action';
import {NavigateToUrlAction} from '@utils/actions/custom-actions/navigateToUrl.action';
import {CreateCaseAction} from '@utils/actions/custom-actions/createCase.action';
import {SelectEventAndGoAction} from '@utils/actions/custom-actions/selectEventAndGo.action';
import {ClickButtonAction} from '@utils/actions/element-actions/clickButton.action';
import {ClickRadioButtonAction} from '@utils/actions/element-actions/clickRadioButton.action';
import {UploadFileAction} from '@utils/actions/element-actions/uploadFile.action';
import {CreateCaseWalesAction} from '@utils/actions/custom-actions/createCaseWales.action';
import {SearchCaseAction} from '@utils/actions/custom-actions/searchCase.action';
import {signOutAction} from '@utils/actions/custom-actions/signOut.action';
import {GlobalSearchCaseAction} from '@utils/actions/custom-actions/commonComponent/globalSearch.action';
import {ClickLinkAndVerifyNewTabTitleAction} from '@utils/actions/element-actions/clickLinkAndVerifyNewTabTitle.action';
import {ClickLinkAction} from '@utils/actions/element-actions/clickLink.action';
import {CreateCaseAPIAction} from '@utils/actions/custom-actions/createCaseAPI.action';
import {ExpandSummaryAction, InputDateAction} from '@utils/actions/element-actions';
import {FeeAndPayAction } from '@utils/actions/custom-actions/commonComponent/feeAndPay.action';
import {CaseFlagAction } from '@utils/actions/custom-actions/commonComponent/caseFlag.action';
import {CaseLinking } from '@utils/actions/custom-actions/commonComponent/caseLinking.action';
import {LinkSolicitorAPIAction} from '@utils/actions/custom-actions/linkSolicitorAPI.action';
import {RespondToAClaimAction} from '@utils/actions/custom-actions/custom-actions-respondToAClaimLR/respondToAClaim.action';
import {DocumentsAction} from "@utils/actions/custom-actions/documentsLR.action";
import {RecordAnswers} from "@utils/actions/custom-actions";
import {RetryOnCallBackError} from '@utils/actions/element-actions/reTryOnCallBackError.action';
import {YourSupportAction} from '@utils/actions/custom-actions/commonComponent/yourSupport.action';
import {RemoveFileAction} from '@utils/actions/element-actions/removeFile.action';
import {FetchPINsAndValidateAccessCodeAPIAction} from '@utils/actions/custom-actions/fetchPINsAndValidateAccessCodeAPI.action';
import { LaunchDarklyAction } from '@utils/actions/custom-actions/launchDarkly.action';
import { HearingsHmcAction } from '@utils/actions/custom-actions/commonComponent/hearingsHmc.action';



export class ActionRegistry {
  private static actions: Map<string, IAction> = new Map<string, IAction>([
    ['clickButton', new ClickButtonAction()],
    ['clickButtonAndVerifyPageNavigation', new ClickButtonAction()],
    ['verifyPageAndClickButton', new ClickButtonAction()],
    ['clickTab', new ClickTabAction()],
    ['clickRadioButton', new ClickRadioButtonAction()],
    ['inputText', new InputTextAction()],
    ['inputDate', new InputDateAction()],
    ['check', new CheckAction()],
    ['selectAnEvent', new CreateCaseAction()],
    ['selectEventAndGo', new SelectEventAndGoAction()],
    ['uncheck', new CheckAction()],
    ['select', new SelectAction()],
    ['expandSummary', new ExpandSummaryAction()],
    ['createUserAndLogin', new LoginAction()],
    ['createUser', new LoginAction()],
    ['login', new LoginAction()],
    ['generateCitizenAccessToken', new LoginAction()],
    ['navigateToUrl', new NavigateToUrlAction()],
    ['signOut', new signOutAction()],
    ['uploadFile', new UploadFileAction()],
    ['selectAddress', new CreateCaseAction()],
    ['submitAddressCheckYourAnswers', new CreateCaseAction()],
    ['extractCaseIdFromAlert', new CreateCaseAction()],
    ['selectResumeClaimOption', new CreateCaseAction()],
    ['selectClaimantType', new CreateCaseAction()],
    ['addDefendantDetails', new CreateCaseAction()],
    ['selectRentArrearsPossessionGround', new CreateCaseAction()],
    ['selectJurisdictionCaseTypeEvent', new CreateCaseAction()],
    ['enterTestAddressManually', new CreateCaseAction()],
    ['createCaseAPI', new CreateCaseAPIAction()],
    ['submitCaseAPI', new CreateCaseAPIAction()],
    ['deleteCaseRole', new CreateCaseAPIAction()],
    ['getCaseAPI', new CreateCaseAPIAction()],
    ['getCaseAPIForLR', new CreateCaseAPIAction()],
    ['getCaseAPIDynamic', new CreateCaseAPIAction()],
    ['linkSolicitorAPI', new LinkSolicitorAPIAction()],
    ['fetchCurrentUserAPI', new CreateCaseAPIAction()],
    ['createCaseAPIDynamicUsers', new CreateCaseAPIAction()],
    ['submitCaseAPIDynamicUsers', new CreateCaseAPIAction()],
    ['makeAnApplicationAPI', new CreateCaseAPIAction()],
    ['makeAnApplicationAPIForLR', new CreateCaseAPIAction()],
    ['midEventRespondPossessionClaimLRAPI', new CreateCaseAPIAction()],
    ['submitPossessionClaimResponseLRAPI', new CreateCaseAPIAction()],
    ['updatePaymentAPI', new CreateCaseAPIAction()],
    ['manageHearingAPI', new CreateCaseAPIAction()],
    ['updateCaseStateAPI', new CreateCaseAPIAction()],
    ['midEventRespondPossessionClaimCitizenAPI', new CreateCaseAPIAction()],
    ['fetchPINsAPI', new FetchPINsAndValidateAccessCodeAPIAction()],
    ['validateAccessCodeAPI', new FetchPINsAndValidateAccessCodeAPIAction()],
    ['submitPossessionClaimResponseCitizenAPI', new CreateCaseAPIAction()],
    ['selectClaimType', new CreateCaseAction()],
    ['selectClaimantName', new CreateCaseAction()],
    ['selectClaimantDetails', new CreateCaseWalesAction()],
    ['validateExemptLandlordCaseDetails', new CreateCaseWalesAction()],
    ['selectDocumentsYouVeUploadedCheckList',new CreateCaseWalesAction()],
    ['selectContactPreferences', new CreateCaseAction()],
    ['housingPossessionClaim', new CreateCaseAction()],
    ['selectGroundsForPossession', new CreateCaseAction()],
    ['selectPreActionProtocol', new CreateCaseAction()],
    ['selectMediationAndSettlement', new CreateCaseAction()],
    ['selectNoticeOfYourIntention', new CreateCaseAction()],
    ['selectNoticeDetails', new CreateCaseAction()],
    ['selectNoticeDetailsWales', new CreateCaseAction()],
    ['selectBorderPostcode', new CreateCaseAction()],
    ['selectYourPossessionGrounds', new CreateCaseAction()],
    ['selectOtherGrounds', new CreateCaseAction()],
    ['selectTenancyOrLicenceDetails', new CreateCaseAction()],
    ['enterReasonForPossession', new CreateCaseAction()],
    ['reloginAndFindTheCase', new CreateCaseAction()],
    ['selectRentArrearsOrBreachOfTenancy', new CreateCaseAction()],
    ['provideRentDetails', new CreateCaseAction()],
    ['selectDailyRentAmount', new CreateCaseAction()],
    ['selectClaimantCircumstances', new CreateCaseAction()],
    ['provideDetailsOfRentArrears', new CreateCaseAction()],
    ['selectMoneyJudgment', new CreateCaseAction()],
    ['selectLanguageUsed', new CreateCaseAction()],
    ['selectDefendantCircumstances', new CreateCaseAction()],
    ['selectApplications', new CreateCaseAction()],
    ['completingYourClaim', new CreateCaseAction()],
    ['selectAdditionalReasonsForPossession', new CreateCaseAction()],
    ['selectUnderlesseeOrMortgageeEntitledToClaim', new CreateCaseAction()],
    ['selectUnderlesseeMortgageeDetails', new CreateCaseAction()],
    ['enterReasonForDemotionOrder', new CreateCaseAction()],
    ['enterReasonForSuspensionAndDemotionOrder', new CreateCaseAction()],
    ['selectStatementOfExpressTerms', new CreateCaseAction()],
    ['selectAlternativesToPossession', new CreateCaseAction()],
    ['selectHousingAct', new CreateCaseAction()],
    ['enterReasonForSuspensionOrder', new CreateCaseAction()],
    ['searchCaseFromFindCase', new SearchCaseAction()],
    ['searchCase', new SearchCaseAction()],
    ['filterCaseFromCaseList', new SearchCaseAction()],
    ['accessingTheSearch', new GlobalSearchCaseAction()],
    ['searchByCaseReference', new GlobalSearchCaseAction()],
    ['invalidCaseReferenceSearch', new GlobalSearchCaseAction()],
    ['changeSearchLink', new GlobalSearchCaseAction()],
    ['submitGlobalSearch', new GlobalSearchCaseAction()],
    ['executeSearch', new GlobalSearchCaseAction()],
    ['validateResults', new GlobalSearchCaseAction()],
    ['validateResultsWithRetry', new GlobalSearchCaseAction()],
    ['selectClaimingCosts', new CreateCaseAction()],
    ['wantToUploadDocuments', new CreateCaseAction()],
    ['uploadAdditionalDocs', new CreateCaseAction()],
    ['clickButtonAndWaitForElement', new ClickButtonAction()],
    ['selectProhibitedConductStandardContract', new CreateCaseWalesAction()],
    ['selectOccupationContractOrLicenceDetails', new CreateCaseWalesAction()],
    ['provideMoreDetailsOfClaim', new CreateCaseAction()],
    ['clickLink', new ClickLinkAction()],
    ['clickLinkAndVerifyNewTabTitle', new ClickLinkAndVerifyNewTabTitleAction()],
    ['selectStatementOfTruth', new CreateCaseAction()],
    ['selectAsb', new CreateCaseWalesAction()],
    ['requiredDocumentsUpload', new CreateCaseWalesAction()],
    ['payClaimFee', new CreateCaseAction()],
    ['claimSaved', new CreateCaseAction()],
    ['validateDefendantDetails', new CreateCaseAction()],
    ['validateClaimantDetails', new CreateCaseAction()],
    ['validateCaseNotesDetails', new CreateCaseAction()],
    ['validateCaseSummaryDetails', new CreateCaseAction()],
    ['addCaseNotes', new CreateCaseAction()],
    ['validateCaseFileViewFolders', new CreateCaseAction()],
    ['validateCaseFileViewIndividualFolder', new CreateCaseAction()],
    ['validateCaseListTable', new CreateCaseAction()],
    ['validateTabAccess', new CreateCaseAction()],
    ['validateTabNotPresent', new CreateCaseAction()],
    ['selectRespondToClaimContactPreferences', new RespondToAClaimAction()],
    ['navigateToSummaryPage', new RespondToAClaimAction()],
    ['deleteDraftResponseOption', new RespondToAClaimAction()],
    ['confirmDeleteDraftResponse', new RespondToAClaimAction()],
    ['getAddressInfo', new RespondToAClaimAction()],
    ['validateDropDownValues', new RespondToAClaimAction()],
    ['selectPaymentTypePBA', new FeeAndPayAction()],
    ['selectPaymentByCard', new FeeAndPayAction()],
    ['enterPaymentDetails', new FeeAndPayAction()],
    ['verifyStatusInHistoryAndSummaryTab', new FeeAndPayAction()],
    ['clickPayNowLink', new FeeAndPayAction()],
    ['backDateTheCasePaymentAPI', new FeeAndPayAction()],
    ['whereShouldThisFlagBeAdded', new CaseFlagAction()],
    ['selectFlagType', new CaseFlagAction()],
    ['selectSpecialMeasureForFlag', new CaseFlagAction()],
    ['addCommentsForFlag', new CaseFlagAction()],
    ['confirmStatusForFlag', new CaseFlagAction()],
    ['clickChangeLinkForRow', new CaseFlagAction()],
    ['reviewFlagDetails', new CaseFlagAction()],
    ['viewCaseFlags', new CaseFlagAction()],
    ['manageCaseFlags', new CaseFlagAction()],
    ['makeFlagInactive', new CaseFlagAction()],
    ['navigateToCaseSummary', new CaseFlagAction()],
    ['canCreateCaseLevelFlag', new CaseFlagAction()],
    ['canCreatePartyLevelFlag', new CaseFlagAction()],
    ['canManageCaseLevelFlag', new CaseFlagAction()],
    ['canManagePartyLevelFlag', new CaseFlagAction()],
    ['canViewCaseAndPartyFlag', new CaseFlagAction()],
    ['handleChallengedAccess', new CaseFlagAction()],
    ['selectCasesToLink', new CaseLinking()],
    ['selectCasesToUnLink', new CaseLinking()],
    ['verifyLinkedCases', new CaseLinking()],
    ['navigateToCaseSummary', new CaseLinking()],
    ['canLinkCases', new CaseLinking()],
    ['canManageCases', new CaseLinking()],
    ['canViewLinkedCases', new CaseLinking()],
    ['handleJudgeBookingPage', new CaseLinking()],
    ['createCases', new CaseLinking()],
    ['handleJudgeBookingPage', new CaseFlagAction()],
    ['handleJudgeBookingPageForCaseFlags', new CaseFlagAction()],
    ['handleJudgeBookingPageForGlobalSearch', new GlobalSearchCaseAction()],
    ['searchResults', new GlobalSearchCaseAction()],
    ['enterPaymentDetails', new FeeAndPayAction()],
    ['requestRemission', new FeeAndPayAction()],
    ['requestRefund', new FeeAndPayAction()],
    ['approveRefund', new FeeAndPayAction()],
    ['rejectRefund', new FeeAndPayAction()],
    ['noticeOfChange', new CreateCaseAction()],
    ['clientDetails', new CreateCaseAction()],
    ['checkAndSubmit', new CreateCaseAction()],
    ['verifyChangeLink', new CreateCaseAction()],
    ['validateErrorPage', new CreateCaseAction()],
    ['noticeOfChangeSuccessful', new CreateCaseAction()],
    ['createPartialClaimDetails', new CreateCaseAction()],
    ['resumePartialClaim', new CreateCaseAction()],
    ['navigateToSummaryPage', new DocumentsAction()],
    ['uploadAdditionalDocumentsInfo', new DocumentsAction()],
    ['verifyDocumentRelatesToApplication', new DocumentsAction()],
    ['uploadFiles', new DocumentsAction()],
    ['uploadAdditionalDocsLR', new DocumentsAction()],
    ['selectDocumentRelatingTo', new DocumentsAction()],
    ['selectDocumentRelatingToCC', new DocumentsAction()],
    ['updatePaymentAPILRCC', new CreateCaseAPIAction()],
    ['verifyPdfLinks', new DocumentsAction()],
    ['recordUserEntry', new RecordAnswers()],
    ['retrieveCYATableDataLR', new DocumentsAction()],
    ['validateCYAForLR', new DocumentsAction()],
    ['readDocumentsSubmit', new DocumentsAction()],
    ['selectAnEvent', new CreateCaseAction()],
    ['reTryOnCallBackError', new RetryOnCallBackError()],
    ['confirmStatusForFlag', new CaseFlagAction()],
    ['selectRadioButtonInYourSupport', new YourSupportAction()],
    ['validateChallengedAccessLink', new GlobalSearchCaseAction()],
    ['requestChallengedAccess', new GlobalSearchCaseAction()],
    ['removeFile', new RemoveFileAction()],
    ['getAllPartyDetails', new CreateCaseAction()],
    ['submitPossessionClaimResponseLRAPI', new CreateCaseAPIAction()],
    ['midEventRespondPossessionClaimLRAPI', new CreateCaseAPIAction()],
    ['removeFile', new RemoveFileAction()],
    ['getAllPartyDetails', new CreateCaseAction()],
    ['skipTestIfFlagOff', new LaunchDarklyAction()],
    ['enforceCaseAPI', new CreateCaseAPIAction()],
    ['clickLinkByAriaLabel', new ClickLinkAction()],
    ['openHearingsTab', new HearingsHmcAction()],
    ['requestHearing', new HearingsHmcAction()],
    ['amendHearingDuration', new HearingsHmcAction()],
    ['cancelHearing', new HearingsHmcAction()],
  ]);

  static getAction(actionName: string): IAction {
    const action = this.actions.get(actionName);
    if (!action) {
      throw new Error(`Action '${actionName}' is not registered. Available actions: ${Array.from(this.actions.keys()).join(', ')}`);
    }
    return action;
  }

  static getAvailableActions(): string[] {
    return Array.from(this.actions.keys());
  }
}
