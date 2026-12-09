package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DraftEnforcementDeletionServiceTest {

    @Mock
    private DraftCaseDataRepository draftCaseDataRepository;

    @Mock
    private EnforcementOrderRepository enforcementOrderRepository;

    private DraftEnforcementDeletionService underTest;

    @BeforeEach
    void setUp() {
        underTest = new DraftEnforcementDeletionService(draftCaseDataRepository, enforcementOrderRepository);
    }

    @Test
    void shouldMarkExpiredEnforcementApplicationsAsDiscarded() {
        // Given
        long discardDays = 30L;
        final Instant beforeInvocation = Instant.now();

        // When
        underTest.markExpiredCasesAsDraftDiscarded(discardDays);

        // Then
        Instant afterInvocation = Instant.now();
        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredUnsubmittedDrafts(
                cutoffCaptor.capture(),
                eq(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS),
                eq(EnforcementState.DRAFT_DISCARDED),
                eq(EventId.enforceTheOrder)
        );
        ArgumentCaptor<Instant> pendingCutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredSubmittedDrafts(
                pendingCutoffCaptor.capture(),
                eq(EnforcementState.PENDING_CASE_ISSUED),
                eq(EnforcementState.DRAFT_DISCARDED)
        );

        Instant cutoff = cutoffCaptor.getValue();
        assertThat(cutoff)
                .isAfterOrEqualTo(beforeInvocation.minus(discardDays, ChronoUnit.DAYS))
                .isBeforeOrEqualTo(afterInvocation.minus(discardDays, ChronoUnit.DAYS));
        assertThat(pendingCutoffCaptor.getValue()).isEqualTo(cutoff);
    }

    @Test
    void shouldUseCurrentTimeAsCutoffWhenDiscardDaysIsZero() {
        // Given
        final Instant beforeInvocation = Instant.now();

        // When
        underTest.markExpiredCasesAsDraftDiscarded(0L);

        // Then
        Instant afterInvocation = Instant.now();
        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredUnsubmittedDrafts(
                cutoffCaptor.capture(),
                eq(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS),
                eq(EnforcementState.DRAFT_DISCARDED),
                eq(EventId.enforceTheOrder)
        );
        ArgumentCaptor<Instant> pendingCutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredSubmittedDrafts(
                pendingCutoffCaptor.capture(),
                eq(EnforcementState.PENDING_CASE_ISSUED),
                eq(EnforcementState.DRAFT_DISCARDED)
        );

        Instant cutoff = cutoffCaptor.getValue();
        assertThat(cutoff.isBefore(beforeInvocation)).isFalse();
        assertThat(cutoff.isAfter(afterInvocation)).isFalse();
        assertThat(pendingCutoffCaptor.getValue()).isEqualTo(cutoff);
    }

    @Test
    void shouldUseFutureCutoffWhenDiscardDaysIsNegative() {
        // Given
        long discardDays = -1L;
        final Instant beforeInvocation = Instant.now();

        // When
        underTest.markExpiredCasesAsDraftDiscarded(discardDays);

        // Then
        Instant afterInvocation = Instant.now();
        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredUnsubmittedDrafts(
                cutoffCaptor.capture(),
                eq(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS),
                eq(EnforcementState.DRAFT_DISCARDED),
                eq(EventId.enforceTheOrder)
        );
        ArgumentCaptor<Instant> pendingCutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(enforcementOrderRepository).updateStateForExpiredSubmittedDrafts(
                pendingCutoffCaptor.capture(),
                eq(EnforcementState.PENDING_CASE_ISSUED),
                eq(EnforcementState.DRAFT_DISCARDED)
        );

        Instant cutoff = cutoffCaptor.getValue();
        assertThat(cutoff)
                .isAfterOrEqualTo(beforeInvocation.minus(discardDays, ChronoUnit.DAYS))
                .isBeforeOrEqualTo(afterInvocation.minus(discardDays, ChronoUnit.DAYS));
        assertThat(pendingCutoffCaptor.getValue()).isEqualTo(cutoff);
    }

    @Test
    void shouldDeleteDraftDataAndMarkRequestedApplicationsAsDiscardedAfterExpiry() {
        List<Long> caseReferences = List.of(1001L, 1002L);
        int discardDays = 30;
        final Instant beforeInvocation = Instant.now();
        when(enforcementOrderRepository.findCaseReferencesByStateAndLastModifiedAtBefore(
            eq(EnforcementState.REQUESTED_FOR_DELETION),
            any(Instant.class)
        ))
                .thenReturn(caseReferences);

        underTest.markCasesRequestedForDeletionAsDraftDiscarded(discardDays);

        Instant afterInvocation = Instant.now();
        ArgumentCaptor<Instant> cutoffCaptor = ArgumentCaptor.forClass(Instant.class);
        var deletionOrder = inOrder(enforcementOrderRepository, draftCaseDataRepository);
        deletionOrder.verify(enforcementOrderRepository)
            .findCaseReferencesByStateAndLastModifiedAtBefore(
                eq(EnforcementState.REQUESTED_FOR_DELETION),
                cutoffCaptor.capture()
            );
        deletionOrder.verify(draftCaseDataRepository).deleteByEventIdAndCaseReferenceIn(
                EventId.enforceTheOrder,
                caseReferences
        );
        deletionOrder.verify(enforcementOrderRepository).updateStateByCaseReferenceInAndState(
                caseReferences,
                EnforcementState.REQUESTED_FOR_DELETION,
                EnforcementState.DRAFT_DISCARDED
        );
        assertThat(cutoffCaptor.getValue())
            .isAfterOrEqualTo(beforeInvocation.minus(discardDays, ChronoUnit.DAYS))
            .isBeforeOrEqualTo(afterInvocation.minus(discardDays, ChronoUnit.DAYS));
    }

    @Test
    void shouldNotDeleteDraftDataWhenNoDeletionRequestsHaveExpired() {
        when(enforcementOrderRepository.findCaseReferencesByStateAndLastModifiedAtBefore(
            eq(EnforcementState.REQUESTED_FOR_DELETION),
            any(Instant.class)
        ))
                .thenReturn(List.of());

        underTest.markCasesRequestedForDeletionAsDraftDiscarded(30);

        verify(draftCaseDataRepository, never()).deleteByEventIdAndCaseReferenceIn(
                eq(EventId.enforceTheOrder),
                anyCollection()
        );
        verify(enforcementOrderRepository, never()).updateStateByCaseReferenceInAndState(
                anyCollection(),
                eq(EnforcementState.REQUESTED_FOR_DELETION),
                eq(EnforcementState.DRAFT_DISCARDED)
        );
    }

    @Test
    void shouldDeleteDraftDataAndApplicationsMarkedAsDiscarded() {
        underTest.deleteCasesMarkedAsDraftDiscarded(30);

        verify(draftCaseDataRepository).deleteByEventIdAndCutoff(
                eq(EventId.enforceTheOrder),
                any(Instant.class)
        );
        verify(enforcementOrderRepository).deleteByState(EnforcementState.DRAFT_DISCARDED);
    }
}