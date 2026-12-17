package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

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
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;

@SpringBootTest
@ActiveProfiles("integration")
@Transactional
@DisplayName("Draft enforcement deletion")
class DraftEnforcementDeletionServiceIT extends AbstractPostgresContainerIT {

    private static final int DISCARD_AFTER_DAYS = 30;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private EnforcementOrderRepository enforcementOrderRepository;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private DraftEnforcementDeletionService underTest;

    @Test
    @DisplayName("deletes an expired deletion request's draft but keeps the newer draft started on the same case")
    void shouldKeepNewerDraftOnTheSameCaseWhenDeletingRequestedDraft() {
        // Given
        PcsCaseEntity pcsCase = saveCase(2000000000000001L);
        EnforcementApplicationEntity requested = saveApplication(pcsCase, REQUESTED_FOR_DELETION, daysAgo(31));
        DraftCaseDataEntity requestedDraft = saveLinkedDraft(requested, daysAgo(35));
        EnforcementApplicationEntity active = saveApplication(pcsCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(1));
        DraftCaseDataEntity activeDraft = saveLinkedDraft(active, daysAgo(1));

        // When
        underTest.markCasesRequestedForDeletionAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(requestedDraft.getId())).isFalse();
        assertThat(draftCaseDataRepository.existsById(activeDraft.getId())).isTrue();
        assertThat(stateOf(requested)).isEqualTo(DRAFT_DISCARDED);
        assertThat(stateOf(active)).isEqualTo(AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Test
    @DisplayName("keeps a deletion request and its draft until the request itself expires")
    void shouldKeepRequestedApplicationWithinRetentionPeriod() {
        // Given
        PcsCaseEntity pcsCase = saveCase(2000000000000002L);
        EnforcementApplicationEntity requested = saveApplication(pcsCase, REQUESTED_FOR_DELETION, daysAgo(5));
        DraftCaseDataEntity requestedDraft = saveLinkedDraft(requested, daysAgo(5));

        // When
        underTest.markCasesRequestedForDeletionAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(requestedDraft.getId())).isTrue();
        assertThat(stateOf(requested)).isEqualTo(REQUESTED_FOR_DELETION);
    }

    @Test
    @DisplayName("does not discard an active application because an older draft on the same case has expired")
    void shouldJudgeAwaitingApplicationOnItsOwnDraftOnly() {
        // Given
        PcsCaseEntity pcsCase = saveCase(2000000000000003L);
        EnforcementApplicationEntity requested = saveApplication(pcsCase, REQUESTED_FOR_DELETION, daysAgo(5));
        saveLinkedDraft(requested, daysAgo(40));
        EnforcementApplicationEntity active = saveApplication(pcsCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(40));
        saveLinkedDraft(active, daysAgo(1));

        // When
        underTest.markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // Then
        assertThat(stateOf(active)).isEqualTo(AWAITING_SUBMISSION_TO_HMCTS);
        assertThat(stateOf(requested)).isEqualTo(REQUESTED_FOR_DELETION);
    }

    @Test
    @DisplayName("discards an active application whose own draft has not been updated within the retention period")
    void shouldDiscardAwaitingApplicationWhoseOwnDraftHasExpired() {
        // Given
        PcsCaseEntity pcsCase = saveCase(2000000000000004L);
        EnforcementApplicationEntity active = saveApplication(pcsCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(1));
        saveLinkedDraft(active, daysAgo(31));

        // When
        underTest.markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // Then
        assertThat(stateOf(active)).isEqualTo(DRAFT_DISCARDED);
    }

    @Test
    @DisplayName("judges an active application with no draft on its own last update")
    void shouldJudgeAwaitingApplicationWithoutDraftOnItsOwnLastUpdate() {
        // Given
        PcsCaseEntity expiredCase = saveCase(2000000000000005L);
        EnforcementApplicationEntity expired = saveApplication(expiredCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(31));
        PcsCaseEntity recentCase = saveCase(2000000000000006L);
        EnforcementApplicationEntity recent = saveApplication(recentCase, AWAITING_SUBMISSION_TO_HMCTS, daysAgo(5));

        // When
        underTest.markExpiredCasesAsDraftDiscarded(DISCARD_AFTER_DAYS);

        // Then
        assertThat(stateOf(expired)).isEqualTo(DRAFT_DISCARDED);
        assertThat(stateOf(recent)).isEqualTo(AWAITING_SUBMISSION_TO_HMCTS);
    }

    private PcsCaseEntity saveCase(long caseReference) {
        return pcsCaseRepository.saveAndFlush(PcsCaseEntity.builder().caseReference(caseReference).build());
    }

    private EnforcementApplicationEntity saveApplication(PcsCaseEntity pcsCase, EnforcementState state,
                                                   Instant lastModifiedAt) {
        EnforcementApplicationEntity application = enforcementOrderRepository.saveAndFlush(
            EnforcementApplicationEntity.builder()
                .pcsCase(pcsCase)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(state)
                .build());
        backdateApplication(application.getId(), lastModifiedAt);
        return application;
    }

    private DraftCaseDataEntity saveLinkedDraft(EnforcementApplicationEntity application, Instant lastModifiedAt) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(application.getPcsCase().getCaseReference());
        draft.setCaseData("{}");
        draft.setEventId(EventId.enforceTheOrder);
        draft.setIdamUserId(UUID.randomUUID().toString());
        draft.setOrganisationId("ORG1");
        DraftCaseDataEntity saved = draftCaseDataRepository.saveAndFlush(draft);

        entityManager.flush();
        entityManager.createNativeQuery(
                "UPDATE public.enf_application SET draft_case_data_id = :draftId WHERE id = :id")
            .setParameter("draftId", saved.getId())
            .setParameter("id", application.getId())
            .executeUpdate();
        entityManager.createNativeQuery(
                "UPDATE draft.draft_case_data SET created_at = :at, last_modified_at = :at WHERE id = :id")
            .setParameter("at", lastModifiedAt)
            .setParameter("id", saved.getId())
            .executeUpdate();
        entityManager.clear();
        return saved;
    }

    // Hibernate stamps last_modified_at on save, so it is back-dated afterwards in SQL.
    private void backdateApplication(UUID applicationId, Instant lastModifiedAt) {
        entityManager.flush();
        entityManager.createNativeQuery(
                "UPDATE public.enf_application SET last_modified_at = :at WHERE id = :id")
            .setParameter("at", lastModifiedAt)
            .setParameter("id", applicationId)
            .executeUpdate();
        entityManager.clear();
    }

    private EnforcementState stateOf(EnforcementApplicationEntity application) {
        entityManager.clear();
        return enforcementOrderRepository.findById(application.getId()).orElseThrow().getState();
    }

    private static Instant daysAgo(int days) {
        return Instant.now().minus(days, ChronoUnit.DAYS);
    }
}
