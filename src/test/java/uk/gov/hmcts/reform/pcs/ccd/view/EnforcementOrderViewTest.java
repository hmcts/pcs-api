package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.enforceTheOrder;

@ExtendWith(MockitoExtension.class)
class EnforcementOrderViewTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private DraftCaseDataService draftCaseDataService;

    @Mock
    private AddressFormatter addressFormatter;
    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private EnforcementOrderView underTest;

    @ParameterizedTest
    @MethodSource("enforcementDraftScenarios")
    void shouldSetUnsubmittedEnforcementDataFlag(State state, boolean hasDraftData, YesOrNo expectedFlag) {
        // Given
        if (state == State.CASE_ISSUED) {
            when(draftCaseDataService.hasUnsubmittedCaseData(CASE_REFERENCE, enforceTheOrder)).thenReturn(hasDraftData);
        }

        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, CASE_REFERENCE, state);

        // Then
        if (state == State.CASE_ISSUED) {
            verify(draftCaseDataService).hasUnsubmittedCaseData(CASE_REFERENCE, enforceTheOrder);
            assertThat(pcsCase.getHasUnsubmittedEnforcementData()).isEqualTo(expectedFlag);
            if (hasDraftData) {
                verify(draftCaseDataService).getUnsubmittedCaseData(CASE_REFERENCE, enforceTheOrder);
            }
        } else {
            verify(draftCaseDataService, never()).hasUnsubmittedCaseData(CASE_REFERENCE, enforceTheOrder);
        }
    }

    @Test
    void shouldNotPopulateEnforcementOrderWhenCaseNotIssued() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        underTest.setCaseFields(pcsCase, CASE_REFERENCE, State.PENDING_CASE_ISSUED);

        // Then
        verify(draftCaseDataService, never()).hasUnsubmittedCaseData(CASE_REFERENCE, enforceTheOrder);
        assertThat(pcsCase.getEnforcementOrder()).isNull();
    }

    @ParameterizedTest
    @MethodSource("assignmentAvailability")
    void allocationIsAvailableOnlyWithItsOwnFlagAndAnEligibleWarrant(boolean enabled, boolean eligible) {
        when(featureToggleService.isEnabled(FeatureFlag.ALLOCATE_ENFORCEMENT_CASE)).thenReturn(enabled);
        var application = EnforcementApplicationEntity.builder()
            .state(eligible ? EnforcementState.AWAITING_BAILIFF_ALLOCATION : EnforcementState.CLOSED)
            .warrantDetails(new WarrantEntity()).build();
        var entity = PcsCaseEntity.builder().enforcementApplications(Set.of(application)).build();
        var data = PCSCase.builder().build();
        underTest.setBailiffAssignmentFields(data, entity);
        assertThat(data.getBailiffAssignmentAvailable()).isEqualTo(enabled && eligible ? YesOrNo.YES : YesOrNo.NO);
    }

    @Test
    void disablingAllocationClearsStaleAssignmentDisplayFields() {
        var data = PCSCase.builder().bailiffDetails(new BailiffDetails())
            .bailiffAssignmentApplicationId(UUID.randomUUID()).bailiffAssignmentAvailable(YesOrNo.YES).build();
        underTest.setBailiffAssignmentFields(data, null);
        assertThat(data.getBailiffAssignmentAvailable()).isEqualTo(YesOrNo.NO);
        assertThat(data.getBailiffDetails()).isNull();
        assertThat(data.getBailiffAssignmentApplicationId()).isNull();
    }

    private static Stream<Arguments> assignmentAvailability() {
        return Stream.of(Arguments.of(true, true), Arguments.of(true, false),
            Arguments.of(false, true), Arguments.of(false, false));
    }

    private static Stream<Arguments> enforcementDraftScenarios() {
        return Stream.of(
            Arguments.of(State.CASE_ISSUED, true, YesOrNo.YES),
            Arguments.of(State.CASE_ISSUED, false, YesOrNo.NO),
            Arguments.of(State.PENDING_CASE_ISSUED, false, YesOrNo.NO)
        );
    }
}
