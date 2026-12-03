package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Finding draft enforcement applications due a reminder")
class EnforcementDraftReminderRepositoryIT extends AbstractPostgresContainerIT {

    private static final long CASE_REFERENCE = 1234567890123456L;
    private static final List<EnforcementState> DRAFT_STATES =
        List.of(AWAITING_SUBMISSION_TO_HMCTS, PENDING_CASE_ISSUED);

    @Autowired
    private EnforcementOrderRepository enforcementOrderRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EntityManager entityManager;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private PcsCaseEntity pcsCase;

    @BeforeEach
    void setUp() {
        pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build());
    }

    @Test
    @DisplayName("finds drafts saved 16 to 30 days ago that have not been reminded since they were saved")
    void findsDraftsDueAReminder() {
        final UUID awaiting = application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(20), null);
        final UUID pending = application(PENDING_CASE_ISSUED, daysAgo(20), null);
        final UUID remindedBeforeLastSave = application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(20), daysAgo(25));
        application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(10), null);
        application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(31), null);
        application(CASE_PROGRESSION, daysAgo(20), null);
        application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(20), daysAgo(1));

        List<UUID> due = enforcementOrderRepository.findIdsDueDraftReminder(DRAFT_STATES, daysAgo(16), daysAgo(30));

        assertThat(due).containsExactlyInAnyOrder(awaiting, pending, remindedBeforeLastSave);
    }

    @Test
    @DisplayName("records the reminder without restarting the deletion clock")
    void marksReminderSentWithoutChangingLastModified() {
        Instant lastSaved = daysAgo(20);
        UUID id = application(AWAITING_SUBMISSION_TO_HMCTS, lastSaved, null);

        enforcementOrderRepository.markDraftReminderSent(id, now);
        entityManager.clear();

        EnforcementOrderEntity saved = enforcementOrderRepository.findById(id).orElseThrow();
        assertThat(saved.getDraftReminderSentAt()).isEqualTo(now);
        assertThat(saved.getLastModifiedAt()).isEqualTo(lastSaved);
        assertThat(enforcementOrderRepository.findIdsDueDraftReminder(DRAFT_STATES, daysAgo(16), daysAgo(30)))
            .doesNotContain(id);
    }

    @Test
    @DisplayName("finds the case's application that is awaiting submission")
    void findsAwaitingApplicationForCase() {
        application(CASE_PROGRESSION, daysAgo(5), null);
        UUID awaiting = application(AWAITING_SUBMISSION_TO_HMCTS, daysAgo(5), null);

        assertThat(enforcementOrderRepository
                       .findFirstByPcsCaseCaseReferenceAndState(CASE_REFERENCE, AWAITING_SUBMISSION_TO_HMCTS))
            .get()
            .extracting(EnforcementOrderEntity::getId)
            .isEqualTo(awaiting);
    }

    private UUID application(EnforcementState state, Instant lastModifiedAt, Instant reminderSentAt) {
        EnforcementOrderEntity saved = enforcementOrderRepository.saveAndFlush(EnforcementOrderEntity.builder()
            .pcsCase(pcsCase)
            .enforcementOrder(EnforcementOrder.builder().build())
            .state(state)
            .build());

        // A bulk update, so @UpdateTimestamp does not overwrite the time being set.
        entityManager.createQuery("""
                update EnforcementOrderEntity e
                set e.lastModifiedAt = :lastModifiedAt, e.draftReminderSentAt = :reminderSentAt
                where e.id = :id
                """)
            .setParameter("lastModifiedAt", lastModifiedAt)
            .setParameter("reminderSentAt", reminderSentAt)
            .setParameter("id", saved.getId())
            .executeUpdate();
        entityManager.clear();
        pcsCase = pcsCaseRepository.findById(pcsCase.getId()).orElseThrow();
        return saved.getId();
    }

    private Instant daysAgo(int days) {
        return now.minus(days, ChronoUnit.DAYS);
    }
}
