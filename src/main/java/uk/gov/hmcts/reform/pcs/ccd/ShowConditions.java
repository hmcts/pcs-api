package uk.gov.hmcts.reform.pcs.ccd;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.util.Arrays;
import java.util.stream.Collectors;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class ShowConditions {

    public static final String NEVER_SHOW = "[STATE]=\"NEVER_SHOW\"";
    public static final String ENGLAND = "legislativeCountry=\"England\"";
    public static final String WALES = "legislativeCountry=\"Wales\"";
    public static final String PRIVATE_LANDLORD = "claimantTypePrivateLandlord=\"Yes\"";
    public static final String NOT_PRIVATE_LANDLORD = "claimantTypePrivateLandlord!=\"Yes\"";

    public static String stateEquals(State state) {
        return "[STATE]=\"%s\"".formatted(state.name());
    }

    public static String stateNotEquals(State state) {
        return "[STATE]!=\"%s\"".formatted(state.name());
    }

    public static String fieldEquals(String fieldId, Enum<?> value) {
        return "%s=\"%s\"".formatted(fieldId, getFieldValue(value));
    }

    public static String fieldNotEquals(String fieldId, Enum<?> value) {
        return "%s!=\"%s\"".formatted(fieldId, getFieldValue(value));
    }

    public static String fieldContains(String fieldId, Enum<?> value) {
        return "%sCONTAINS\"%s\"".formatted(fieldId, getFieldValue(value));
    }

    public static String and(String... conditions) {
        return String.join(" AND ", conditions);
    }

    public static String or(String... conditions) {
        return String.join(" OR ", conditions);
    }

    public static String featureFlagsEnabled(FeatureFlag... featureFlags) {
        return featureFlagConditions("YES", featureFlags);
    }

    // True when the flag is off or not set, so the flag-off journey still shows if the flags are missing.
    public static String featureFlagNotEnabled(FeatureFlag featureFlag) {
        return "featureFlags.%s!=\"YES\"".formatted(getCcdFieldName(featureFlag));
    }

    public static String featureFlagsDisabled(FeatureFlag... featureFlags) {
        return featureFlagConditions("NO", featureFlags);
    }

    private static String featureFlagConditions(String value, FeatureFlag... featureFlags) {
        return Arrays.stream(featureFlags)
            .map(featureFlag -> {
                String name = getCcdFieldName(featureFlag);
                return "featureFlags.%s=\"%s\"".formatted(name, value);
            })
            .collect(Collectors.joining(" AND "));
    }

    private static String getFieldValue(Enum<?> value) {
        if (value instanceof YesOrNo yesOrNo) {
            // CCD/ExUI models the built-in YesOrNo as title case rather than using the enum value name
            return yesOrNo.getValue();
        } else {
            return value.name();
        }
    }

    private static String getCcdFieldName(FeatureFlag featureFlag) {
        return switch (featureFlag) {
            case DEFENDANT_GENERAL_APPLICATIONS_R_2 -> "defendantGeneralApplicationsR2Enabled";
            case RELEASE_1_DOT_4 -> "release1dot4Enabled";
            case CUI_RESPOND_TO_CLAIM_LR -> "cuiRespondToClaimLrEnabled";
            case MAKE_ORDER -> "makeOrderEnabled";
            case ENFORCEMENT -> "enforcementEnabled";
            case DELETE_UNISSUED_CLAIM -> "deleteUnissuedClaimEnabled";
            case CASE_MANAGEMENT_R2 -> "caseManagementR2Enabled";
            case LR_PRIVATE_LANDLORD_MAKE_A_CLAIM -> "lrPrivateLandlordMakeAClaimEnabled";
            case BAILIFF_MANAGEMENT -> "bailiffManagementEnabled";
            case HEARING_AND_NOTIFICATION_TABS -> "hearingAndNotificationTabsEnabled";
            case RECORD_WARRANT_RETURN -> "recordWarrantReturnEnabled";
            case MANAGE_HEARING_R2 -> "manageHearingR2Enabled";
            case ASSESS_RISK_LEVEL -> "assessRiskLevelEnabled";
            default -> throw new IllegalArgumentException("Flag %s does not have a CCD field yet"
                                                              .formatted(featureFlag.name()));
        };
    }

}
