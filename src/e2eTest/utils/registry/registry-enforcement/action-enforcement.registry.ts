import { IAction } from '@utils/interfaces/action.interface';
import { ClickTabAction } from '@utils/actions/element-actions/clickTab.action';
import { InputTextAction } from '@utils/actions/element-actions/inputText.action';
import { CheckAction } from '@utils/actions/element-actions/check.action';
import { SelectAction } from '@utils/actions/element-actions/select.action';
import { SelectEventAndGoAction } from '@utils/actions/custom-actions/selectEventAndGo.action';
import { NavigateToUrlAction } from '@utils/actions/custom-actions/navigateToUrl.action';
import { ClickButtonAction } from '@utils/actions/element-actions/clickButton.action';
import { ClickRadioButtonAction } from '@utils/actions/element-actions/clickRadioButton.action';
import { LoginAction } from '@utils/actions/custom-actions/login.action';
import { SearchCaseAction } from '@utils/actions/custom-actions/searchCase.action';
import { EnforcementAction } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { CreateCaseAPIAction } from '@utils/actions/custom-actions/createCaseAPI.action';
import { ExpandSummaryAction, UploadFileAction } from '@utils/actions/element-actions';
import { ClickLinkAndVerifyNewTabTitleAction } from '@utils/actions/element-actions/clickLinkAndVerifyNewTabTitle.action';
import { RetryOnCallBackError } from '@utils/actions/element-actions/reTryOnCallBackError.action';
import { ErrorValidationAction } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcementErrorValidation.action';
import { RemoveFileAction } from '@utils/actions/element-actions/removeFile.action';
import { BreathingSpaceCaseworkerAction } from '@utils/actions/custom-actions/custom-actions-enforcement/breathingSpaceCaseworker.action';

export class ActionEnforcementRegistry {
  private static actions: Map<string, IAction> = new Map<string, IAction>([
    ['clickButton', new ClickButtonAction()],
    ['clickButtonAndVerifyPageNavigation', new ClickButtonAction()],
    ['verifyPageAndClickButton', new ClickButtonAction()],
    ['clickTab', new ClickTabAction()],
    ['inputText', new InputTextAction()],
    ['check', new CheckAction()],
    ['select', new SelectAction()],
    ['selectEventAndGo', new SelectEventAndGoAction()],
    ['login', new LoginAction()],
    ['navigateToUrl', new NavigateToUrlAction()],
    ['clickRadioButton', new ClickRadioButtonAction()],
    ['clickLinkAndVerifyNewTabTitle', new ClickLinkAndVerifyNewTabTitleAction()],
    ['removeFile', new RemoveFileAction()],
    ['reTryOnCallBackError', new RetryOnCallBackError()],
    ['expandSummary', new ExpandSummaryAction()],
    ['filterCaseFromCaseList', new SearchCaseAction()],
    ['validateWritOrWarrantFeeAmount', new EnforcementAction()],
    ['validateGetQuoteFromBailiffLink', new EnforcementAction()],
    ['deleteDraftApplication', new EnforcementAction()],
    ['selectApplicationType', new EnforcementAction()],
    ['confirmClaimTransferredToHighCourt', new EnforcementAction()],
    ['selectHaveHiredHCEO', new EnforcementAction()],
    ['nameYourHCEO', new EnforcementAction()],
    ['selectNameAndAddressForEviction', new EnforcementAction()],
    ['confirmDefendantsDOB', new EnforcementAction()],
    ['enterDefendantsDOB', new EnforcementAction()],
    ['getDefendantDetails', new EnforcementAction()],
    ['selectPeopleWhoWillBeEvicted', new EnforcementAction()],
    ['selectPeopleYouWantToEvict', new EnforcementAction()],
    ['selectPermissionFromJudge', new EnforcementAction()],
    ['selectEveryoneLivingAtTheProperty', new EnforcementAction()],
    ['selectRiskPosedByEveryoneAtProperty', new EnforcementAction()],
    ['provideRiskPosedByEveryoneAtProperty', new EnforcementAction()],
    ['provideHowDefendantReturnToProperty', new EnforcementAction()],
    ['selectVulnerablePeopleInTheProperty', new EnforcementAction()],
    ['provideDetailsBasedOnRadioOptionSelection', new EnforcementAction()],
    ['createCaseAPI', new CreateCaseAPIAction()],
    ['submitCaseAPI', new CreateCaseAPIAction()],
    ['deleteCaseRole', new CreateCaseAPIAction()],
    ['enforceCaseAPI', new CreateCaseAPIAction()],
    ['provideMoneyOwed', new EnforcementAction()],
    ['provideLegalCosts', new EnforcementAction()],
    ['provideLandRegistryFees', new EnforcementAction()],
    ['provideAmountToRePay', new EnforcementAction()],
    ['validateAmountToRePayTable', new EnforcementAction()],
    ['selectLanguageUsed', new EnforcementAction()],
    ['confirmSuspendedOrder', new EnforcementAction()],
    ['selectStatementOfTruth', new EnforcementAction()],
    ['selectStatementOfTruthWrit', new EnforcementAction()],
    ['uploadEvidenceThatDefendantsAreAtProperty', new EnforcementAction()],
    ['inputErrorValidation', new EnforcementAction()],
    ['generateRandomString', new EnforcementAction()],
    ['errorValidationYourApplicationPage', new ErrorValidationAction()],
    ['errorValidationNameAndAddressForEvictionPage', new ErrorValidationAction()],
    ['errorValidationConfirmDefendantsDOBPage', new ErrorValidationAction()],
    ['errorValidationEnterDefendantsDOBPage', new ErrorValidationAction()],
    ['errorValidationRiskPosedByEveryonePage', new ErrorValidationAction()],
    ['errorValidationViolentOrAggressiveBehaviourPage', new ErrorValidationAction()],
    ['errorValidationVulnerablePeoplePage', new ErrorValidationAction()],
    ['errorValidationMoneyOwedPage', new ErrorValidationAction()],
    ['errorValidationLegalCostsPage', new ErrorValidationAction()],
    ['errorValidationLandRegistryFeePage', new ErrorValidationAction()],
    ['errorValidationRepaymentsPage', new ErrorValidationAction()],
    ['errorValidationLanguageUsedPage', new ErrorValidationAction()],
    ['errorValidationSuspendOrderPage', new ErrorValidationAction()],
    ['errorValidationSOT1Page', new ErrorValidationAction()],
    ['errorValidationSOT2Page', new ErrorValidationAction()],
    ['errorValidationSOTWritPage', new ErrorValidationAction()],
    ['errorValidationConfirmHCEOHiredPage', new ErrorValidationAction()],
    ['errorValidationYourHCEOPage', new ErrorValidationAction()],
    ['errorValidationHowDefendantsEnteredPage', new ErrorValidationAction()],
    ['errorValidationExplainHowDefendantsEnteredPage', new ErrorValidationAction()],
    ['errorValidationPeopleYouWantToEvictPage', new ErrorValidationAction()],
    ['errorValidationPeopleWhoWillBeEvictedPage', new ErrorValidationAction()],
    ['uploadFile', new UploadFileAction()],
    ['validatePrePopulatedData', new EnforcementAction()],
    ['updatePaymentAPI', new CreateCaseAPIAction()],
    ['isDefendantInBreathingSpace', new EnforcementAction()],
    ['isDefendantInBreathingSpace', new EnforcementAction()],
    ['continueFromCYAPage', new EnforcementAction()],
    ['selectPayClaimFee', new EnforcementAction()],
    ['resumeDraftApplication', new EnforcementAction()],
    ['getCaseAPI', new CreateCaseAPIAction()],
    ['errorValidationIsDefendantInBreathingSpacePage', new ErrorValidationAction()],
    ['errorValidationMissedPaymentsPage', new ErrorValidationAction()],
    ['cannotApplyForWarrantInfo', new EnforcementAction()],
    ['errorValidationCannotApplyForWarrantPage', new ErrorValidationAction()],
    ['missedPayments', new EnforcementAction()],
    ['payEnforcementFee', new EnforcementAction()],
    ['selectPaymentTypePBA', new EnforcementAction()],
    ['verifyFeeStatusInServiceTab', new EnforcementAction()],
    ['selectPaymentByCard', new EnforcementAction()],
    ['enterPaymentDetails', new EnforcementAction()],
    ['createPaidPossessionClaim', new BreathingSpaceCaseworkerAction()],
    ['loginAsExUiClaimantUser', new BreathingSpaceCaseworkerAction()],
    ['loginAsHearingCentreTeamLeader', new BreathingSpaceCaseworkerAction()],
    ['openCreatedCaseAsLocalAuthority', new BreathingSpaceCaseworkerAction()],
    ['openCreatedCaseSummary', new BreathingSpaceCaseworkerAction()],
    ['searchAndOpenCreatedCase', new BreathingSpaceCaseworkerAction()],
    ['signOutCurrentUser', new BreathingSpaceCaseworkerAction()],
    ['selectEnterBreathingSpaceEvent', new BreathingSpaceCaseworkerAction()],
    ['assertEnterBreathingSpaceFormContent', new BreathingSpaceCaseworkerAction()],
    ['triggerInvalidBreathingSpaceDetailsAndAssertErrors', new BreathingSpaceCaseworkerAction()],
    ['fillBreathingSpaceForm', new BreathingSpaceCaseworkerAction()],
    ['continueToCheckYourAnswers', new BreathingSpaceCaseworkerAction()],
    ['assertCheckYourAnswers', new BreathingSpaceCaseworkerAction()],
    ['submitBreathingSpaceAndAssertConfirmation', new BreathingSpaceCaseworkerAction()],
    ['closeAndReturnToCaseDetails', new BreathingSpaceCaseworkerAction()],
    ['assertBreathingSpaceSummaryDetails', new BreathingSpaceCaseworkerAction()],
    ['assertEventAvailability', new BreathingSpaceCaseworkerAction()],
    ['refreshCaseAndAssertEventAvailability', new BreathingSpaceCaseworkerAction()],
    ['cancelEnforcementApplication', new BreathingSpaceCaseworkerAction()],
    ['enterBreathingSpaceAsCaseworkerInNewSession', new BreathingSpaceCaseworkerAction()],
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
