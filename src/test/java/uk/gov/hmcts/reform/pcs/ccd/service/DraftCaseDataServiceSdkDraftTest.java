package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A draft the task list wrote, with the primary mapper, is read back as the case view and the pages read drafts.
 */
@ExtendWith(MockitoExtension.class)
class DraftCaseDataServiceSdkDraftTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final String USER_ID = "user-1";

    @Mock
    private DraftCaseDataRepository draftCaseDataRepository;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private SecurityContextService securityContextService;

    @Test
    void shouldReadADraftTheSdkWrote() throws Exception {
        // Given
        JacksonConfiguration configuration = new JacksonConfiguration();
        String sdkDraft = configuration.getMapper().writeValueAsString(PCSCase.builder()
            .noticeServed(YesOrNo.YES).claimDueToRentArrears(YesOrNo.NO).build())
            .replace("}", ",\"savedPageIds\":[\"noticeDetails\"]}");
        DraftCaseDataEntity entity = new DraftCaseDataEntity();
        entity.setCaseData(sdkDraft);
        entity.setVersion(1L);
        when(securityContextService.isCitizen()).thenReturn(true);
        when(securityContextService.getCurrentUserDetails()).thenReturn(UserInfo.builder().uid(USER_ID).build());
        when(securityContextService.toUserId(USER_ID)).thenReturn(USER_ID);
        when(draftCaseDataRepository.findByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(
            CASE_REFERENCE, EventId.resumePossessionClaim, USER_ID)).thenReturn(Optional.of(entity));
        DraftCaseDataService underTest = new DraftCaseDataService(
            draftCaseDataRepository, organisationService, configuration.draftCaseDataObjectMapper(),
            new DraftCaseJsonMerger(configuration.draftCaseDataObjectMapper()), securityContextService,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));

        // When
        PCSCase draft = underTest.getUnsubmittedCaseData(CASE_REFERENCE, EventId.resumePossessionClaim).orElseThrow();

        // Then
        assertThat(draft.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(draft.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
    }
}
