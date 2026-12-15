package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

@Component
@RequiredArgsConstructor
public class FeatureFlagView {

    private final FeatureToggleService featureToggleService;

    public void setCaseFields(PCSCase pcsCase) {
        pcsCase.setFeatureFlags(FeatureFlags.builder()
                                    .release1dot2Enabled(getFlag(FeatureFlag.RELEASE_1_DOT_2))
                                    .release1dot3Enabled(getFlag(FeatureFlag.RELEASE_1_DOT_3))
                                    .release1bEnabled(getFlag(FeatureFlag.RELEASE_1B))
                                    .release1dot4Enabled(getFlag(FeatureFlag.RELEASE_1_DOT_4))
                                    .caseWorkerEventsEnabled(getFlag(FeatureFlag.CASEWORKER_EVENTS))
                                    .walesMakeAClaimEnabled(getFlag(FeatureFlag.WALES_MAKE_A_CLAIM))
                                    .cuiRespondToClaimLrEnabled(getFlag(FeatureFlag.CUI_RESPOND_TO_CLAIM_LR))
                                    .makeOrderEnabled(getFlag(FeatureFlag.MAKE_ORDER))
                                    .enforcementEnabled(getFlag(FeatureFlag.ENFORCEMENT))
                                    .deleteUnissuedClaimEnabled(getFlag(FeatureFlag.DELETE_UNISSUED_CLAIM))
                                    .caseManagementR2Enabled(getFlag(FeatureFlag.CASE_MANAGEMENT_R2))
                                    .bailiffManagementEnabled(getFlag(FeatureFlag.BAILIFF_MANAGEMENT))
                                    .hearingAndNotificationTabsEnabled(
                                        chosenUsersOrRelease2(FeatureFlag.HEARING_AND_NOTIFICATION_TABS))
                                    .manageHearingR2Enabled(chosenUsersOrRelease2(FeatureFlag.MANAGE_HEARING_R2))
                                    .translationRequestsEnabled(getFlag(FeatureFlag.TRANSLATION_REQUESTS))
                                    .translationUploadEventEnabled(getFlag(FeatureFlag.TRANSLATION_UPLOAD_EVENT))
                                    .translationWorkspaceEnabled(getFlag(FeatureFlag.TRANSLATION_WORKSPACE))
                                    .build());
    }

    /** Case management release 2 gives the feature to all court staff; until then, only the users chosen for it. */
    private VerticalYesNo chosenUsersOrRelease2(FeatureFlag featureFlag) {
        return VerticalYesNo.from(featureToggleService.isEnabled(featureFlag)
                                      || featureToggleService.isEnabled(FeatureFlag.CASE_MANAGEMENT_R2));
    }

    private VerticalYesNo getFlag(FeatureFlag featureFlag) {
        return VerticalYesNo.from(featureToggleService.isEnabled(featureFlag));
    }

}
