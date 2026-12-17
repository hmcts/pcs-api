package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategy;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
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
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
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
    private SecurityContextService securityContextService;
    @InjectMocks
    private EnforcementApplicationService enforcementApplicationService;

    private final UUID claimId = UUID.fromString("a1b2c3d4-e5f6-7890-1234-567890abcdef");
    private final UUID pcsCaseId = UUID.fromString("7b9e0f1a-2b3c-4d5e-6f7a-8b9c0d1e2f3a");

    private static final long CASE_REFERENCE = 1234L;

    @Test
    void shouldReturnEnforcementOrderIfFoundInDatabase() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        EnforcementApplicationEntity enforcementOrderEntity = new EnforcementApplicationEntity();
        EnforcementOrder enforcementOrder = EnforcementDataUtil.buildEnforcementOrder();
        enforcementOrderEntity.setEnforcementOrder(enforcementOrder);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        // When
        EnforcementOrder retOrder = enforcementApplicationService.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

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
        EnforcementOrder retOrder = enforcementApplicationService.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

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
        EnforcementOrder retOrder = enforcementApplicationService.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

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
        EnforcementOrder retOrder = enforcementApplicationService.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);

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
        enforcementApplicationService.createEnforcementApplication(CASE_REFERENCE);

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
    void shouldMarkAwaitingEnforcementOrderAsRequestedForDeletion() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDraftDeletion(CASE_REFERENCE);

        // Then
        assertThat(enforcementOrderEntity.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        verify(enforcementOrderRepository).save(enforcementOrderEntity);
    }

    @Test
    void shouldNotMarkSubmittedApplicationWhenDeletingDraft() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity submitted = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.PENDING_CASE_ISSUED)
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(submitted));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDraftDeletion(CASE_REFERENCE);

        // Then
        assertThat(submitted.getState()).isEqualTo(EnforcementState.PENDING_CASE_ISSUED);
        verify(enforcementOrderRepository, never()).save(any(EnforcementApplicationEntity.class));
    }

    @Test
    void shouldMarkOnlyTheDraftWhenCaseAlsoHasUnpaidSubmittedApplication() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity submitted = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.PENDING_CASE_ISSUED)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
        final EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .createdAt(Instant.parse("2026-12-02T10:00:00Z"))
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(submitted, draft));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDraftDeletion(CASE_REFERENCE);

        // Then
        assertThat(draft.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(submitted.getState()).isEqualTo(EnforcementState.PENDING_CASE_ISSUED);
        verify(enforcementOrderRepository).save(draft);
        verify(enforcementOrderRepository, never()).save(submitted);
    }

    @Test
    void shouldMarkTheNewestDraftShouldThereBeMoreThanOne() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity older = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
        final EnforcementApplicationEntity newer = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .createdAt(Instant.parse("2026-12-02T10:00:00Z"))
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(older, newer));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDraftDeletion(CASE_REFERENCE);

        // Then
        assertThat(newer.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(older.getState()).isEqualTo(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Test
    void shouldRequestDeletionOfEveryUnissuedApplication() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        final EnforcementApplicationEntity unpaid = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.PENDING_CASE_ISSUED)
                .build();
        final EnforcementApplicationEntity issued = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .state(EnforcementState.CASE_PROGRESSION)
                .build();
        pcsCaseEntity.setEnforcementApplications(Set.of(draft, unpaid, issued));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDeletionOfUnissuedApplications(CASE_REFERENCE);

        // Then
        assertThat(draft.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(unpaid.getState()).isEqualTo(REQUESTED_FOR_DELETION);
        assertThat(issued.getState()).isEqualTo(EnforcementState.CASE_PROGRESSION);
        verify(enforcementOrderRepository).save(draft);
        verify(enforcementOrderRepository).save(unpaid);
        verify(enforcementOrderRepository, never()).save(issued);
    }

    @Test
    void shouldClearDraftLinksWhenEnteringBreathingSpace() {
        // Given
        final PcsCaseEntity pcsCase = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementApplicationEntity draftApplication = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .draftCaseData(new DraftCaseDataEntity())
                .build();
        pcsCase.setEnforcementApplications(Set.of(draftApplication));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCase);

        // When
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

        // Then
        assertThat(draftApplication.getDraftCaseData()).isNull();
        assertThat(draftApplication.getState()).isEqualTo(REQUESTED_FOR_DELETION);
    }

    @Test
    void shouldNotSaveWhenRequestingDeletionWithoutActiveEnforcementOrder() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCaseEntity.setEnforcementApplications(new HashSet<>());
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);

        // When
        enforcementApplicationService.requestDraftDeletion(CASE_REFERENCE);

        // Then
        verify(enforcementOrderRepository, never()).save(any(EnforcementApplicationEntity.class));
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
        enforcementApplicationService.createEnforcementApplication(CASE_REFERENCE);

        // Then
        assertThat(pcsCaseEntity.getEnforcementApplications()).containsExactly(enforcementOrderEntity);
        verify(enforcementOrderRepository, never()).save(any(EnforcementApplicationEntity.class));
    }

    @Test
    void shouldFindAndParseDraftCaseDataForAwaitingEnforcementOrder() {
        String caseData = "{\"caseReference\":1234}";
        DraftCaseDataEntity draftCaseDataEntity = new DraftCaseDataEntity();
        draftCaseDataEntity.setCaseData(caseData);
        EnforcementApplicationEntity enforcementOrderEntity = EnforcementApplicationEntity.builder()
                .state(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS)
                .draftCaseData(draftCaseDataEntity)
                .build();
        PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));
        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        PCSCase expectedCase = mock(PCSCase.class);
        when(draftCaseDataService.parseCaseDataJson(caseData)).thenReturn(expectedCase);

        PCSCase result = enforcementApplicationService.findDraftCaseData(CASE_REFERENCE);

        assertThat(result).isSameAs(expectedCase);
        verify(draftCaseDataService).parseCaseDataJson(caseData);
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
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        when(enforcementOrderRepository.saveAndFlush(any(EnforcementApplicationEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        enforcementApplicationService.retrieveEnforcementOrder(CASE_REFERENCE, WARRANT);
        enforcementApplicationService.createEnforcementApplication(CASE_REFERENCE);
        EnforcementApplicationEntity enforcementOrderEntity
            = pcsCaseEntity.getEnforcementApplications().iterator().next();
        DraftCaseDataEntity draftCaseData = new DraftCaseDataEntity();
        draftCaseData.setEnfApplication(enforcementOrderEntity);
        enforcementOrderEntity.setDraftCaseData(draftCaseData);

        // When
        EnforcementApplicationEntity result =
                enforcementApplicationService.submitEnforcementApplication(CASE_REFERENCE, enforcementOrder);

        // Then
        ArgumentCaptor<EnforcementApplicationEntity> processedEntityCaptor =
                ArgumentCaptor.forClass(EnforcementApplicationEntity.class);
        var saveOrder = inOrder(strategyFactory, strategy, enforcementOrderRepository, draftCaseDataService);
        saveOrder.verify(strategyFactory).getStrategy(enforcementType);
        saveOrder.verify(strategy).process(processedEntityCaptor.capture(), eq(enforcementOrder));
        saveOrder.verify(enforcementOrderRepository).saveAndFlush(processedEntityCaptor.getValue());
        saveOrder.verify(draftCaseDataService).deleteEnforcementDraft(draftCaseData);

        EnforcementApplicationEntity savedEntity = processedEntityCaptor.getValue();
        assertThat(savedEntity).isSameAs(enforcementOrderEntity);
        assertThat(savedEntity.getEnforcementOrder()).isEqualTo(enforcementOrder);
        assertThat(savedEntity.getState()).isEqualTo(EnforcementState.PENDING_CASE_ISSUED);
        assertThat(savedEntity.getDraftCaseData()).isNull();
        assertThat(draftCaseData.getEnfApplication()).isNull();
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
        enforcementApplicationService.updateStatesForBreathingSpace(CASE_REFERENCE);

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
        when(enforcementOrderRepository.saveAndFlush(any(EnforcementApplicationEntity.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        return enforcementApplicationService.submitEnforcementApplication(CASE_REFERENCE, enforcementOrder);
    }

    @Test
    void shouldRecordWhoSubmittedTheApplication() {
        // Given
        final PcsCaseEntity pcsCaseEntity = buildPcsCaseEntity(pcsCaseId, claimId);
        final EnforcementOrder enforcementOrder = buildEnforcementOrderWithSpecifiedType(WARRANT);
        EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.setEnforcementApplications(new HashSet<>(Set.of(draft)));

        when(pcsCaseService.loadCase(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(strategyFactory.getStrategy(WARRANT)).thenReturn(mock(EnforcementTypeStrategy.class));
        when(enforcementOrderRepository.saveAndFlush(any(EnforcementApplicationEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        stubCurrentUser();

        // When
        enforcementApplicationService.submitEnforcementApplication(CASE_REFERENCE, enforcementOrder);

        // Then
        assertLastSavedByCurrentUser(draft);
    }

    @Test
    void shouldRecordWhoSavedTheDraftWithoutChangingItsLastModifiedTime() {
        // Given
        Instant previouslySaved = Instant.parse("2026-01-01T10:00:00Z");
        EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .lastModifiedAt(previouslySaved)
                .build();
        when(enforcementOrderRepository
                .findFirstByPcsCaseCaseReferenceAndState(CASE_REFERENCE, AWAITING_SUBMISSION_TO_HMCTS))
                .thenReturn(Optional.of(draft));
        stubCurrentUser();

        // When
        enforcementApplicationService.recordDraftSaved(CASE_REFERENCE);

        // Then
        verify(enforcementOrderRepository).save(draft);
        assertLastSavedByCurrentUser(draft);
        assertThat(draft.getLastModifiedAt()).isEqualTo(previouslySaved);
    }

    @Test
    void shouldDoNothingWhenDraftSavedBeforeTheApplicationIsCreated() {
        // Given
        when(enforcementOrderRepository
                .findFirstByPcsCaseCaseReferenceAndState(CASE_REFERENCE, AWAITING_SUBMISSION_TO_HMCTS))
                .thenReturn(Optional.empty());

        // When
        enforcementApplicationService.recordDraftSaved(CASE_REFERENCE);

        // Then
        verify(enforcementOrderRepository, never()).save(any(EnforcementApplicationEntity.class));
        verifyNoMoreInteractions(securityContextService);
    }

    @Test
    void shouldNotRecordSaverWhenThereIsNoCurrentUser() {
        // Given
        EnforcementApplicationEntity draft = EnforcementApplicationEntity.builder()
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        when(enforcementOrderRepository
                .findFirstByPcsCaseCaseReferenceAndState(CASE_REFERENCE, AWAITING_SUBMISSION_TO_HMCTS))
                .thenReturn(Optional.of(draft));
        when(securityContextService.getCurrentUserDetails()).thenReturn(null);

        // When
        enforcementApplicationService.recordDraftSaved(CASE_REFERENCE);

        // Then
        assertThat(draft.getLastSavedByEmail()).isNull();
        verify(enforcementOrderRepository).save(draft);
    }

    private void stubCurrentUser() {
        UserInfo user = UserInfo.builder()
                .uid("user-id")
                .sub("saver@example.com")
                .givenName("Sam")
                .familyName("Saver")
                .build();
        when(securityContextService.getCurrentUserDetails()).thenReturn(user);
        when(securityContextService.toUserId("user-id")).thenReturn("user-id");
    }

    private static void assertLastSavedByCurrentUser(EnforcementApplicationEntity entity) {
        assertThat(entity.getLastSavedByUserId()).isEqualTo("user-id");
        assertThat(entity.getLastSavedByEmail()).isEqualTo("saver@example.com");
        assertThat(entity.getLastSavedByFirstName()).isEqualTo("Sam");
        assertThat(entity.getLastSavedByLastName()).isEqualTo("Saver");
    }

    private static Stream<Arguments> enforcementOrderTypes() {
        return Stream.of(
                arguments(WARRANT),
                arguments(WRIT)
        );
    }

}
