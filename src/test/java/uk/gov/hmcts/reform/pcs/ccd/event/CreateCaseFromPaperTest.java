package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.USER_ID;

@ExtendWith(MockitoExtension.class)
class CreateCaseFromPaperTest extends BaseEventTest {

    @Mock
    private PaperClaimReviewService reviewService;
    @Mock
    private SecurityContextService securityContextService;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new CreateCaseFromPaper(reviewService, securityContextService));
    }

    @Test
    void shouldCreateTheCaseInPendingCaseIssuedWithAnExtPrefixedId() {
        assertThat(configuredEvent.getId()).isEqualTo("ext:createCaseFromPaper");
        assertThat(configuredEvent.getPostState()).containsExactly(State.PENDING_CASE_ISSUED);
        assertThat(configuredEvent.getName()).isEqualTo("Create case from paper").hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldLetCaseworkersCreateTheCase() {
        assertGrants(UserRole.HEARING_CENTRE_ADMIN, Set.of(Permission.C, Permission.R, Permission.U));
        assertGrants(UserRole.HEARING_CENTRE_TEAM_LEADER, Set.of(Permission.C, Permission.R, Permission.U));
    }

    @Test
    void shouldCreateTheCaseFromTheScanForTheSignedInCaseworker() {
        // Given
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(reviewService.createCase(TEST_CASE_REFERENCE, SCAN_ID, USER_ID)).thenReturn(List.of());

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().paperScanId(SCAN_ID.toString()).build());

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
    }

    @Test
    void shouldRefuseWithTheReasonsTheCaseCouldNotBeCreated() {
        // Given
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(reviewService.createCase(TEST_CASE_REFERENCE, SCAN_ID, USER_ID))
            .thenReturn(List.of("A case has already been created from this scan"));

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().paperScanId(SCAN_ID.toString()).build());

        // Then
        assertThat(response.getErrors()).containsExactly("A case has already been created from this scan");
    }

    @Test
    void shouldRefuseAScanThatIsNotTheCaseworkers() {
        // Given
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(reviewService.createCase(TEST_CASE_REFERENCE, SCAN_ID, USER_ID))
            .thenThrow(new ScanNotFoundException(SCAN_ID));

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().paperScanId(SCAN_ID.toString()).build());

        // Then
        assertThat(response.getErrors()).containsExactly("The paper scan could not be found");
    }

    @Test
    void shouldLetAnUnexpectedFailureWhileCreatingTheCasePropagate() {
        // Given
        when(securityContextService.getCurrentUserId()).thenReturn(USER_ID);
        when(reviewService.createCase(TEST_CASE_REFERENCE, SCAN_ID, USER_ID))
            .thenThrow(new NumberFormatException("bad amount"));
        PCSCase caseData = PCSCase.builder().paperScanId(SCAN_ID.toString()).build();

        // When / Then
        assertThatThrownBy(() -> callSubmitHandler(caseData)).isInstanceOf(NumberFormatException.class);
    }

    @Test
    void shouldRefuseWhenNoScanIdIsGivenOrItIsNotAnId() {
        assertThat(callSubmitHandler(PCSCase.builder().build()).getErrors())
            .containsExactly("The paper scan could not be found");
        assertThat(callSubmitHandler(PCSCase.builder().paperScanId("nonsense").build()).getErrors())
            .containsExactly("The paper scan could not be found");
        verifyNoInteractions(reviewService);
    }
}
