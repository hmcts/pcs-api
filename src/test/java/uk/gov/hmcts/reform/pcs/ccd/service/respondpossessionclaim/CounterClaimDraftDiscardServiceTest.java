package uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CounterClaimDraftDiscardServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-27T10:00:00Z");
    private static final long DISCARD_AFTER_DAYS = 90;
    private static final String DOCUMENT_URL = "http://dm-store/documents/" + UUID.randomUUID();

    @Mock
    private CounterClaimRepository counterClaimRepository;
    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private FeePaymentRepository feePaymentRepository;
    @Mock
    private DocumentImportService documentImportService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private CounterClaimDraftDiscardService underTest;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        underTest = new CounterClaimDraftDiscardService(counterClaimRepository, documentRepository,
                                                        feePaymentRepository, documentImportService,
                                                        transactionTemplate, clock);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(
            invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(
                mock(TransactionStatus.class)));
    }

    @Test
    void shouldLookForPendingCounterClaimsSubmittedBeforeCutoff() {
        // Given
        LocalDateTime expectedCutoff = LocalDateTime.of(2026, 8, 29, 10, 0);
        when(counterClaimRepository.findIdsForDraftDiscard(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED,
                                                           expectedCutoff)).thenReturn(List.of());

        // When
        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // Then
        assertThat(discarded).isZero();
        verify(counterClaimRepository).findIdsForDraftDiscard(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED,
                                                              expectedCutoff);
    }

    @Test
    void shouldDiscardCounterClaimAndRemoveItsData() {
        // Given
        CounterClaimEntity counterClaim = pendingCounterClaim();
        UUID id = counterClaim.getId();
        givenCandidates(counterClaim);
        when(documentRepository.findAllUrlsByCounterClaimId(id)).thenReturn(List.of(DOCUMENT_URL));

        // When
        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // Then
        assertThat(discarded).isEqualTo(1);
        assertThat(counterClaim.getStatus()).isEqualTo(CounterClaimState.DRAFT_DISCARDED);
        assertThat(counterClaim.getStatementOfTruth()).isNull();
        assertThat(counterClaim.getCounterClaimParties()).isEmpty();
        assertThat(counterClaim.getClaimType()).isNull();
        assertThat(counterClaim.getClaimAmount()).isNull();
        assertThat(counterClaim.getCounterClaimReasons()).isNull();
        assertThat(counterClaim.getHwfReferenceNumber()).isNull();
        assertThat(counterClaim.getNeedHelpWithFees()).isNull();
        assertThat(counterClaim.getLastModifiedDate()).isEqualTo(LocalDateTime.of(2026, 11, 27, 10, 0));
        // The link to the case and party is kept so the discarded counterclaim can still be shown
        assertThat(counterClaim.getPcsCase()).isNotNull();

        verify(documentRepository).hardDeleteClaimDocumentLinksByCounterClaimId(id);
        verify(documentRepository).hardDeleteAllByCounterClaimId(id);
        verify(feePaymentRepository).deleteUnpaidByRelatedEntityId(id, PaymentStatus.PAID);
        verify(counterClaimRepository).save(counterClaim);
        verify(documentImportService).deleteDocument(DOCUMENT_URL);
    }

    @Test
    void shouldSkipCounterClaimThatWasIssuedSinceCandidatesWereFound() {
        // Given
        CounterClaimEntity counterClaim = pendingCounterClaim();
        counterClaim.setStatus(CounterClaimState.COUNTER_CLAIM_ISSUED);
        counterClaim.setClaimIssuedDate(LocalDateTime.now());
        givenCandidates(counterClaim);

        // When
        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // Then
        assertThat(discarded).isZero();
        assertThat(counterClaim.getStatus()).isEqualTo(CounterClaimState.COUNTER_CLAIM_ISSUED);
        verify(documentRepository, never()).hardDeleteAllByCounterClaimId(any());
        verify(feePaymentRepository, never()).deleteUnpaidByRelatedEntityId(any(), any());
        verify(counterClaimRepository, never()).save(any());
    }

    @Test
    void shouldContinueWithOtherCounterClaimsWhenOneFails() {
        // Given
        CounterClaimEntity failing = pendingCounterClaim();
        CounterClaimEntity succeeding = pendingCounterClaim();
        givenCandidates(failing, succeeding);
        doThrow(new RuntimeException("db error"))
            .when(documentRepository).hardDeleteAllByCounterClaimId(failing.getId());

        // When
        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // Then
        assertThat(discarded).isEqualTo(1);
        assertThat(succeeding.getStatus()).isEqualTo(CounterClaimState.DRAFT_DISCARDED);
    }

    @Test
    void shouldStillCountDiscardWhenDocumentStoreDeletionFails() {
        // Given
        CounterClaimEntity counterClaim = pendingCounterClaim();
        givenCandidates(counterClaim);
        when(documentRepository.findAllUrlsByCounterClaimId(counterClaim.getId())).thenReturn(List.of(DOCUMENT_URL));
        doThrow(new RuntimeException("CDAM down")).when(documentImportService).deleteDocument(DOCUMENT_URL);

        // When
        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        // Then
        assertThat(discarded).isEqualTo(1);
        assertThat(counterClaim.getStatus()).isEqualTo(CounterClaimState.DRAFT_DISCARDED);
    }

    private void givenCandidates(CounterClaimEntity... counterClaims) {
        List<UUID> ids = new ArrayList<>();
        for (CounterClaimEntity counterClaim : counterClaims) {
            ids.add(counterClaim.getId());
            when(counterClaimRepository.findById(counterClaim.getId())).thenReturn(Optional.of(counterClaim));
        }
        when(counterClaimRepository.findIdsForDraftDiscard(any(), any())).thenReturn(ids);
    }

    private static CounterClaimEntity pendingCounterClaim() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().caseReference(1234L).build();
        CounterClaimEntity counterClaim = CounterClaimEntity.builder()
            .id(UUID.randomUUID())
            .pcsCase(pcsCase)
            .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED)
            .claimType(CounterClaimType.values()[0])
            .claimAmount(BigDecimal.TEN)
            .counterClaimReasons("reasons")
            .needHelpWithFees(VerticalYesNo.YES)
            .hwfReferenceNumber("HWF-123-456")
            .statementOfTruth(new StatementOfTruthEntity())
            .build();
        counterClaim.getCounterClaimParties().add(CounterClaimPartyEntity.builder().counterClaim(counterClaim).build());
        return counterClaim;
    }
}
