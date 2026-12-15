package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategy;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import static org.mockito.Mockito.verify;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.BREATHING_SPACE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WARRANT_OF_RESTITUTION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType.WRIT_OF_RESTITUTION;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementOrderWithSpecifiedType;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildPcsCaseEntity;

@ExtendWith(MockitoExtension.class)
class EnforcementOrderServiceTest {

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private EnforcementTypeStrategyFactory strategyFactory;
    @InjectMocks
    private EnforcementOrderService enforcementOrderService;

    private final UUID claimId = UUID.fromString("a1b2c3d4-e5f6-7890-1234-567890abcdef");
    private final UUID pcsCaseId = UUID.fromString("7b9e0f1a-2b3c-4d5e-6f7a-8b9c0d1e2f3a");

    private static final long CASE_REFERENCE = 1234L;
    private static final EnforcementState[] SUBMITTED_STATES = {PENDING_CASE_ISSUED, CASE_PROGRESSION, BREATHING_SPACE};

    @Captor
    private ArgumentCaptor<Collection<EnforcementState>> statesCaptor;

    @Test
    void shouldReportWarrantWhenRepositoryFindsSubmittedWarrant() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(enforcementOrderRepository.existsWarrantForCase(eq(pcsCaseId), any())).thenReturn(true);

        // When
        boolean hasWarrant = enforcementOrderService.hasWarrant(CASE_REFERENCE);

        // Then
        assertThat(hasWarrant).isTrue();
    }

    @Test
    void shouldReportNoWarrantWhenRepositoryFindsNone() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(enforcementOrderRepository.existsWarrantForCase(eq(pcsCaseId), any())).thenReturn(false);

        // When
        boolean hasWarrant = enforcementOrderService.hasWarrant(CASE_REFERENCE);

        // Then
        assertThat(hasWarrant).isFalse();
    }

    @Test
    void shouldOnlyConsiderSubmittedStatesWhenCheckingForWarrant() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.hasWarrant(CASE_REFERENCE);

        // Then
        verify(enforcementOrderRepository).existsWarrantForCase(eq(pcsCaseId), statesCaptor.capture());
        assertThat(statesCaptor.getValue()).containsExactlyInAnyOrder(SUBMITTED_STATES);
    }

    @Test
    void shouldReturnNewestWarrantWhenSeveralAreSubmitted() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrderEntity newest = EnforcementOrderEntity.builder().state(PENDING_CASE_ISSUED).build();
        final EnforcementOrderEntity oldest = EnforcementOrderEntity.builder().state(CASE_PROGRESSION).build();
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(enforcementOrderRepository.findWarrantsForCaseNewestFirst(eq(pcsCaseId), any()))
                .thenReturn(List.of(newest, oldest));

        // When
        Optional<EnforcementOrderEntity> latest = enforcementOrderService.findLatestWarrant(CASE_REFERENCE);

        // Then
        assertThat(latest).containsSame(newest);
    }

    @Test
    void shouldReturnEmptyWhenNoWarrantIsSubmitted() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(enforcementOrderRepository.findWarrantsForCaseNewestFirst(eq(pcsCaseId), any())).thenReturn(List.of());

        // When
        Optional<EnforcementOrderEntity> latest = enforcementOrderService.findLatestWarrant(CASE_REFERENCE);

        // Then
        assertThat(latest).isEmpty();
    }

    @Test
    void shouldOnlyConsiderSubmittedStatesWhenFindingLatestWarrant() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.findLatestWarrant(CASE_REFERENCE);

        // Then
        verify(enforcementOrderRepository).findWarrantsForCaseNewestFirst(eq(pcsCaseId), statesCaptor.capture());
        assertThat(statesCaptor.getValue()).containsExactlyInAnyOrder(SUBMITTED_STATES);
    }

    @Test
    void shouldCreateNewEnforcementOrderWhenExistingOneIsRequestedForDeletion() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrderEntity requestedForDeletion = EnforcementOrderEntity.builder()
            .pcsCase(pcsCaseEntity)
            .type(WARRANT)
            .state(REQUESTED_FOR_DELETION)
            .build();
        pcsCaseEntity.setEnforcementOrders(new HashSet<>(Set.of(requestedForDeletion)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.createEnforcementOrder(CASE_REFERENCE);

        // Then
        assertThat(requestedForDeletion.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(pcsCaseEntity.getEnforcementOrders())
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
        final EnforcementOrderEntity enforcementOrderEntity = EnforcementOrderEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementOrders(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.markEnforcementApplicationAsDraftDiscarded(CASE_REFERENCE);

        // Then
        assertThat(enforcementOrderEntity.getState()).isEqualTo(DRAFT_DISCARDED);
        verify(enforcementOrderRepository).save(enforcementOrderEntity);
    }

    @Test
    void shouldReuseDraftDiscardedEnforcementOrderWhenCreatingEnforcementOrder() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrderEntity enforcementOrderEntity = EnforcementOrderEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(DRAFT_DISCARDED)
                .build();
        pcsCaseEntity.setEnforcementOrders(new HashSet<>(Set.of(enforcementOrderEntity)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.createEnforcementOrder(CASE_REFERENCE);

        // Then
        assertThat(pcsCaseEntity.getEnforcementOrders()).containsExactly(enforcementOrderEntity);
        assertThat(enforcementOrderEntity.getState()).isEqualTo(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS);
        verify(enforcementOrderRepository).save(enforcementOrderEntity);
    }

    @Test
    void shouldNotCreateAnotherEnforcementOrderWhenOneIsAwaitingSubmission() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrderEntity enforcementOrderEntity = EnforcementOrderEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementOrders(new HashSet<>(Set.of(enforcementOrderEntity)));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementOrderService.createEnforcementOrder(CASE_REFERENCE);

        // Then
        assertThat(pcsCaseEntity.getEnforcementOrders()).containsExactly(enforcementOrderEntity);
        verify(enforcementOrderRepository, never()).save(any(EnforcementOrderEntity.class));
    }

    @Test
    void shouldUpdateAllEligibleEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);

        EnforcementOrderEntity liveApplication =
            EnforcementOrderEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.CASE_PROGRESSION)
                .build();

        EnforcementOrderEntity draftApplication =
            EnforcementOrderEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();

        EnforcementOrderEntity pendingApplication =
            EnforcementOrderEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.PENDING_CASE_ISSUED)
                .build();

        pcsCase.setEnforcementOrders(Set.of(liveApplication, draftApplication, pendingApplication));

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);

        // When
        enforcementOrderService.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(liveApplication.getState()).isEqualTo(EnforcementState.BREATHING_SPACE);
        assertThat(draftApplication.getState()).isEqualTo(EnforcementState.REQUESTED_FOR_DELETION);
        assertThat(pendingApplication.getState()).isEqualTo(EnforcementState.REQUESTED_FOR_DELETION);

    }


    @Test
    void shouldHandleCaseWithNoEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementOrders(Set.of());

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);

        // When
        enforcementOrderService.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(pcsCase.getEnforcementOrders()).isEmpty();

        verify(draftCaseDataService)
            .discardAllUnsubmittedEventData(CASE_REFERENCE, EventId.enforceTheOrder);
    }


    @Test
    void shouldHandleNullEnforcementApplications() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementOrders(null);

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        // When
        enforcementOrderService.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        verify(pcsCaseService).loadCase(CASE_REFERENCE);
    }


    @Test
    void shouldDiscardUnsubmittedEnforcementDraftsWhenEnteringBreathingSpace() {
        // Given
        PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCase.setEnforcementOrders(Set.of());

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        when(draftCaseDataService.discardAllUnsubmittedEventData(
            CASE_REFERENCE, EventId.enforceTheOrder
        )).thenReturn(2);

        // When
        enforcementOrderService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        when(enforcementOrderRepository.save(any(EnforcementOrderEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        enforcementOrderService.createEnforcementOrder(CASE_REFERENCE);
        EnforcementOrderEntity enforcementOrderEntity = pcsCaseEntity.getEnforcementOrders().iterator().next();
        assertThat(enforcementOrderEntity.getType()).isNull();

        // When
        EnforcementOrderEntity result =
                enforcementOrderService.submitEnforcementOrder(CASE_REFERENCE, enforcementOrder);

        // Then
        ArgumentCaptor<EnforcementOrderEntity> processedEntityCaptor =
                ArgumentCaptor.forClass(EnforcementOrderEntity.class);
        var saveOrder = inOrder(strategyFactory, strategy, draftCaseDataService, enforcementOrderRepository);
        saveOrder.verify(strategyFactory).getStrategy(enforcementType);
        saveOrder.verify(strategy).process(processedEntityCaptor.capture(), eq(enforcementOrder));
        saveOrder.verify(draftCaseDataService).deleteUnsubmittedCaseData(CASE_REFERENCE, EventId.enforceTheOrder);
        saveOrder.verify(enforcementOrderRepository).save(processedEntityCaptor.getValue());

        EnforcementOrderEntity savedEntity = processedEntityCaptor.getValue();
        assertThat(savedEntity).isSameAs(enforcementOrderEntity);
        assertThat(savedEntity.getType()).isEqualTo(enforcementType);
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

        EnforcementOrderEntity enforcementState =
            EnforcementOrderEntity.builder()
                .pcsCase(pcsCase)
                .state(initialState)
                .build();

        pcsCase.setEnforcementOrders(Set.of(enforcementState));

        when(pcsCaseService.loadCase(CASE_REFERENCE))
            .thenReturn(pcsCase);

        // When
        enforcementOrderService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        EnforcementOrderEntity saved = saveWarrantOnCaseWith(List.of());

        assertThat(saved.getRank()).isEqualTo(1);
    }

    @Test
    void shouldRankOneMoreThanTheCasesExistingApplicationsOfTheSameType() {
        EnforcementOrderEntity existingWrit = EnforcementOrderEntity.builder().type(WRIT).build();
        EnforcementOrderEntity existingWarrant = EnforcementOrderEntity.builder().type(WARRANT).build();

        EnforcementOrderEntity saved = saveWarrantOnCaseWith(List.of(existingWrit, existingWarrant));

        assertThat(saved.getRank()).isEqualTo(2);
    }

    @Test
    void shouldRankByTheSavedDetailsOfApplicationsSubmittedBeforeTheirTypeWasRecorded() {
        EnforcementOrderEntity olderWarrant = EnforcementOrderEntity.builder()
            .warrantDetails(new WarrantEntity()).build();
        EnforcementOrderEntity olderWrit = EnforcementOrderEntity.builder()
            .writDetails(new WritEntity()).build();

        EnforcementOrderEntity saved = saveWarrantOnCaseWith(List.of(olderWarrant, olderWrit));

        assertThat(saved.getRank()).isEqualTo(2);
    }

    @Test
    void shouldNotCountApplicationsWithoutAnEnforcementTypeWhenRanking() {
        EnforcementOrderEntity draftWithoutDetails = EnforcementOrderEntity.builder()
            .state(DRAFT_DISCARDED).build();

        EnforcementOrderEntity saved = saveWarrantOnCaseWith(List.of(draftWithoutDetails));

        assertThat(saved.getRank()).isEqualTo(1);
    }

    private EnforcementOrderEntity saveWarrantOnCaseWith(List<EnforcementOrderEntity> existingApplications) {
        PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        EnforcementOrderEntity draft = EnforcementOrderEntity.builder()
            .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
            .pcsCase(pcsCaseEntity)
            .build();
        Set<EnforcementOrderEntity> applications = new HashSet<>(existingApplications);
        applications.add(draft);
        pcsCaseEntity.setEnforcementOrders(applications);
        final EnforcementOrder enforcementOrder = buildEnforcementOrderWithSpecifiedType(WARRANT);
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(strategyFactory.getStrategy(WARRANT)).thenReturn(mock(EnforcementTypeStrategy.class));
        when(enforcementOrderRepository.save(any(EnforcementOrderEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        return enforcementOrderService.submitEnforcementOrder(CASE_REFERENCE, enforcementOrder);
    }

    private static Stream<Arguments> enforcementOrderTypes() {
        return Stream.of(
                arguments(WARRANT),
                arguments(WRIT),
                arguments(WARRANT_OF_RESTITUTION),
                arguments(WRIT_OF_RESTITUTION)
        );
    }

}
