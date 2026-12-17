package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.ClaimDraftStore;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;

@ExtendWith(MockitoExtension.class)
class StartPossessionClaimAgainTest extends BaseEventTest {

    @Mock
    private ClaimDraftStore claimDraftStore;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new StartPossessionClaimAgain(claimDraftStore));
    }

    @Test
    void shouldBeConfiguredForTheStatesOfTheClaimEvent() {
        assertConfiguredForStates(EventStates.resumePossessionClaim());
    }

    @Test
    void shouldNotBeOfferedInTheNextStepDropDown() {
        assertConfiguredAsNeverShow();
    }

    @Test
    void shouldBeAvailableToLegalRepresentativesOnly() {
        assertThat(configuredEvent.getGrants().asMap().keySet())
            .containsExactlyInAnyOrder(UserRole.PCS_SOLICITOR, UserRole.GA_CLAIMANT_SOLICITOR);
    }

    @Test
    void shouldHaveANameWithinTheLimit() {
        assertThat(configuredEvent.getName()).hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldEmptyTheDraftWhenTheUserConfirms() {
        // When
        SubmitResponse<State> response = callSubmitHandler(answer(YesOrNo.YES));

        // Then
        verify(claimDraftStore).reset(TEST_CASE_REFERENCE, resumePossessionClaim.name());
        assertThat(response.getState()).isNull();
        assertThat(response.getErrors()).isNullOrEmpty();
    }

    @Test
    void shouldKeepTheDraftWhenTheUserDeclines() {
        // When
        SubmitResponse<State> response = callSubmitHandler(answer(YesOrNo.NO));

        // Then
        verifyNoInteractions(claimDraftStore);
        assertThat(response.getState()).isNull();
    }

    @Test
    void shouldKeepTheDraftWhenThereIsNoAnswer() {
        // When
        callSubmitHandler(PCSCase.builder().build());

        // Then
        verifyNoInteractions(claimDraftStore);
    }

    private static PCSCase answer(YesOrNo answer) {
        return PCSCase.builder()
            .claimDraftDetails(ClaimDraftDetails.builder().startClaimAgain(answer).build())
            .build();
    }
}
