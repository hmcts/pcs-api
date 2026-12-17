package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@Transactional
class DraftCaseDataRepositoryIT extends AbstractPostgresContainerIT {

    private static final EventId EVENT_ID = EventId.respondPossessionClaim;
    private static final String USER_ID = "user-1";
    private static final long CASE_REFERENCE = 1000000000000101L;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Test
    void shouldFindAndCountUserKeyedDraftWithNoOrganisation() {
        saveDraft(null, null);

        assertThat(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, EVENT_ID, USER_ID)).isPresent();
        assertThat(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, EVENT_ID, USER_ID)).isTrue();
    }

    @Test
    void shouldNotFindOrCountADraftOwnedByAnOrganisationByItsCreator() {
        saveDraft("ORG-Y", null);

        assertThat(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, EVENT_ID, USER_ID)).isEmpty();
        assertThat(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                CASE_REFERENCE, EVENT_ID, USER_ID)).isFalse();
    }

    @Test
    void shouldNotDeleteADraftOwnedByAnOrganisationByItsCreator() {
        saveDraft("ORG-Y", null);
        saveDraft("ORG-Y", UUID.randomUUID());

        draftCaseDataRepository.deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, EVENT_ID, USER_ID);
        draftCaseDataRepository.deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNull(
            CASE_REFERENCE, EVENT_ID, USER_ID);

        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID)).hasSize(2);
    }

    @Test
    void shouldDeleteTheUsersOwnUserKeyedDraft() {
        DraftCaseDataEntity own = saveDraft(null, null);

        draftCaseDataRepository.deleteByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
            CASE_REFERENCE, EVENT_ID, USER_ID);

        assertThat(draftCaseDataRepository.existsById(own.getId())).isFalse();
    }

    @Test
    void shouldListDocumentsOfTheUsersOwnDraftAndOfTheirOrganisationOnly() {
        saveDraft(null, null);
        draftCaseDataRepository.saveAndFlush(draft("other-user", "ORG-X", null, "{\"owner\":\"org-x\"}"));
        draftCaseDataRepository.saveAndFlush(draft(USER_ID, "ORG-Y", UUID.randomUUID(), "{\"owner\":\"org-y\"}"));

        assertThat(draftCaseDataRepository.findCaseDataOwnedBy(CASE_REFERENCE, USER_ID, null))
            .singleElement().asString().contains("user");
        assertThat(draftCaseDataRepository.findCaseDataOwnedBy(CASE_REFERENCE, USER_ID, "ORG-X"))
            .hasSize(2);
        assertThat(draftCaseDataRepository.findCaseDataOwnedBy(CASE_REFERENCE, "other-user", null)).isEmpty();
    }

    private DraftCaseDataEntity saveDraft(String organisationId, UUID partyId) {
        return draftCaseDataRepository.saveAndFlush(draft(USER_ID, organisationId, partyId, "{\"owner\":\"user\"}"));
    }

    private DraftCaseDataEntity draft(String userId, String organisationId, UUID partyId, String caseData) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(CASE_REFERENCE);
        draft.setCaseData(caseData);
        draft.setEventId(EVENT_ID);
        draft.setIdamUserId(userId);
        draft.setOrganisationId(organisationId);
        draft.setPartyId(partyId);
        return draft;
    }
}
