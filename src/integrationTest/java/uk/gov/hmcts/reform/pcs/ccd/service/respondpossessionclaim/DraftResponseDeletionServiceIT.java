package uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

@PcsCcdEventTest
@Transactional
class DraftResponseDeletionServiceIT extends AbstractPostgresContainerIT {

    private static final int DISCARD_AFTER_DAYS = 30;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private DraftCaseDataService draftCaseDataService;

    @Autowired
    private SecurityContextService securityContextService;

    @Autowired
    private DraftResponseDeletionService underTest;

    @Test
    void shouldDeleteResponseDraftNotUpdatedForLongerThanDiscardDays() {
        // Given
        DraftCaseDataEntity draft = saveCitizenDraft(1000000000000001L, EventId.respondPossessionClaim,
                                                     daysAgo(40), daysAgo(31));

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(draft.getId())).isFalse();
    }

    @Test
    void shouldKeepResponseDraftUpdatedWithinDiscardDaysEvenIfCreatedEarlier() {
        // Given
        DraftCaseDataEntity draft = saveCitizenDraft(1000000000000002L, EventId.respondPossessionClaim,
                                                     daysAgo(60), daysAgo(5));

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(draft.getId())).isTrue();
    }

    @Test
    void shouldDeleteLegalRepresentativeResponseDraftNotUpdatedForLongerThanDiscardDays() {
        // Given
        DraftCaseDataEntity draft = saveLegalRepresentativeDraft(1000000000000003L, daysAgo(40), daysAgo(31));

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(draft.getId())).isFalse();
    }

    @Test
    void shouldKeepLegalRepresentativeResponseDraftUpdatedWithinDiscardDaysEvenIfCreatedEarlier() {
        // Given
        DraftCaseDataEntity draft = saveLegalRepresentativeDraft(1000000000000004L, daysAgo(60), daysAgo(5));

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(draft.getId())).isTrue();
    }

    @Test
    void shouldNotDeleteDraftsForOtherEvents() {
        // Given
        DraftCaseDataEntity enforcementDraft = saveCitizenDraft(1000000000000005L, EventId.enforceTheOrder,
                                                                daysAgo(40), daysAgo(31));

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(enforcementDraft.getId())).isTrue();
    }

    @Test
    void shouldKeepResponseDraftThatIsSavedAgainAfterDiscardDays() {
        // Given
        long caseReference = 1000000000000006L;
        actingAsCitizen();
        draftCaseDataService.patchUnsubmittedCaseData(
            caseReference, EventId.respondPossessionClaim, "{\"answer\":\"first\"}");
        DraftCaseDataEntity draft = findDraft(caseReference);
        backdate(draft.getId(), daysAgo(60), daysAgo(31));
        draftCaseDataService.patchUnsubmittedCaseData(
            caseReference, EventId.respondPossessionClaim, "{\"answer\":\"second\"}");
        entityManager.flush();
        entityManager.clear();

        // When
        underTest.deleteRespondPossessionClaimBatch(DISCARD_AFTER_DAYS);

        // Then
        assertThat(draftCaseDataRepository.existsById(draft.getId())).isTrue();
    }

    private void actingAsCitizen() {
        doReturn(UserInfo.builder()
            .uid(UUID.randomUUID().toString())
            .roles(List.of(UserRole.CITIZEN.getRole()))
            .build()).when(securityContextService).getCurrentUserDetails();
    }

    private DraftCaseDataEntity findDraft(long caseReference) {
        return draftCaseDataRepository.findAll().stream()
            .filter(draft -> draft.getCaseReference() == caseReference)
            .findFirst()
            .orElseThrow();
    }

    private DraftCaseDataEntity saveLegalRepresentativeDraft(long caseReference,
                                                             Instant createdAt, Instant lastModifiedAt) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(caseReference);
        draft.setCaseData("{}");
        draft.setEventId(EventId.respondPossessionClaim);
        draft.setIdamUserId(UUID.randomUUID().toString());
        draft.setOrganisationId("ORG" + caseReference);
        draft.setPartyId(UUID.randomUUID());
        return saveWithTimestamps(draft, createdAt, lastModifiedAt);
    }

    private DraftCaseDataEntity saveCitizenDraft(long caseReference, EventId eventId,
                                                 Instant createdAt, Instant lastModifiedAt) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(caseReference);
        draft.setCaseData("{}");
        draft.setEventId(eventId);
        draft.setIdamUserId(UUID.randomUUID().toString());
        return saveWithTimestamps(draft, createdAt, lastModifiedAt);
    }

    // Hibernate stamps both columns on save, so they are back-dated afterwards in SQL.
    private DraftCaseDataEntity saveWithTimestamps(DraftCaseDataEntity draft,
                                                   Instant createdAt, Instant lastModifiedAt) {
        DraftCaseDataEntity saved = draftCaseDataRepository.saveAndFlush(draft);
        backdate(saved.getId(), createdAt, lastModifiedAt);
        return saved;
    }

    private void backdate(int draftId, Instant createdAt, Instant lastModifiedAt) {
        entityManager.flush();
        entityManager.createNativeQuery(
                "UPDATE draft.draft_case_data SET created_at = :createdAt, last_modified_at = :lastModifiedAt "
                    + "WHERE id = :id")
            .setParameter("createdAt", createdAt)
            .setParameter("lastModifiedAt", lastModifiedAt)
            .setParameter("id", draftId)
            .executeUpdate();
        entityManager.clear();
    }

    private static Instant daysAgo(int days) {
        return Instant.now().minus(days, ChronoUnit.DAYS);
    }
}
