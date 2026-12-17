package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Finding draft enforcement applications due a reminder")
class EnforcementDraftReminderRepositoryIT extends AbstractPostgresContainerIT {

    @Autowired
    private EnforcementOrderRepository enforcementOrderRepository;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EntityManager entityManager;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final AtomicLong nextCaseReference = new AtomicLong(1234567890123000L);

    @Test
    @DisplayName("awaiting submission: due when the oldest draft was saved 16 to 30 days ago and not reminded since")
    void findsAwaitingApplicationsByTheirDraft() {
        final UUID due = awaitingApplicationWithDrafts(null, daysAgo(20));
        final UUID dueByOldestDraft = awaitingApplicationWithDrafts(null, daysAgo(20), daysAgo(2));
        final UUID remindedBeforeLastSave = awaitingApplicationWithDrafts(daysAgo(25), daysAgo(20));
        awaitingApplicationWithDrafts(null, daysAgo(10));
        awaitingApplicationWithDrafts(null, daysAgo(31));
        awaitingApplicationWithDrafts(daysAgo(1), daysAgo(20));
        awaitingApplicationWithDrafts(null);

        List<UUID> found = enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(
            AWAITING_SUBMISSION_TO_HMCTS, EventId.enforceTheOrder, daysAgo(16), daysAgo(30));

        assertThat(found).containsExactlyInAnyOrder(due, dueByOldestDraft, remindedBeforeLastSave);
    }

    @Test
    @DisplayName("awaiting submission: the application's own last modified time does not count")
    void ignoresAwaitingApplicationsOwnLastModified() {
        long caseReference = nextCaseReference.incrementAndGet();
        application(newCase(caseReference), AWAITING_SUBMISSION_TO_HMCTS, daysAgo(20), null);
        draft(caseReference, daysAgo(5));

        assertThat(enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(
            AWAITING_SUBMISSION_TO_HMCTS, EventId.enforceTheOrder, daysAgo(16), daysAgo(30))).isEmpty();
    }

    @Test
    @DisplayName("pending case issued: due when submitted 16 to 30 days ago and not reminded since")
    void findsSubmittedApplicationsByTheirOwnLastModified() {
        final UUID due = submittedApplication(PENDING_CASE_ISSUED, daysAgo(20), null);
        final UUID remindedBeforeSubmission = submittedApplication(PENDING_CASE_ISSUED, daysAgo(20), daysAgo(25));
        submittedApplication(PENDING_CASE_ISSUED, daysAgo(10), null);
        submittedApplication(PENDING_CASE_ISSUED, daysAgo(31), null);
        submittedApplication(PENDING_CASE_ISSUED, daysAgo(20), daysAgo(1));
        submittedApplication(CASE_PROGRESSION, daysAgo(20), null);

        List<UUID> found = enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(
            PENDING_CASE_ISSUED, daysAgo(16), daysAgo(30));

        assertThat(found).containsExactlyInAnyOrder(due, remindedBeforeSubmission);
    }

    @Test
    @DisplayName("records the reminder without changing the application's last modified time")
    void marksReminderSentWithoutChangingLastModified() {
        Instant lastModified = daysAgo(20);
        UUID id = submittedApplication(PENDING_CASE_ISSUED, lastModified, null);

        enforcementOrderRepository.markDraftReminderSent(id, now);
        entityManager.clear();

        EnforcementApplicationEntity saved = enforcementOrderRepository.findById(id).orElseThrow();
        assertThat(saved.getDraftReminderSentAt()).isEqualTo(now);
        assertThat(saved.getLastModifiedAt()).isEqualTo(lastModified);
        assertThat(enforcementOrderRepository.findIdsOfSubmittedApplicationsDueDraftReminder(
            PENDING_CASE_ISSUED, daysAgo(16), daysAgo(30))).doesNotContain(id);
    }

    @Test
    @DisplayName("finds the earliest save of the case's enforcement drafts")
    void findsEarliestDraftSave() {
        long caseReference = nextCaseReference.incrementAndGet();
        draft(caseReference, daysAgo(3));
        draft(caseReference, daysAgo(9));

        assertThat(draftCaseDataRepository.findEarliestLastModifiedAt(caseReference, EventId.enforceTheOrder))
            .contains(daysAgo(9));
        assertThat(draftCaseDataRepository.findEarliestLastModifiedAt(caseReference, EventId.respondPossessionClaim))
            .isEmpty();
    }

    @Test
    @DisplayName("finds the case's application that is awaiting submission")
    void findsAwaitingApplicationForCase() {
        long caseReference = nextCaseReference.incrementAndGet();
        PcsCaseEntity pcsCase = newCase(caseReference);
        application(pcsCase, CASE_PROGRESSION, daysAgo(5), null);
        UUID awaiting = application(pcsCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(5), null);

        assertThat(enforcementOrderRepository
                       .findFirstByPcsCaseCaseReferenceAndState(caseReference, AWAITING_SUBMISSION_TO_HMCTS))
            .get()
            .extracting(EnforcementApplicationEntity::getId)
            .isEqualTo(awaiting);
    }

    private UUID awaitingApplicationWithDrafts(Instant reminderSentAt, Instant... draftsLastSaved) {
        long caseReference = nextCaseReference.incrementAndGet();
        UUID id = application(newCase(caseReference), AWAITING_SUBMISSION_TO_HMCTS, now, reminderSentAt);
        for (Instant lastSaved : draftsLastSaved) {
            draft(caseReference, lastSaved);
        }
        return id;
    }

    private UUID submittedApplication(EnforcementState state, Instant lastModifiedAt, Instant reminderSentAt) {
        return application(newCase(nextCaseReference.incrementAndGet()), state, lastModifiedAt, reminderSentAt);
    }

    private PcsCaseEntity newCase(long caseReference) {
        return pcsCaseRepository.save(PcsCaseEntity.builder().caseReference(caseReference).build());
    }

    private UUID application(PcsCaseEntity pcsCase, EnforcementState state, Instant lastModifiedAt,
                             Instant reminderSentAt) {
        EnforcementApplicationEntity saved = enforcementOrderRepository.saveAndFlush(
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(state)
                .build());

        // A bulk update, so @UpdateTimestamp does not overwrite the time being set.
        entityManager.createQuery("""
                update EnforcementApplicationEntity e
                set e.lastModifiedAt = :lastModifiedAt, e.draftReminderSentAt = :reminderSentAt
                where e.id = :id
                """)
            .setParameter("lastModifiedAt", lastModifiedAt)
            .setParameter("reminderSentAt", reminderSentAt)
            .setParameter("id", saved.getId())
            .executeUpdate();
        entityManager.clear();
        return saved.getId();
    }

    private void draft(long caseReference, Instant lastModifiedAt) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(caseReference);
        draft.setEventId(EventId.enforceTheOrder);
        draft.setCaseData("{}");
        draft.setIdamUserId(UUID.randomUUID().toString());
        DraftCaseDataEntity saved = draftCaseDataRepository.saveAndFlush(draft);

        // A bulk update, so @UpdateTimestamp does not overwrite the time being set.
        entityManager.createQuery(
                "update DraftCaseDataEntity d set d.lastModifiedAt = :lastModifiedAt where d.id = :id")
            .setParameter("lastModifiedAt", lastModifiedAt)
            .setParameter("id", saved.getId())
            .executeUpdate();
        entityManager.clear();
    }

    private Instant daysAgo(int days) {
        return now.minus(days, ChronoUnit.DAYS);
    }
}
