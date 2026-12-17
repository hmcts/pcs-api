package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@Transactional
class DraftCaseDataRepositoryIT extends AbstractPostgresContainerIT {

    private static final EventId EVENT_ID = EventId.respondPossessionClaim;
    private static final String USER_ID = "user-1";

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Test
    void shouldFindUserKeyedDraftWithNoOrganisation() {
        long caseReference = 1000000000000101L;
        saveDraft(caseReference, null);

        assertThat(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                caseReference, EVENT_ID, USER_ID)).isPresent();
        assertThat(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                caseReference, EVENT_ID, USER_ID)).isTrue();
    }

    @Test
    void shouldNotFindUserKeyedDraftOwnedByAnOrganisation() {
        long caseReference = 1000000000000102L;
        saveDraft(caseReference, "ORG-Y");

        assertThat(draftCaseDataRepository
            .findByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                caseReference, EVENT_ID, USER_ID)).isEmpty();
        assertThat(draftCaseDataRepository
            .existsByCaseReferenceAndEventIdAndIdamUserIdAndOrganisationIdIsNullAndPartyIdIsNull(
                caseReference, EVENT_ID, USER_ID)).isFalse();
    }

    private void saveDraft(long caseReference, String organisationId) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(caseReference);
        draft.setCaseData("{}");
        draft.setEventId(EVENT_ID);
        draft.setIdamUserId(USER_ID);
        draft.setOrganisationId(organisationId);
        draftCaseDataRepository.saveAndFlush(draft);
    }
}
