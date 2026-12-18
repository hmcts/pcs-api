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
    @DisplayName("awaiting submission: due when its draft was saved 16 to 30 days ago and not reminded since")
    void findsAwaitingApplicationsByTheirOwnDraft() {
        final UUID due = awaitingApplication(now, null, daysAgo(20));
        final UUID remindedBeforeLastSave = awaitingApplication(now, daysAgo(25), daysAgo(20));
        awaitingApplication(now, null, daysAgo(10));
        awaitingApplication(now, null, daysAgo(31));
        awaitingApplication(now, daysAgo(1), daysAgo(20));

        assertThat(findAwaitingDue()).containsExactlyInAnyOrder(due, remindedBeforeLastSave);
    }

    @Test
    @DisplayName("awaiting submission: with no draft, counted from the application's own last modified time")
    void fallsBackToTheApplicationWhenItHasNoDraft() {
        final UUID due = awaitingApplication(daysAgo(20), null, null);
        awaitingApplication(daysAgo(5), null, null);

        assertThat(findAwaitingDue()).containsExactly(due);
    }

    @Test
    @DisplayName("awaiting submission: only the application's own draft counts, not other drafts on the case")
    void ignoresOtherDraftsAndTheApplicationsOwnTimeWhenItHasADraft() {
        long caseReference = nextCaseReference.incrementAndGet();
        UUID id = application(newCase(caseReference), AWAITING_SUBMISSION_TO_HMCTS, daysAgo(20), null);
        linkDraft(id, draft(caseReference, daysAgo(5)));
        draft(caseReference, daysAgo(20));

        assertThat(findAwaitingDue()).doesNotContain(id);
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

    private List<UUID> findAwaitingDue() {
        return enforcementOrderRepository.findIdsOfAwaitingApplicationsDueDraftReminder(
            AWAITING_SUBMISSION_TO_HMCTS, daysAgo(16), daysAgo(30));
    }

    /**
     * An awaiting application, with its own draft last saved at {@code draftLastSaved} unless that is null.
     */
    private UUID awaitingApplication(Instant lastModifiedAt, Instant reminderSentAt, Instant draftLastSaved) {
        long caseReference = nextCaseReference.incrementAndGet();
        UUID id = application(newCase(caseReference), AWAITING_SUBMISSION_TO_HMCTS, lastModifiedAt, reminderSentAt);
        if (draftLastSaved != null) {
            linkDraft(id, draft(caseReference, draftLastSaved));
        }
        return id;
    }

    /** Links the draft to the application, as the enforcement journey does (enf_application.draft_case_data_id). */
    private void linkDraft(UUID applicationId, Integer draftId) {
        entityManager.createNativeQuery("update enf_application set draft_case_data_id = :draftId where id = :id")
            .setParameter("draftId", draftId)
            .setParameter("id", applicationId)
            .executeUpdate();
        entityManager.clear();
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

    private Integer draft(long caseReference, Instant lastModifiedAt) {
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
        return saved.getId();
    }

    private Instant daysAgo(int days) {
        return now.minus(days, ChronoUnit.DAYS);
    }
}
