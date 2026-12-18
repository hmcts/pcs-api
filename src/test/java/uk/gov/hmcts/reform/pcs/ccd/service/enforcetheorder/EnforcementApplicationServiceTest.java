package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.model.EnforcementOrderNumberResult;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WarrantRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WritRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategy;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.config.EnforcementOrderNumberingConfiguration;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementOrderWithSpecifiedType;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildPcsCaseEntity;

@ExtendWith(MockitoExtension.class)
class EnforcementApplicationServiceTest {

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EnforcementTypeStrategyFactory strategyFactory;
    @Mock
    private EnforcementOrderNumberingConfiguration enforcementOrderNumberingConfiguration;
    @Mock
    private WarrantRepository warrantRepository;
    @Mock
    private WritRepository writRepository;

    @InjectMocks
    private EnforcementApplicationService underTest;

    private final UUID claimId = UUID.fromString("a1b2c3d4-e5f6-7890-1234-567890abcdef");
    private final UUID pcsCaseId = UUID.fromString("7b9e0f1a-2b3c-4d5e-6f7a-8b9c0d1e2f3a");

    private static final long CASE_REFERENCE = 1234L;

    @Test
    void shouldReturnEnforcementOrderIfFoundInDatabase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        EnforcementApplicationEntity enforcementApplicationEntity = new EnforcementApplicationEntity();
        EnforcementOrder enforcementOrder = EnforcementDataUtil.buildEnforcementOrder();
        enforcementApplicationEntity.setEnforcementOrder(enforcementOrder);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementApplicationEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        // When
        EnforcementOrder retOrder = underTest.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

        // Then
        assertThat(retOrder).isNotNull();
    }

    @Test
    void shouldReturnNullIfNotFoundInDatabase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        ClaimEntity claimEntity = new ClaimEntity();
        pcsCaseEntity.setClaims(List.of(claimEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        EnforcementOrder retOrder = underTest.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

        // Then
        assertThat(retOrder).isNull();
    }

    @Test
    void shouldNotReturnDraftDiscardedEnforcementOrder() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WARRANT))
                .state(DRAFT_DISCARDED)
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        EnforcementOrder retOrder = underTest.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

        // Then
        assertThat(retOrder).isNull();
    }

    @Test
    void shouldNotReturnEnforcementOrderRequestedForDeletion() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
            .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WARRANT))
            .state(REQUESTED_FOR_DELETION)
            .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        EnforcementOrder retOrder = underTest.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

        // Then
        assertThat(retOrder).isNull();
    }

    @Test
    void shouldCreateNewEnforcementOrderWhenExistingOneIsRequestedForDeletion() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity requestedForDeletion = EnforcementApplicationEntity.builder()
            .pcsCase(pcsCaseEntity)
            .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WARRANT))
            .state(REQUESTED_FOR_DELETION)
            .build();
        pcsCaseEntity.setEnforcementApplications(new HashSet<>(Set.of(requestedForDeletion)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        underTest.createEnforcementApplication(CASE_REFERENCE);

        // Then
        assertThat(requestedForDeletion.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(pcsCaseEntity.getEnforcementApplications())
            .hasSize(2)
            .filteredOn(order -> order != requestedForDeletion)
            .singleElement()
            .satisfies(order -> assertThat(order.getState())
                .isEqualTo(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS));
        verify(enforcementOrderRepository, never()).save(requestedForDeletion);
    }

    @Test
    void shouldMarkAwaitingEnforcementOrderAsDraftDiscarded() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        underTest.markEnforcementApplicationAsDraftDiscarded(CASE_REFERENCE);

        // Then
        assertThat(enforcementOrderEntity.getState()).isEqualTo(DRAFT_DISCARDED);
        verify(enforcementOrderRepository).save(enforcementOrderEntity);
    }

    @Test
    void shouldReuseDraftDiscardedEnforcementOrderWhenCreatingEnforcementOrder() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WARRANT))
                .state(DRAFT_DISCARDED)
                .build();
        pcsCaseEntity.setEnforcementApplications(new HashSet<>(Set.of(enforcementOrderEntity)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        underTest.createEnforcementApplication(CASE_REFERENCE);

        // Then
        assertThat(pcsCaseEntity.getEnforcementApplications()).containsExactly(enforcementOrderEntity);
        assertThat(enforcementOrderEntity.getState()).isEqualTo(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS);
        verify(enforcementOrderRepository).save(enforcementOrderEntity);
    }

    @Test
    void shouldNotCreateAnotherEnforcementOrderWhenOneIsAwaitingSubmission() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementApplications(new HashSet<>(Set.of(enforcementOrderEntity)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        underTest.createEnforcementApplication(CASE_REFERENCE);

        // Then
        assertThat(pcsCaseEntity.getEnforcementApplications()).containsExactly(enforcementOrderEntity);
        verify(enforcementOrderRepository, never()).save(any(EnforcementApplicationEntity.class));
    }

    @Test
    void shouldUpdateAllEligibleEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);

        EnforcementApplicationEntity liveApplication =
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.CASE_PROGRESSION)
                .build();

        EnforcementApplicationEntity draftApplication =
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();

        EnforcementApplicationEntity pendingApplication =
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.PENDING_CASE_ISSUED)
                .build();

        pcsCase.setEnforcementApplications(Set.of(liveApplication, draftApplication, pendingApplication));

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);

        // When
        underTest.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(liveApplication.getState()).isEqualTo(EnforcementState.BREATHING_SPACE);
        assertThat(draftApplication.getState()).isEqualTo(EnforcementState.REQUESTED_FOR_DELETION);
        assertThat(pendingApplication.getState()).isEqualTo(EnforcementState.REQUESTED_FOR_DELETION);

    }


    @Test
    void shouldHandleCaseWithNoEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementApplications(Set.of());

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);

        // When
        underTest.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(pcsCase.getEnforcementApplications()).isEmpty();

        verify(draftCaseDataService)
            .discardAllUnsubmittedEventData(CASE_REFERENCE, EventId.enforceTheOrder);
    }


    @Test
    void shouldHandleNullEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementApplications(null);

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        // When
        underTest.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        verify(pcsCaseService).loadCase(CASE_REFERENCE);
    }


    @Test
    void shouldDiscardUnsubmittedEnforcementDraftsWhenEnteringBreathingSpace() {
        // Given
        PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementApplications(Set.of());

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        when(draftCaseDataService.discardAllUnsubmittedEventData(
            CASE_REFERENCE, EventId.enforceTheOrder
        )).thenReturn(2);

        // When
        underTest.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        verify(draftCaseDataService).discardAllUnsubmittedEventData(
            CASE_REFERENCE, EventId.enforceTheOrder
        );
    }


    @ParameterizedTest
    @MethodSource("enforcementOrderTypes")
    void shouldCreateAndSubmitEnforcementOrder(SelectEnforcementType enforcementType) {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrder enforcementOrder = buildEnforcementOrderWithSpecifiedType(enforcementType);
        final EnforcementTypeStrategy strategy = mock(EnforcementTypeStrategy.class);

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(strategyFactory.getStrategy(enforcementType)).thenReturn(strategy);
        when(enforcementOrderRepository.save(any(EnforcementApplicationEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        underTest.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);
        underTest.createEnforcementApplication(CASE_REFERENCE);
        EnforcementApplicationEntity enforcementOrderEntity
            = pcsCaseEntity.getEnforcementApplications().iterator().next();

        // When
        EnforcementApplicationEntity result =
                underTest.submitEnforcementApplication(CASE_REFERENCE, enforcementOrder);

        // Then
        ArgumentCaptor<EnforcementApplicationEntity> processedEntityCaptor =
                ArgumentCaptor.forClass(EnforcementApplicationEntity.class);
        var saveOrder = inOrder(strategyFactory, strategy, draftCaseDataService, enforcementOrderRepository);
        saveOrder.verify(strategyFactory).getStrategy(enforcementType);
        saveOrder.verify(strategy).process(processedEntityCaptor.capture(), eq(enforcementOrder));
        saveOrder.verify(draftCaseDataService).deleteUnsubmittedCaseData(CASE_REFERENCE, EventId.enforceTheOrder);
        saveOrder.verify(enforcementOrderRepository).save(processedEntityCaptor.getValue());

        EnforcementApplicationEntity savedEntity = processedEntityCaptor.getValue();
        assertThat(savedEntity).isSameAs(enforcementOrderEntity);
        assertThat(savedEntity.getEnforcementOrder()).isEqualTo(enforcementOrder);
        assertThat(savedEntity.getState()).isEqualTo(EnforcementState.PENDING_CASE_ISSUED);
        assertThat(result).isSameAs(savedEntity);
    }

    @ParameterizedTest
    @MethodSource("breathingSpaceStateTransitions")
    void shouldUpdateEnforcementStateForBreathingSpace(
        EnforcementState initialState,
        EnforcementState expectedState) {

        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);

        EnforcementApplicationEntity enforcementState =
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .state(initialState)
                .build();

        pcsCase.setEnforcementApplications(Set.of(enforcementState));

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        // When
        underTest.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(enforcementState.getState()).isEqualTo(expectedState);
    }

    private static Stream<Arguments> breathingSpaceStateTransitions() {
        return Stream.of(
            arguments(
                EnforcementState.CASE_PROGRESSION,
                EnforcementState.BREATHING_SPACE
            ),
            arguments(
                EnforcementState.AWAITING_SUBMISSION_TO_HMCTS,
                EnforcementState.REQUESTED_FOR_DELETION
            ),
            arguments(
                EnforcementState.PENDING_CASE_ISSUED,
                EnforcementState.REQUESTED_FOR_DELETION
            ),
            arguments(
                EnforcementState.BREATHING_SPACE,
                EnforcementState.BREATHING_SPACE
            ),
            arguments(
                EnforcementState.REQUESTED_FOR_DELETION,
                EnforcementState.REQUESTED_FOR_DELETION
            )
        );
    }

    @Test
    void shouldRankTheFirstApplicationOfATypeOne() {
        EnforcementApplicationEntity saved = saveWarrantOnCaseWith(List.of());

        assertThat(saved.getRank()).isEqualTo(1);
    }

    @Test
    void shouldRankOneMoreThanTheCasesExistingApplicationsOfTheSameType() {
        EnforcementApplicationEntity existingWrit = EnforcementApplicationEntity.builder()
            .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WRIT)).build();
        EnforcementApplicationEntity existingWarrant = EnforcementApplicationEntity.builder()
            .enforcementOrder(buildEnforcementOrderWithSpecifiedType(WARRANT)).build();

        EnforcementApplicationEntity saved = saveWarrantOnCaseWith(List.of(existingWrit, existingWarrant));

        assertThat(saved.getRank()).isEqualTo(2);
    }

    @Test
    void shouldNotCountApplicationsWithoutAnEnforcementTypeWhenRanking() {
        EnforcementApplicationEntity withoutOrder = EnforcementApplicationEntity.builder().build();
        EnforcementApplicationEntity withoutType = EnforcementApplicationEntity.builder()
            .enforcementOrder(EnforcementOrder.builder().build()).build();

        EnforcementApplicationEntity saved = saveWarrantOnCaseWith(List.of(withoutOrder, withoutType));

        assertThat(saved.getRank()).isEqualTo(1);
    }

    @Nested
    @DisplayName("assignEnforcementOrderNumber tests")
    class AssignEnforcementOrderNumberTests {

        @Test
        void shouldThrowExceptionIfEnforcementApplicationNotFound() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.assignEnforcementOrderNumber(enforcementApplicationId)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(EnforcementApplicationNotFoundException.class)
                .hasMessage("No enforcement application found with ID %s", enforcementApplicationId);
        }

        @Test
        void shouldThrowExceptionIfNoWarrantOrWritOnEnforcementApplication() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();

            EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .build();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.of(enforcementApplicationEntity));

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.assignEnforcementOrderNumber(enforcementApplicationId)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("No warrant or writ found for enforcement application %s", enforcementApplicationId);
        }

        @Test
        void shouldAssignWarrantNumber() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();
            int warrantId = 1001;

            WarrantEntity warrantEntity = WarrantEntity.builder().id(warrantId).build();

            EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .warrantDetails(warrantEntity)
                .build();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.of(enforcementApplicationEntity));

            String initialDigit = "3";
            String typeLetter = "T";
            when(enforcementOrderNumberingConfiguration.getInitialDigit()).thenReturn(initialDigit);
            when(enforcementOrderNumberingConfiguration.getWarrantTypeLetter()).thenReturn(typeLetter);

            String expectedWarrantNumber = "test warrant number";
            when(warrantRepository.assignWarrantNumber(anyInt(), anyString(), anyString())).thenReturn(1);
            when(warrantRepository.findWarrantNumberById(warrantId)).thenReturn(Optional.of(expectedWarrantNumber));

            // When
            EnforcementOrderNumberResult enforcementOrderNumberResult
                = underTest.assignEnforcementOrderNumber(enforcementApplicationId);

            // Then
            verify(warrantRepository).assignWarrantNumber(warrantId, initialDigit, typeLetter);
            assertThat(enforcementOrderNumberResult.getWarrantNumber()).isEqualTo(expectedWarrantNumber);
            assertThat(enforcementOrderNumberResult.getWritNumber()).isNull();
        }

        @Test
        void shouldThrowExceptionIfNoRowsUpdatedWhenAssigningWarrantNumber() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();
            int warrantId = 1001;

            WarrantEntity warrantEntity = WarrantEntity.builder().id(warrantId).build();

            EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .warrantDetails(warrantEntity)
                .build();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.of(enforcementApplicationEntity));

            when(warrantRepository.assignWarrantNumber(eq(warrantId), any(), any())).thenReturn(0);

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.assignEnforcementOrderNumber(enforcementApplicationId)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to assign warrant number. Perhaps one is already assigned?");
        }

        @Test
        void shouldAssignWritNumber() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();
            int writId = 1002;

            WritEntity writEntity = WritEntity.builder().id(writId).build();

            EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .writDetails(writEntity)
                .build();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.of(enforcementApplicationEntity));

            String initialDigit = "4";
            String typeLetter = "Q";
            when(enforcementOrderNumberingConfiguration.getInitialDigit()).thenReturn(initialDigit);
            when(enforcementOrderNumberingConfiguration.getWritTypeLetter()).thenReturn(typeLetter);

            String expectedWritNumber = "test writ number";
            when(writRepository.assignWritNumber(anyInt(), anyString(), anyString())).thenReturn(1);
            when(writRepository.findWritNumberById(writId)).thenReturn(Optional.of(expectedWritNumber));
            // When
            EnforcementOrderNumberResult enforcementOrderNumberResult
                = underTest.assignEnforcementOrderNumber(enforcementApplicationId);

            // Then
            verify(writRepository).assignWritNumber(writId, initialDigit, typeLetter);
            assertThat(enforcementOrderNumberResult.getWritNumber()).isEqualTo(expectedWritNumber);
            assertThat(enforcementOrderNumberResult.getWarrantNumber()).isNull();
        }

        @Test
        void shouldThrowExceptionIfNoRowsUpdatedWhenAssigningWritNumber() {
            // Given
            UUID enforcementApplicationId = UUID.randomUUID();
            int writId = 1002;

            WritEntity writEntity = WritEntity.builder().id(writId).build();

            EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .writDetails(writEntity)
                .build();

            when(enforcementOrderRepository.findById(enforcementApplicationId))
                .thenReturn(Optional.of(enforcementApplicationEntity));

            when(writRepository.assignWritNumber(eq(writId), any(), any())).thenReturn(0);

            // When
            Throwable throwable = catchThrowable(
                () -> underTest.assignEnforcementOrderNumber(enforcementApplicationId)
            );

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to assign writ number. Perhaps one is already assigned?");
        }
    }

    private EnforcementApplicationEntity saveWarrantOnCaseWith(
        List<EnforcementApplicationEntity> existingApplications
    ) {
        PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
            .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
            .pcsCase(pcsCaseEntity)
            .build();
        Set<EnforcementApplicationEntity> applications = new HashSet<>(existingApplications);
        applications.add(draft);
        pcsCaseEntity.setEnforcementApplications(applications);
        final EnforcementOrder enforcementOrder = buildEnforcementOrderWithSpecifiedType(WARRANT);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(strategyFactory.getStrategy(WARRANT)).thenReturn(mock(EnforcementTypeStrategy.class));
        when(enforcementOrderRepository.save(any(EnforcementApplicationEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        return underTest.submitEnforcementApplication(CASE_REFERENCE, enforcementOrder);
    }

    private static Stream<Arguments> enforcementOrderTypes() {
        return Stream.of(
                arguments(WARRANT),
                arguments(WRIT)
        );
    }

}
