package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.BAILIFF_MANAGEMENT;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASEWORKER_EVENTS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASE_MANAGEMENT_R2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CUI_RESPOND_TO_CLAIM_LR;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.DELETE_UNISSUED_CLAIM;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.ENFORCEMENT;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.HEARING_AND_NOTIFICATION_TABS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.EVICTION_SCHEDULING;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.MAKE_ORDER;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.MANAGE_HEARING_R2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RECORD_WARRANT_RETURN;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_3;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_4;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1B;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.WALES_MAKE_A_CLAIM;

@ExtendWith(MockitoExtension.class)
class FeatureFlagViewTest {

    private static final Map<FeatureFlag, Function<FeatureFlags, VerticalYesNo>> FLAG_GETTERS = Map.ofEntries(
        Map.entry(CASEWORKER_EVENTS, FeatureFlags::getCaseWorkerEventsEnabled),
        Map.entry(RELEASE_1_DOT_2, FeatureFlags::getRelease1dot2Enabled),
        Map.entry(RELEASE_1_DOT_3, FeatureFlags::getRelease1dot3Enabled),
        Map.entry(RELEASE_1B, FeatureFlags::getRelease1bEnabled),
        Map.entry(RELEASE_1_DOT_4, FeatureFlags::getRelease1dot4Enabled),
        Map.entry(WALES_MAKE_A_CLAIM, FeatureFlags::getWalesMakeAClaimEnabled),
        Map.entry(CUI_RESPOND_TO_CLAIM_LR, FeatureFlags::getCuiRespondToClaimLrEnabled),
        Map.entry(MAKE_ORDER, FeatureFlags::getMakeOrderEnabled),
        Map.entry(ENFORCEMENT, FeatureFlags::getEnforcementEnabled),
        Map.entry(RECORD_WARRANT_RETURN, FeatureFlags::getRecordWarrantReturnEnabled),
        Map.entry(DELETE_UNISSUED_CLAIM, FeatureFlags::getDeleteUnissuedClaimEnabled),
        Map.entry(CASE_MANAGEMENT_R2, FeatureFlags::getCaseManagementR2Enabled),
        Map.entry(HEARING_AND_NOTIFICATION_TABS, FeatureFlags::getHearingAndNotificationTabsEnabled),
        Map.entry(BAILIFF_MANAGEMENT, FeatureFlags::getBailiffManagementEnabled),
        Map.entry(MANAGE_HEARING_R2, FeatureFlags::getManageHearingR2Enabled),
        Map.entry(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM, FeatureFlags::getLrPrivateLandlordMakeAClaimEnabled),
        Map.entry(EVICTION_SCHEDULING, FeatureFlags::getEvictionSchedulingEnabled)
    );

    @Mock
    private FeatureToggleService featureToggleService;

    private FeatureFlagView underTest;

    @BeforeEach
    void setUp() {
        underTest = new FeatureFlagView(featureToggleService);
    }

    @ParameterizedTest
    @MethodSource("featureFlagScenarios")
    void shouldSetFeatureFlagInCaseData(FeatureFlag featureFlag, Function<FeatureFlags, VerticalYesNo> getter,
                                        boolean flagEnabled) {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(any(FeatureFlag.class)))
            .thenAnswer(invocation -> invocation.getArgument(0) == featureFlag && flagEnabled);

        // When
        underTest.setCaseFields(pcsCase);

        // Then
        assertThat(getter.apply(pcsCase.getFeatureFlags())).isEqualTo(VerticalYesNo.from(flagEnabled));
    }

    @ParameterizedTest
    @MethodSource("unsupportedFeatureFlags")
    void shouldNotQueryFeatureFlagWithNoCaseField(FeatureFlag featureFlag) {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase);

        // Then
        verify(featureToggleService, never()).isEnabled(featureFlag);
    }

    @Test
    void shouldHaveGetterForEveryFeatureFlagsField() {
        long fieldCount = Arrays.stream(FeatureFlags.class.getDeclaredFields())
            .filter(field -> !field.isSynthetic()).count();

        assertThat(FLAG_GETTERS).as("FLAG_GETTERS above must contain an entry for every field in FeatureFlags")
            .hasSize((int) fieldCount);
    }

    private static Stream<Arguments> featureFlagScenarios() {
        return FLAG_GETTERS.entrySet().stream()
            .flatMap(entry -> Stream.of(true, false)
                .map(enabled -> argumentSet(
                    entry.getKey() + " enabled=" + enabled,
                    entry.getKey(), entry.getValue(), enabled
                )));
    }

    private static Stream<FeatureFlag> unsupportedFeatureFlags() {
        return Arrays.stream(FeatureFlag.values())
            .filter(flag -> !FLAG_GETTERS.containsKey(flag));
    }

    private static Map<FeatureFlag, Function<FeatureFlags, VerticalYesNo>> createFlagGetterMap() {
        Map<FeatureFlag, Function<FeatureFlags, VerticalYesNo>> getterMap = new HashMap<>();
        getterMap.put(CASEWORKER_EVENTS, FeatureFlags::getCaseWorkerEventsEnabled);
        getterMap.put(RELEASE_1_DOT_2, FeatureFlags::getRelease1dot2Enabled);
        getterMap.put(RELEASE_1_DOT_3, FeatureFlags::getRelease1dot3Enabled);
        getterMap.put(RELEASE_1B, FeatureFlags::getRelease1bEnabled);
        getterMap.put(RELEASE_1_DOT_4, FeatureFlags::getRelease1dot4Enabled);
        getterMap.put(WALES_MAKE_A_CLAIM, FeatureFlags::getWalesMakeAClaimEnabled);
        getterMap.put(CUI_RESPOND_TO_CLAIM_LR, FeatureFlags::getCuiRespondToClaimLrEnabled);
        getterMap.put(MAKE_ORDER, FeatureFlags::getMakeOrderEnabled);
        getterMap.put(ENFORCEMENT, FeatureFlags::getEnforcementEnabled);
        getterMap.put(CASE_MANAGEMENT_R2, FeatureFlags::getCaseManagementR2Enabled);
        getterMap.put(BAILIFF_MANAGEMENT, FeatureFlags::getBailiffManagementEnabled);
        return getterMap;
    }

}
