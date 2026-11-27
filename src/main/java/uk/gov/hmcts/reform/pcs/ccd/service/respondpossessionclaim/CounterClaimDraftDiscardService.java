package uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Discards counterclaims that were submitted with a defendant response but never paid for.
 *
 * <p>Only the counterclaim is affected: its data, party links, statement of truth, documents and unpaid fee
 * payments are removed and its status becomes {@link CounterClaimState#DRAFT_DISCARDED}. The case, the defendant
 * response and everything else on the case are left as they are.</p>
 */
@Slf4j
@Service
public class CounterClaimDraftDiscardService {

    private final CounterClaimRepository counterClaimRepository;
    private final DocumentRepository documentRepository;
    private final FeePaymentRepository feePaymentRepository;
    private final DocumentImportService documentImportService;
    private final TransactionTemplate transactionTemplate;
    private final Clock utcClock;

    public CounterClaimDraftDiscardService(CounterClaimRepository counterClaimRepository,
                                           DocumentRepository documentRepository,
                                           FeePaymentRepository feePaymentRepository,
                                           DocumentImportService documentImportService,
                                           TransactionTemplate transactionTemplate,
                                           @Qualifier("utcClock") Clock utcClock) {
        this.counterClaimRepository = counterClaimRepository;
        this.documentRepository = documentRepository;
        this.feePaymentRepository = feePaymentRepository;
        this.documentImportService = documentImportService;
        this.transactionTemplate = transactionTemplate;
        this.utcClock = utcClock;
    }

    /**
     * Discards every unpaid counterclaim whose response was submitted more than {@code discardAfterDays} ago.
     * Each counterclaim is discarded in its own transaction, so one failure does not stop the rest.
     *
     * @return the number of counterclaims discarded
     */
    public int discardUnpaidCounterClaims(long discardAfterDays) {
        LocalDateTime cutoff = LocalDateTime.now(utcClock).minusDays(discardAfterDays);
        List<UUID> counterClaimIds = counterClaimRepository.findIdsForDraftDiscard(
            CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED, cutoff);
        log.info("Found {} unpaid counterclaims with a response submitted before {}", counterClaimIds.size(), cutoff);

        int discarded = 0;
        for (UUID counterClaimId : counterClaimIds) {
            try {
                List<String> documentUrls = transactionTemplate.execute(status -> discard(counterClaimId));
                if (documentUrls != null) {
                    deleteFromDocumentStore(counterClaimId, documentUrls);
                    discarded++;
                }
            } catch (RuntimeException e) {
                log.error("Failed to discard counterclaim {}", counterClaimId, e);
            }
        }
        log.info("Discarded {} of {} unpaid counterclaims", discarded, counterClaimIds.size());
        return discarded;
    }

    /**
     * Returns the URLs of the documents removed, or null when the counterclaim was skipped.
     */
    private List<String> discard(UUID counterClaimId) {
        CounterClaimEntity counterClaim = counterClaimRepository.findById(counterClaimId).orElse(null);
        // Re-checked inside the transaction in case it was paid since the candidates were found
        if (counterClaim == null
            || counterClaim.getStatus() != CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED
            || counterClaim.getClaimIssuedDate() != null) {
            log.info("Skipping counterclaim {} as it is no longer awaiting payment", counterClaimId);
            return null;
        }

        final List<String> documentUrls = documentRepository.findAllUrlsByCounterClaimId(counterClaimId);
        documentRepository.hardDeleteClaimDocumentLinksByCounterClaimId(counterClaimId);
        int documentsRemoved = documentRepository.hardDeleteAllByCounterClaimId(counterClaimId);
        int feePaymentsRemoved = feePaymentRepository.deleteUnpaidByRelatedEntityId(
            counterClaimId, PaymentStatus.PAID);

        clearCounterClaimData(counterClaim);
        counterClaimRepository.save(counterClaim);

        log.info("Discarded counterclaim {} on case {}: removed {} documents and {} unpaid fee payments",
                 counterClaimId, counterClaim.getPcsCase().getCaseReference(), documentsRemoved, feePaymentsRemoved);
        return documentUrls;
    }

    private void clearCounterClaimData(CounterClaimEntity counterClaim) {
        counterClaim.setStatus(CounterClaimState.DRAFT_DISCARDED);
        counterClaim.setLastModifiedDate(LocalDateTime.now(utcClock));

        // Orphan removal deletes the statement of truth and counter_claim_party rows
        counterClaim.setStatementOfTruth(null);
        counterClaim.getCounterClaimParties().clear();

        counterClaim.setClaimType(null);
        counterClaim.setIsClaimAmountKnown(null);
        counterClaim.setClaimAmount(null);
        counterClaim.setEstimatedMaxClaimAmount(null);
        counterClaim.setCounterClaimFor(null);
        counterClaim.setCounterClaimReasons(null);
        counterClaim.setOtherOrderRequestDetails(null);
        counterClaim.setOtherOrderRequestFacts(null);
        counterClaim.setNeedHelpWithFees(null);
        counterClaim.setAppliedForHwf(null);
        counterClaim.setHwfReferenceNumber(null);
    }

    private void deleteFromDocumentStore(UUID counterClaimId, List<String> documentUrls) {
        for (String url : documentUrls) {
            try {
                documentImportService.deleteDocument(url);
            } catch (RuntimeException e) {
                // The database rows are already gone, so a stray file is logged rather than retried
                log.warn("Failed to delete document {} of discarded counterclaim {} from the document store",
                         url, counterClaimId, e);
            }
        }
    }
}
