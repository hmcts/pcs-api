package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;

@ExtendWith(MockitoExtension.class)
class CitizenMakePossessionClaimTest extends BaseEventTest {

    private final PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();

    @Mock
    private CitizenPossessionClaimCaseService caseService;
    @Mock
    private CitizenMakePossessionClaimDraftSavePage draftSavePage;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new CitizenMakePossessionClaim(caseService, draftSavePage));
    }

    @Test
    void shouldBeAHiddenCreatorEventForDraftClaims() {
        assertConfiguredAsNeverShow();
        assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
        assertGrants(UserRole.CREATOR, Permission.CRU);
        assertThat(configuredEvent.getName()).hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldRefuseToStartWhenFlagIsOff() {
        refuseAccess(SERVICE_NOT_AVAILABLE);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).containsExactly(SERVICE_NOT_AVAILABLE);
        verify(caseService, never()).loadOrInitialiseDraft(any());
    }

    @Test
    void shouldRefuseToStartForSomeoneOtherThanTheClaimCreator() {
        refuseAccess(CASE_ACCESS_DENIED);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).containsExactly(CASE_ACCESS_DENIED);
        verify(caseService, never()).loadOrInitialiseDraft(any());
    }

    @Test
    void shouldStartWithTheSavedDraft() {
        allowAccess();
        CitizenPossessionClaim draft = CitizenPossessionClaim.builder().build();
        when(caseService.loadOrInitialiseDraft(pcsCaseEntity)).thenReturn(draft);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callAboutToStart();

        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData().getCitizenPossessionClaim()).isSameAs(draft);
    }

    @Test
    void shouldRefuseToSubmitForSomeoneOtherThanTheClaimCreator() {
        refuseAccess(CASE_ACCESS_DENIED);

        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        assertThat(response.getErrors()).containsExactly(CASE_ACCESS_DENIED);
    }

    @Test
    void shouldRefuseToSubmitTheClaimCreatorsClaimWhileSubmittingIsNotAvailable() {
        allowAccess();

        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        assertThat(response.getErrors()).containsExactly(SERVICE_NOT_AVAILABLE);
        assertThat(response.getState()).isNull();
    }

    private void allowAccess() {
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE))
            .thenReturn(new ClaimCreatorAccess(pcsCaseEntity, null));
    }

    private void refuseAccess(String error) {
        when(caseService.accessAsClaimCreator(TEST_CASE_REFERENCE)).thenReturn(ClaimCreatorAccess.refused(error));
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> callAboutToStart() {
        return configuredEvent.getAboutToStartCallback().handle(
            CaseDetails.<PCSCase, State>builder().id(TEST_CASE_REFERENCE).data(PCSCase.builder().build()).build());
    }

}
