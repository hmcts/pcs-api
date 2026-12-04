package uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@PcsCcdEventTest
class CounterClaimDraftDiscardServiceIT extends AbstractPostgresContainerIT {

    private static final int DISCARD_AFTER_DAYS = 90;
    private static final String DOCUMENT_URL = "http://dm-store/counterclaim-evidence.pdf";

    @Autowired
    private CounterClaimDraftDiscardService underTest;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private PcsCaseRepository pcsCases;
    @Autowired
    private CounterClaimRepository counterClaims;
    @Autowired
    private FeePaymentRepository feePayments;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private DocumentImportService documentImportService;

    // AC01 has no help-with-fees reference (null); AC02 has one
    @ParameterizedTest(name = "help with fees reference: {0}")
    @NullSource
    @ValueSource(strings = "HWF-A1B-23C")
    void discardsOnlyTheCounterClaimOfAnUnpaidResponseSubmittedMoreThan90DaysAgo(String hwfReference) {
        Seeded old = seed(LocalDateTime.now().minusDays(DISCARD_AFTER_DAYS + 1),
                          CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED, PaymentStatus.NOT_PAID, hwfReference);
        final Seeded recent = seed(LocalDateTime.now().minusDays(DISCARD_AFTER_DAYS - 1),
                             CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED, PaymentStatus.NOT_PAID, hwfReference);
        final Seeded issued = seed(LocalDateTime.now().minusDays(DISCARD_AFTER_DAYS + 1),
                             CounterClaimState.COUNTER_CLAIM_ISSUED, PaymentStatus.PAID, hwfReference);

        int discarded = underTest.discardUnpaidCounterClaims(DISCARD_AFTER_DAYS);

        assertThat(discarded).isEqualTo(1);

        // The old unpaid counterclaim is discarded and everything tied to it is removed
        CounterClaimEntity discardedClaim = counterClaims.findById(old.counterClaimId()).orElseThrow();
        assertThat(discardedClaim.getStatus()).isEqualTo(CounterClaimState.DRAFT_DISCARDED);
        assertThat(discardedClaim.getCounterClaimReasons()).isNull();
        assertThat(discardedClaim.getHwfReferenceNumber()).isNull();
        assertThat(count("SELECT count(*) FROM counter_claim_party WHERE cc_id = ?", old.counterClaimId())).isZero();
        assertThat(count("SELECT count(*) FROM document WHERE counter_claim_id = ?", old.counterClaimId())).isZero();
        assertThat(count("SELECT count(*) FROM statement_of_truth WHERE id = ?", old.statementOfTruthId())).isZero();
        verify(documentImportService).deleteDocument(DOCUMENT_URL);

        // The fee payment record is kept, so a payment made later on the open service request is still recorded
        assertThat(count("SELECT count(*) FROM fee_payment WHERE related_entity_id = ?", old.counterClaimId()))
            .isOne();

        // The rest of the case, including the defendant response, is untouched
        assertThat(count("SELECT count(*) FROM defendant_response WHERE pcs_case_id = ?", old.caseId())).isOne();
        assertThat(pcsCases.findByCaseReference(old.reference())).isPresent();

        // Counterclaims that are too recent or already paid are left alone
        assertCounterClaimKept(recent, CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED);
        assertCounterClaimKept(issued, CounterClaimState.COUNTER_CLAIM_ISSUED);
    }

    private void assertCounterClaimKept(Seeded seeded, CounterClaimState expectedState) {
        assertThat(counterClaims.findById(seeded.counterClaimId()).orElseThrow().getStatus())
            .isEqualTo(expectedState);
        assertThat(count("SELECT count(*) FROM counter_claim_party WHERE cc_id = ?", seeded.counterClaimId()))
            .isOne();
        assertThat(count("SELECT count(*) FROM document WHERE counter_claim_id = ?", seeded.counterClaimId()))
            .isOne();
        assertThat(count("SELECT count(*) FROM fee_payment WHERE related_entity_id = ?", seeded.counterClaimId()))
            .isOne();
    }

    private Seeded seed(LocalDateTime responseSubmitted, CounterClaimState state, PaymentStatus paymentStatus,
                        String hwfReference) {
        long reference = cases.issue();
        return transaction.execute(status -> {
            PcsCaseEntity pcsCase = pcsCases.findByCaseReference(reference).orElseThrow();
            ClaimEntity claim = pcsCase.getClaims().getFirst();
            PartyEntity defendant = party(pcsCase, IssuedCases.DEFENDANT.split(" ")[0]);
            PartyEntity claimant = pcsCase.getParties().stream()
                .filter(party -> IssuedCases.CLAIMANT.equals(party.getOrgName()))
                .findFirst().orElseThrow();

            pcsCase.getDefendantResponses().add(DefendantResponseEntity.builder()
                .pcsCase(pcsCase)
                .claim(claim)
                .party(defendant)
                .responseSubmittedDate(responseSubmitted)
                .build());

            CounterClaimEntity counterClaim = CounterClaimEntity.builder()
                .party(defendant)
                .status(state)
                .claimAmount(BigDecimal.valueOf(500))
                .counterClaimReasons("Disrepair")
                .hwfReferenceNumber(hwfReference)
                .claimSubmittedDate(responseSubmitted)
                .claimIssuedDate(state == CounterClaimState.COUNTER_CLAIM_ISSUED ? responseSubmitted : null)
                .statementOfTruth(StatementOfTruthEntity.builder()
                    .accepted(YesOrNo.YES)
                    .fullName("Jane Doe")
                    .build())
                .build();
            counterClaim.getCounterClaimParties().add(CounterClaimPartyEntity.builder()
                .counterClaim(counterClaim)
                .party(claimant)
                .build());
            pcsCase.addCounterClaim(counterClaim);

            pcsCase.addDocuments(List.of(DocumentEntity.builder()
                .counterClaim(counterClaim)
                .party(defendant)
                .url(DOCUMENT_URL)
                .fileName("counterclaim-evidence.pdf")
                .build()));

            CounterClaimEntity saved = pcsCases.saveAndFlush(pcsCase).getCounterClaims().getLast();

            feePayments.saveAndFlush(FeePaymentEntity.builder()
                .claim(claim)
                .party(defendant)
                .amount(BigDecimal.valueOf(35))
                .paymentStatus(paymentStatus)
                .paymentCallbackHandlerType(PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE)
                .relatedEntityId(saved.getId())
                .build());

            return new Seeded(reference, pcsCase.getId(), saved.getId(), saved.getStatementOfTruth().getId());
        });
    }

    private static PartyEntity party(PcsCaseEntity pcsCase, String firstName) {
        return pcsCase.getParties().stream()
            .filter(party -> firstName.equals(party.getFirstName()))
            .findFirst().orElseThrow();
    }

    private int count(String sql, Object id) {
        Integer count = jdbc.queryForObject(sql, Integer.class, id);
        return count == null ? 0 : count;
    }

    private record Seeded(long reference, UUID caseId, UUID counterClaimId, Integer statementOfTruthId) {
    }
}
