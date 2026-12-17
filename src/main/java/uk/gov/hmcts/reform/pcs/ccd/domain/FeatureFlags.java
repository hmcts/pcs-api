package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class FeatureFlags {

    /**
     * No longer set. Kept in the definition while pcs-api releases still send it: the master pipeline imports this
     * definition into AAT before the release that stops sending it is deployed there, and CCD rejects callback data
     * with a field its definition lacks. Remove once every environment runs a release without it.
     */
    private VerticalYesNo release1bEnabled;
    private VerticalYesNo defendantGeneralApplicationsR2Enabled;
    private VerticalYesNo release1dot4Enabled;
    private VerticalYesNo cuiRespondToClaimLrEnabled;
    private VerticalYesNo makeOrderEnabled;
    private VerticalYesNo enforcementEnabled;
    private VerticalYesNo deleteUnissuedClaimEnabled;
    private VerticalYesNo caseManagementR2Enabled;
    private VerticalYesNo lrPrivateLandlordMakeAClaimEnabled;
    private VerticalYesNo bailiffManagementEnabled;
    private VerticalYesNo hearingAndNotificationTabsEnabled;
    private VerticalYesNo recordWarrantReturnEnabled;
    private VerticalYesNo manageHearingR2Enabled;
    private VerticalYesNo evictionSchedulingEnabled;

    public static boolean isLrPrivateLandlordMakeAClaimEnabled(PCSCase caseData) {
        FeatureFlags featureFlags = caseData.getFeatureFlags();
        return featureFlags != null && featureFlags.getLrPrivateLandlordMakeAClaimEnabled() == VerticalYesNo.YES;
    }

}
