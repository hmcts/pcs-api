package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.enforceTheOrder;

@Slf4j
@AllArgsConstructor
@Service
public class DraftEnforcementDeletionService {

    private final DraftCaseDataRepository draftCaseDataRepository;
    private final EnforcementOrderRepository enforcementOrderRepository;

    @Transactional
    public void markExpiredCasesAsDraftDiscarded(long discardDays) {
        Instant cutoff = Instant.now().minus(discardDays, ChronoUnit.DAYS);
        log.info("Marking expired enforcement applications as discarded before {}", cutoff);
        int expiredUnsubmittedDraftApplications = enforcementOrderRepository.updateStateForExpiredUnsubmittedDrafts(
                cutoff,
                AWAITING_SUBMISSION_TO_HMCTS,
                DRAFT_DISCARDED
        );
        int expiredSubmittedDraftApplications = enforcementOrderRepository.updateStateForExpiredSubmittedDrafts(
                cutoff,
                PENDING_CASE_ISSUED,
                DRAFT_DISCARDED
        );
        log.info(
                "Marked {} expired awaiting and {} expired pending enforcement applications as discarded.",
                expiredUnsubmittedDraftApplications,
                expiredSubmittedDraftApplications
        );
    }

    @Transactional
    public void markCasesRequestedForDeletionAsDraftDiscarded(int discardDays) {
        Instant cutoff = Instant.now().minus(discardDays, ChronoUnit.DAYS);
        List<UUID> applicationIds = enforcementOrderRepository.findIdsByStateAndLastModifiedAtBefore(
            REQUESTED_FOR_DELETION,
            cutoff
        );
        if (applicationIds.isEmpty()) {
            log.info("No enforcement applications are marked for deletion.");
            return;
        }

        // Only each application's own draft: a newer draft on the same case belongs to another application.
        List<Integer> draftIds = enforcementOrderRepository.findDraftCaseDataIdsByIdIn(applicationIds);
        if (!draftIds.isEmpty()) {
            draftCaseDataRepository.deleteAllByIdInBatch(draftIds);
        }
        log.info("Removed {} enforcement drafts marked for deletion.", draftIds.size());
        int numberUpdated = enforcementOrderRepository.updateStateByIdInAndState(
                applicationIds,
                REQUESTED_FOR_DELETION,
                DRAFT_DISCARDED
        );
        log.info("Marked {} enforcement applications as draft discarded.", numberUpdated);
    }

    @Transactional
    public void deleteCasesMarkedAsDraftDiscarded(int discardDays) {
        deleteFromDraftTable(discardDays);
        int numberRemoved = enforcementOrderRepository.deleteByState(EnforcementState.DRAFT_DISCARDED);
        log.info("Deleted {} enforcement applications marked as draft discarded.", numberRemoved);
    }

    private void deleteFromDraftTable(int discardDays) {
        Instant cutoff = Instant.now().minus(discardDays, ChronoUnit.DAYS);
        log.info("Running deletion of Enforcement Drafts at a cut off of {}", cutoff);
        int numberRemoved = draftCaseDataRepository
                .deleteByEventIdAndLastModifiedBefore(enforceTheOrder, cutoff);
        log.info("Removed: {} draft cases.", numberRemoved);
    }
}
