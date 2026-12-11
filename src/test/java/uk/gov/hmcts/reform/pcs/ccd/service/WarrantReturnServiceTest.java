package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.EvictionOutcome;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnName;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturnType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.WarrantReturnEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WarrantRepository;
import uk.gov.hmcts.reform.pcs.notify.service.WarrantOutcomeNotificationService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
public class WarrantReturnServiceTest {

    @Mock
    private WarrantRepository warrantRepository;
    @Mock
    private WarrantOutcomeNotificationService warrantOutcomeNotificationService;
    @Mock
    private PcsCaseEntity pcsCaseEntity;

    @InjectMocks
    private WarrantReturnService warrantReturnService;

    @Test
    void shouldSaveWarrantReturnWithNoPreexistingWarrantReturns() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnName(WarrantReturnName.EVICTION_SUCCESSFUL)
            .returnType(WarrantReturnType.FINAL)
            .evictionOutcome(EvictionOutcome.SUCCESSFUL)
            .additionalDetails("additional details")
            .outcomeDate(LocalDateTime.of(2026, 4, 21, 8, 30))
            .build();

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(EnforcementOrderEntity.builder().build())
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        verify(warrantRepository).save(warrantEntity);

        assertThat(warrantEntity.getWarrantReturns()).hasSize(1);

        WarrantReturnEntity warrantReturnEntity = warrantEntity.getWarrantReturns().getFirst();
        assertThat(warrantReturnEntity.getReturnName()).isEqualTo(WarrantReturnName.EVICTION_SUCCESSFUL);
        assertThat(warrantReturnEntity.getReturnType()).isEqualTo(WarrantReturnType.FINAL);
        assertThat(warrantReturnEntity.getOutcome()).isEqualTo(EvictionOutcome.SUCCESSFUL);
        assertThat(warrantReturnEntity.getAdditionalDetails()).isEqualTo("additional details");
        assertThat(warrantReturnEntity.getOutcomeDate()).isEqualTo(Instant.parse("2026-04-21T08:30:00Z"));
    }

    @Test
    void shouldSaveWarrantReturnWithPreexistingWarrantReturns() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnName(WarrantReturnName.EVICTION_SUCCESSFUL)
            .returnType(WarrantReturnType.FINAL)
            .evictionOutcome(EvictionOutcome.SUCCESSFUL)
            .additionalDetails("additional details")
            .outcomeDate(LocalDateTime.of(2026, 4, 21, 8, 30))
            .build();

        List<WarrantReturnEntity> warrantReturnEntities = new ArrayList<>();
        warrantReturnEntities.add(WarrantReturnEntity.builder().build());
        WarrantEntity warrantEntity = WarrantEntity.builder()
            .warrantReturns(warrantReturnEntities)
            .enfApplication(EnforcementOrderEntity.builder().build())
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        verify(warrantRepository).save(warrantEntity);

        assertThat(warrantEntity.getWarrantReturns()).hasSize(2);

        WarrantReturnEntity warrantReturnEntity = warrantEntity.getWarrantReturns().getLast();
        assertThat(warrantReturnEntity.getReturnName()).isEqualTo(WarrantReturnName.EVICTION_SUCCESSFUL);
        assertThat(warrantReturnEntity.getReturnType()).isEqualTo(WarrantReturnType.FINAL);
        assertThat(warrantReturnEntity.getOutcome()).isEqualTo(EvictionOutcome.SUCCESSFUL);
        assertThat(warrantReturnEntity.getAdditionalDetails()).isEqualTo("additional details");
        assertThat(warrantReturnEntity.getOutcomeDate()).isEqualTo(Instant.parse("2026-04-21T08:30:00Z"));
    }

    @Test
    void shouldSetStateToClosedForSuccessfulEvictions() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(WarrantReturnName.EVICTION_SUCCESSFUL)
            .evictionOutcome(EvictionOutcome.SUCCESSFUL)
            .build();

        EnforcementOrderEntity enforcementApplication = EnforcementOrderEntity.builder()
            .state(EnforcementState.CASE_PROGRESSION)
            .build();

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(enforcementApplication)
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        assertThat(enforcementApplication.getState()).isEqualTo(EnforcementState.CLOSED);
    }

    @ParameterizedTest
    @EnumSource(value = WarrantReturnName.class, names = {"WARRANT_SUSPENDED", "POSSESSION_ORDER_SET_ASIDE",
        "WARRANT_WITHDRAWN", "NO_REPLY_TO_ADDITIONAL_INFORMATION_REQUEST", "EVICTION_UNSUCCESSFUL_OTHER",
        "NO_CLAIMANT_OR_AGENT", "WARRANT_ISSUED_IN_ERROR", "WARRANT_EXPIRED", "UNABLE_TO_GAIN_ACCESS",
        "EVICTION_NOT_CONFIRMED", "NO_LOCKSMITH", "NO_ANIMAL_HANDLER"})
    void shouldSetStateToClosedForUnsuccessfulEvictions(WarrantReturnName returnName) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.FINAL)
            .returnName(returnName)
            .evictionOutcome(EvictionOutcome.UNSUCCESSFUL)
            .build();

        EnforcementOrderEntity enforcementApplication = EnforcementOrderEntity.builder()
            .state(EnforcementState.CASE_PROGRESSION)
            .build();

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(enforcementApplication)
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        assertThat(enforcementApplication.getState()).isEqualTo(EnforcementState.CLOSED);
    }

    @ParameterizedTest
    @MethodSource("stateChangingInterimReturns")
    void shouldSetStateForInterimReturns(WarrantReturnName returnName, EnforcementState expectedState) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.INTERIM)
            .returnName(returnName)
            .build();

        EnforcementOrderEntity enforcementApplication = EnforcementOrderEntity.builder()
            .state(EnforcementState.CASE_PROGRESSION)
            .build();

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(enforcementApplication)
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        assertThat(enforcementApplication.getState()).isEqualTo(expectedState);
    }

    @ParameterizedTest
    @EnumSource(value = WarrantReturnName.class,
        names = {"APPLICATION_UNSUCCESSFUL", "ADDITIONAL_INFORMATION_REQUEST", "OTHER_INTERIM_RETURN"})
    void shouldNotSetStateForSpecificInterimReturns(WarrantReturnName returnName) {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(WarrantReturnType.INTERIM)
            .returnName(returnName)
            .build();

        EnforcementOrderEntity enforcementApplication = mock(EnforcementOrderEntity.class);

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(enforcementApplication)
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        verify(enforcementApplication, never()).setState(any());
    }

    @Test
    void shouldNotSetStateForNullReturnType() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .returnType(null)
            .returnName(WarrantReturnName.EVICTION_SUCCESSFUL)
            .build();

        EnforcementOrderEntity enforcementApplication = mock(EnforcementOrderEntity.class);

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(enforcementApplication)
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        verify(enforcementApplication, never()).setState(any());
    }

    @Test
    void shouldSendEmailNotificationForWarrantOutcome() {
        // Given
        WarrantReturn warrantReturn = WarrantReturn.builder()
            .build();

        WarrantEntity warrantEntity = WarrantEntity.builder()
            .enfApplication(EnforcementOrderEntity.builder().build())
            .build();

        // When
        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn, pcsCaseEntity);

        // Then
        verify(warrantOutcomeNotificationService).sendWarrantOutcomeEmail(warrantReturn, pcsCaseEntity);
    }

    private static Stream<Arguments> stateChangingInterimReturns() {
        return Stream.of(
            arguments(WarrantReturnName.CLAIMANT_ADVISED_DEFENDANT_BREATHING_SPACE, EnforcementState.BREATHING_SPACE),
            arguments(WarrantReturnName.DEFENDANT_STATES_IN_BREATHING_SPACE, EnforcementState.BREATHING_SPACE),

            arguments(WarrantReturnName.NO_ANIMAL_HANDLER, EnforcementState.AWAITING_SCHEDULING),
            arguments(WarrantReturnName.NO_POLICE_PRESENCE, EnforcementState.AWAITING_SCHEDULING),
            arguments(WarrantReturnName.CHILDREN_UNATTENDED, EnforcementState.AWAITING_SCHEDULING),
            arguments(WarrantReturnName.CROWDS_OR_PROTESTS, EnforcementState.AWAITING_SCHEDULING),
            arguments(WarrantReturnName.OBSTRUCTION_BY_DEFENDANTS, EnforcementState.AWAITING_SCHEDULING),
            arguments(WarrantReturnName.SAFEGUARDING_OR_VULNERABILITY_CONCERNS, EnforcementState.AWAITING_SCHEDULING),

            arguments(WarrantReturnName.REOPEN_WARRANT, EnforcementState.AWAITING_BAILIFF_ALLOCATION)
        );
    }

}
