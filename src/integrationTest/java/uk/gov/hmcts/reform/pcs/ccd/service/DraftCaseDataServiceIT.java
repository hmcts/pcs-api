package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Not transactional: adoption runs in its own transaction, so the rows must be committed to be seen. */
@PcsCcdEventTest
class DraftCaseDataServiceIT extends AbstractPostgresContainerIT {

    private static final EventId EVENT_ID = EventId.resumePossessionClaim;
    private static final String USER_ID = "user-1";
    private static final String ORG_X = "ORG-X";
    private static final String ORG_Y = "ORG-Y";
    private static final long CASE_REFERENCE = 1000000000000201L;

    @Autowired
    private DraftCaseDataService underTest;

    @MockitoSpyBean
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private SecurityContextService securityContextService;

    @Autowired
    private OrganisationService organisationService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanUp() {
        transactionTemplate.executeWithoutResult(status ->
            draftCaseDataRepository.deleteByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID));
    }

    @Test
    void shouldNotLetAUserWithNoOrganisationSeeCountOrDeleteAnotherOrganisationsDraft() {
        saveDraft(ORG_Y);
        actingAs(null, false);

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isEmpty();
        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isFalse();
        assertThat(underTest.getOwnDraftDocumentUrls(CASE_REFERENCE)).isEmpty();
        underTest.deleteUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID);

        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .singleElement().extracting(DraftCaseDataEntity::getOrganisationId).isEqualTo(ORG_Y);
    }

    @Test
    void shouldNotAdoptAnotherOrganisationsDraftIntoTheCallersOrganisation() {
        saveDraft(ORG_Y);
        actingAs(ORG_X, false);

        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isEmpty();
        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isFalse();

        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .singleElement().extracting(DraftCaseDataEntity::getOrganisationId).isEqualTo(ORG_Y);
    }

    @Test
    void shouldAdoptAnOrganisationLessLegacyDraftForAnOrganisationUser() {
        saveDraft(null);
        Instant backdated = Instant.now().minus(30, ChronoUnit.DAYS);
        jdbc.update("UPDATE draft.draft_case_data SET last_modified_at = ? WHERE case_reference = ?",
                    Timestamp.from(backdated), CASE_REFERENCE);
        actingAs(ORG_X, false);

        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isTrue();
        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isPresent();

        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .singleElement().satisfies(draft -> {
                assertThat(draft.getOrganisationId()).isEqualTo(ORG_X);
                assertThat(draft.getLastModifiedAt()).isAfter(backdated.plus(1, ChronoUnit.DAYS));
            });
    }

    @Test
    void shouldStillServeACitizensOwnDraft() {
        saveDraft(null);
        actingAs(null, true);

        assertThat(underTest.hasUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isTrue();
        assertThat(underTest.getUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID)).isPresent();
        assertThat(underTest.getOwnDraftDocumentUrls(CASE_REFERENCE)).isEmpty();

        underTest.deleteUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID);

        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID)).isEmpty();
    }

    @Test
    void shouldReturnTheOrganisationsDraftWhenAColleagueCreatesItDuringAdoption() {
        saveDraft(null);
        DraftCaseDataEntity colleagueDraft = draftCaseDataRepository.saveAndFlush(
            draft("colleague", ORG_X, "{\"owner\":\"colleague\"}"));
        actingAs(ORG_X, false);
        doReturn(Optional.empty(), Optional.of(colleagueDraft)).when(draftCaseDataRepository)
            .findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(anyLong(), any(), eq(ORG_X));

        Optional<?> found = underTest.getUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID);

        assertThat(found).isPresent();
        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .extracting(DraftCaseDataEntity::getIdamUserId, DraftCaseDataEntity::getOrganisationId)
            .containsExactlyInAnyOrder(tuple("colleague", ORG_X), tuple(USER_ID, null));
    }

    @Test
    void shouldPatchAnAdoptedLegacyDraftOnTheFirstAttempt() {
        saveDraft(null);
        actingAs(ORG_X, false);
        clearInvocations(draftCaseDataRepository);

        underTest.patchUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID, "{\"added\":\"answer\"}");

        verify(draftCaseDataRepository, times(1)).save(any());
        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .singleElement()
            .satisfies(draft -> {
                assertThat(draft.getOrganisationId()).isEqualTo(ORG_X);
                assertThat(draft.getCaseData()).contains("owner").contains("added");
            });
    }

    @Test
    void shouldPatchAnAdoptedLegacyDraftInsideAnOuterTransaction() {
        saveDraft(null);
        actingAs(ORG_X, false);
        clearInvocations(draftCaseDataRepository);

        transactionTemplate.executeWithoutResult(status ->
            underTest.patchUnsubmittedCaseData(CASE_REFERENCE, EVENT_ID, "{\"added\":\"answer\"}"));

        verify(draftCaseDataRepository, times(1)).save(any());
        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT_ID))
            .singleElement()
            .satisfies(draft -> assertThat(draft.getCaseData()).contains("owner").contains("added"));
    }

    private void actingAs(String organisationId, boolean citizen) {
        doReturn(UserInfo.builder()
            .uid(USER_ID)
            .roles(citizen ? List.of(UserRole.CITIZEN.getRole()) : List.of())
            .build()).when(securityContextService).getCurrentUserDetails();
        doReturn(USER_ID).when(securityContextService).toUserId(USER_ID);
        doReturn(USER_ID).when(securityContextService).getCurrentUserId();
        doReturn(organisationId).when(organisationService).requireOrganisationIdForCurrentUser();
        doReturn(organisationId).when(organisationService).getOrganisationIdForCurrentUser();
    }

    private void saveDraft(String organisationId) {
        draftCaseDataRepository.saveAndFlush(draft(USER_ID, organisationId, "{\"owner\":\"user\"}"));
    }

    private DraftCaseDataEntity draft(String userId, String organisationId, String caseData) {
        DraftCaseDataEntity draft = new DraftCaseDataEntity();
        draft.setCaseReference(CASE_REFERENCE);
        draft.setCaseData(caseData);
        draft.setEventId(EVENT_ID);
        draft.setIdamUserId(userId);
        draft.setOrganisationId(organisationId);
        return draft;
    }
}
