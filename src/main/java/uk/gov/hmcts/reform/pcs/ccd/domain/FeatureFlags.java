package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class FeatureFlags {

    private VerticalYesNo defendantGeneralApplicationsR2Enabled;
    private VerticalYesNo release1dot4Enabled;
    private VerticalYesNo cuiRespondToClaimLrEnabled;
    private VerticalYesNo makeOrderEnabled;
    private VerticalYesNo enforcementEnabled;
    private VerticalYesNo deleteUnissuedClaimEnabled;
    private VerticalYesNo caseManagementR2Enabled;
    private VerticalYesNo lrPrivateLandlordMakeAClaimEnabled;
    private VerticalYesNo bailiffManagementEnabled;
    private VerticalYesNo allocateEnforcementCaseEnabled;
    private VerticalYesNo hearingAndNotificationTabsEnabled;
    private VerticalYesNo recordWarrantReturnEnabled;
    private VerticalYesNo manageHearingR2Enabled;

    public static boolean isLrPrivateLandlordMakeAClaimEnabled(PCSCase caseData) {
        FeatureFlags featureFlags = caseData.getFeatureFlags();
        return featureFlags != null && featureFlags.getLrPrivateLandlordMakeAClaimEnabled() == VerticalYesNo.YES;
    }

}
