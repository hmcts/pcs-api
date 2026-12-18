package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejectionException;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalUser;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewPaperClaimTest extends BaseEventTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final ExternalUser USER = new ExternalUser("user-1", List.of("hearing-centre-admin"), "token");

    @Mock
    private PaperClaimReviewService reviewService;

    private ReviewPaperClaim underTest;

    @BeforeEach
    void setUp() {
        underTest = new ReviewPaperClaim(reviewService);
        setEventUnderTest(underTest);
    }

    @Test
    void shouldBeAnExternalEventOnPaperDraftsOnly() {
        assertThat(ReviewPaperClaim.REVIEW_PAPER_CLAIM.id()).isEqualTo("ext:reviewPaperClaim");
        assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
        assertThat(configuredEvent.getShowCondition()).isEqualTo(ShowConditions.PAPER_CLAIM);
        assertThat(configuredEvent.getName()).isEqualTo("Review paper claim").hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldBeGrantedToTheCreatorOfTheCaseOnly() {
        assertGrants(UserRole.CREATOR, Set.of(Permission.C, Permission.R, Permission.U));
        assertThat(configuredEvent.getGrants().keySet()).containsExactly(UserRole.CREATOR);
    }

    @Test
    void shouldStartWithWhatTheReviewServiceBuilds() {
        // Given
        PaperClaimReviewStart start = mock(PaperClaimReviewStart.class);
        when(reviewService.start(CASE_REFERENCE)).thenReturn(start);

        // When
        ExternalStartResponse<PaperClaimReviewStart> response = underTest.start(
            new ExternalStartRequest(CASE_REFERENCE, USER));

        // Then
        assertThat(response).isEqualTo(ExternalStartResponse.started(start));
    }

    @Test
    void shouldRefuseToStartWhenTheReviewServiceRefuses() {
        // Given
        when(reviewService.start(CASE_REFERENCE)).thenThrow(ExternalRejection.because("Nope"));

        // When / Then
        assertThatThrownBy(() -> underTest.start(new ExternalStartRequest(CASE_REFERENCE, USER)))
            .isInstanceOf(ExternalRejectionException.class);
    }

    @Test
    void shouldMoveTheCaseToPendingCaseIssuedOnceTheClaimIsSaved() {
        // Given
        PaperClaimReviewRequest request = mock(PaperClaimReviewRequest.class);
        when(reviewService.submit(CASE_REFERENCE, request)).thenReturn(List.of());

        // When
        ExternalSubmitResponse<State> response = underTest.submit(
            new ExternalSubmitRequest<>(CASE_REFERENCE, request, USER, null));

        // Then
        assertThat(response).isInstanceOfSatisfying(ExternalSubmitResponse.Accepted.class,
            accepted -> assertThat(accepted.state()).isEqualTo(State.PENDING_CASE_ISSUED));
    }

    @Test
    void shouldRejectWithEveryReasonTheReviewServiceGives() {
        // Given
        PaperClaimReviewRequest request = mock(PaperClaimReviewRequest.class);
        when(reviewService.submit(CASE_REFERENCE, request)).thenReturn(List.of("Enter the claimant's name.", "Two."));

        // When
        ExternalSubmitResponse<State> response = underTest.submit(
            new ExternalSubmitRequest<>(CASE_REFERENCE, request, USER, null));

        // Then
        assertThat(((ExternalRejection<?>) response).errors()).containsExactly("Enter the claimant's name.", "Two.");
    }
}
