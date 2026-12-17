package uk.gov.hmcts.reform.pcs.ccd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ALLOCATE_ENFORCEMENT_CASE;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.BAILIFF_MANAGEMENT;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASE_MANAGEMENT_R2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CUI_RESPOND_TO_CLAIM_LR;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.DEFENDANT_GENERAL_APPLICATIONS_R_2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.DELETE_UNISSUED_CLAIM;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.HEARING_AND_NOTIFICATION_TABS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.MAKE_ORDER;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.MANAGE_HEARING_R2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RECORD_WARRANT_RETURN;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_4;

class ShowConditionsTest {

    private static final Map<FeatureFlag, String> CCD_FIELDS_BY_FLAG = Map.ofEntries(
        Map.entry(DEFENDANT_GENERAL_APPLICATIONS_R_2, "featureFlags.defendantGeneralApplicationsR2Enabled"),
        Map.entry(RELEASE_1_DOT_4, "featureFlags.release1dot4Enabled"),
        Map.entry(CUI_RESPOND_TO_CLAIM_LR, "featureFlags.cuiRespondToClaimLrEnabled"),
        Map.entry(MAKE_ORDER, "featureFlags.makeOrderEnabled"),
        Map.entry(ENFORCEMENT, "featureFlags.enforcementEnabled"),
        Map.entry(RECORD_WARRANT_RETURN, "featureFlags.recordWarrantReturnEnabled"),
        Map.entry(DELETE_UNISSUED_CLAIM, "featureFlags.deleteUnissuedClaimEnabled"),
        Map.entry(CASE_MANAGEMENT_R2, "featureFlags.caseManagementR2Enabled"),
        Map.entry(HEARING_AND_NOTIFICATION_TABS, "featureFlags.hearingAndNotificationTabsEnabled"),
        Map.entry(BAILIFF_MANAGEMENT, "featureFlags.bailiffManagementEnabled"),
        Map.entry(ALLOCATE_ENFORCEMENT_CASE, "featureFlags.allocateEnforcementCaseEnabled"),
        Map.entry(MANAGE_HEARING_R2, "featureFlags.manageHearingR2Enabled"),
        Map.entry(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM, "featureFlags.lrPrivateLandlordMakeAClaimEnabled")
    );

    @Test
    void shouldCreateShowConditionForStateEquals() {
        assertThat(ShowConditions.stateEquals(State.AWAITING_SUBMISSION_TO_HMCTS))
            .isEqualTo("[STATE]=\"AWAITING_SUBMISSION_TO_HMCTS\"");
    }

    @Test
    void shouldCreateShowConditionForStateNotEquals() {
        assertThat(ShowConditions.stateNotEquals(State.AWAITING_SUBMISSION_TO_HMCTS))
            .isEqualTo("[STATE]!=\"AWAITING_SUBMISSION_TO_HMCTS\"");
    }

    @Test
    void shouldCreateShowConditionForFieldEquals() {
        assertThat(ShowConditions.fieldEquals("testFieldId1", TestEnum.GREEN))
            .isEqualTo("testFieldId1=\"GREEN\"");
    }

    @Test
    void shouldCreateShowConditionForFieldContains() {
        assertThat(ShowConditions.fieldContains("testFieldId1", TestEnum.BLUE))
            .isEqualTo("testFieldId1CONTAINS\"BLUE\"");
    }

    @ParameterizedTest
    @MethodSource("joinWithAndScenarios")
    void shouldJoinShowConditionsWithAnd(List<String> conditions, String expected) {
        assertThat(ShowConditions.and(conditions.toArray(String[]::new))).isEqualTo(expected);
    }

    private static Stream<Arguments> joinWithAndScenarios() {
        return Stream.of(
            argumentSet("no params", List.of(), ""),
            argumentSet("one param", List.of("a"), "a"),
            argumentSet("two params", List.of("a", "b"), "a AND b"),
            argumentSet("three params", List.of("a", "b", "c"), "a AND b AND c")
        );
    }

    @ParameterizedTest
    @MethodSource("joinWithOrScenarios")
    void shouldJoinShowConditionsWithOr(List<String> conditions, String expected) {
        assertThat(ShowConditions.or(conditions.toArray(String[]::new))).isEqualTo(expected);
    }

    private static Stream<Arguments> joinWithOrScenarios() {
        return Stream.of(
            argumentSet("no params", List.of(), ""),
            argumentSet("one param", List.of("a"), "a"),
            argumentSet("two params", List.of("a", "b"), "a OR b"),
            argumentSet("three params", List.of("a", "b", "c"), "a OR b OR c")
        );
    }

    @Test
    void shouldReturnEmptyShowConditionWhenNoFeatureFlags() {
        assertThat(ShowConditions.featureFlagsEnabled()).isEmpty();
    }

    @Test
    void shouldCreateShowConditionForDisabledFeatureFlag() {
        assertThat(ShowConditions.featureFlagsDisabled(RELEASE_1_DOT_4))
            .isEqualTo("featureFlags.release1dot4Enabled=\"NO\"");
    }

    @ParameterizedTest
    @MethodSource("supportedFeatureFlags")
    void shouldCreateShowConditionForSupportedFeatureFlag(FeatureFlag featureFlag) {
        assertThat(ShowConditions.featureFlagsEnabled(featureFlag))
            .isEqualTo(enabled(featureFlag));
    }

    @ParameterizedTest
    @MethodSource("unsupportedFeatureFlags")
    void shouldThrowExceptionForFeatureFlagWithNoCcdField(FeatureFlag featureFlag) {
        assertThatThrownBy(() -> ShowConditions.featureFlagsEnabled(featureFlag))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Flag %s does not have a CCD field yet", featureFlag.name());
    }

    @ParameterizedTest
    @MethodSource("featureFlagCombinations")
    void shouldJoinMultipleFeatureFlagsWithAnd(List<FeatureFlag> featureFlags, String expected) {
        assertThat(ShowConditions.featureFlagsEnabled(featureFlags.toArray(FeatureFlag[]::new)))
            .isEqualTo(expected);
    }

    private static Stream<FeatureFlag> supportedFeatureFlags() {
        return CCD_FIELDS_BY_FLAG.keySet().stream();
    }

    private static Stream<FeatureFlag> unsupportedFeatureFlags() {
        return Arrays.stream(FeatureFlag.values())
            .filter(flag -> !CCD_FIELDS_BY_FLAG.containsKey(flag));
    }

    private static Stream<Arguments> featureFlagCombinations() {
        return Stream.of(
            argumentSet("two flags",
                        List.of(CASE_MANAGEMENT_R2, CUI_RESPOND_TO_CLAIM_LR),
                        enabled(CASE_MANAGEMENT_R2) + " AND " + enabled(CUI_RESPOND_TO_CLAIM_LR)),
            argumentSet("two flags, order preserved",
                        List.of(CUI_RESPOND_TO_CLAIM_LR, CASE_MANAGEMENT_R2),
                        enabled(CUI_RESPOND_TO_CLAIM_LR) + " AND " + enabled(CASE_MANAGEMENT_R2)),
            argumentSet("three flags",
                        List.of(CASE_MANAGEMENT_R2, RELEASE_1_DOT_4, ENFORCEMENT),
                        enabled(CASE_MANAGEMENT_R2) + " AND " + enabled(RELEASE_1_DOT_4)
                            + " AND " + enabled(ENFORCEMENT))
        );
    }

    private static String enabled(FeatureFlag featureFlag) {
        return CCD_FIELDS_BY_FLAG.get(featureFlag) + "=\"YES\"";
    }

    private enum TestEnum {
        RED,
        GREEN,
        BLUE
    }
}
