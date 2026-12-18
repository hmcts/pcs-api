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
class DraftCaseDataRepositoryLockIT extends AbstractPostgresContainerIT {

    private static final long CASE_REFERENCE = 1000000000000010L;
    private static final String USER_ID = "user-1";

    @Autowired
    private DraftCaseDataRepository underTest;

    @Test
    void shouldLockARowOnlyTheUserOwns() {
        save(null);

        assertThat(underTest.lockByUser(CASE_REFERENCE, EventId.resumePossessionClaim, USER_ID)).isPresent();
    }

    @Test
    void shouldNotLockARowAnOrganisationOwns() {
        save("ORG1");

        assertThat(underTest.lockByUser(CASE_REFERENCE, EventId.resumePossessionClaim, USER_ID)).isEmpty();
        assertThat(underTest.lockByOrganisation(CASE_REFERENCE, EventId.resumePossessionClaim, "ORG1")).isPresent();
    }

    private void save(String organisationId) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(CASE_REFERENCE);
        draft.setEventId(EventId.resumePossessionClaim);
        draft.setIdamUserId(USER_ID);
        draft.setOrganisationId(organisationId);
        draft.setCaseData("{}");
        underTest.saveAndFlush(draft);
    }
}
