package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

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
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanDailyRent;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanParties;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanProperty;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanRent;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.exception.ScanStillBeingReadException;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewScanExtractionTest extends BaseEventTest {

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private ScanPrefillService scanPrefillService;
    @Mock
    private ScanReviewService scanReviewService;
    @Mock
    private ReviewScanProperty reviewScanProperty;
    @Mock
    private ReviewScanParties reviewScanParties;
    @Mock
    private ReviewScanRent reviewScanRent;
    @Mock
    private ReviewScanDailyRent reviewScanDailyRent;

    @BeforeEach
    void setUp() {
        setEventUnderTest(new ReviewScanExtraction(paperScanService, scanPrefillService, scanReviewService,
                                                   reviewScanProperty, reviewScanParties, reviewScanRent,
                                                   reviewScanDailyRent));
    }

    @Test
    void shouldBeAvailableWhileAwaitingScanReviewAndWhenExtractionNeverFinished() {
        assertConfiguredForStates(State.AWAITING_SCAN_EXTRACTION, State.AWAITING_SCAN_REVIEW);
        assertThat(configuredEvent.getId()).isEqualTo("reviewScanExtraction");
    }

    @Test
    void shouldHaveANameThatCcdWillAccept() {
        assertThat(configuredEvent.getName()).isEqualTo("Review scan extraction").hasSizeLessThanOrEqualTo(30);
    }

    @Test
    void shouldLetCaseworkersReviewTheScan() {
        assertGrants(UserRole.HEARING_CENTRE_ADMIN, Set.of(Permission.C, Permission.R, Permission.U));
        assertGrants(UserRole.HEARING_CENTRE_TEAM_LEADER, Set.of(Permission.C, Permission.R, Permission.U));
    }

    @Test
    void shouldPrefillThePagesFromTheExtractedValuesOnStart() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        PaperScanSnapshot scan = snapshot();
        when(paperScanService.findSnapshot(TEST_CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        PCSCase result = callStartHandler(caseData);

        // Then
        assertThat(result).isSameAs(caseData);
        assertThat(result.getClaimantType().getListItems()).extracting(item -> item.getCode())
            .containsExactly("PRIVATE_LANDLORD", "PROVIDER_OF_SOCIAL_HOUSING", "COMMUNITY_LANDLORD",
                             "MORTGAGE_LENDER", "OTHER");
        verify(scanPrefillService).prefill(caseData, scan);
    }

    @Test
    void shouldNotOpenWhileTheScanIsStillBeingRead() {
        // Given
        when(paperScanService.findSnapshot(TEST_CASE_REFERENCE)).thenReturn(Optional.of(
            new PaperScanSnapshot(PaperScanStatus.EXTRACTION_SUBMITTED, "url", null, UUID.randomUUID(), "url",
                                  "binaryUrl", "scan.pdf", "statementsOfCase", List.of(), null)));

        // When / Then
        assertThatThrownBy(() -> callStartHandler(PCSCase.builder().build()))
            .isInstanceOf(ScanStillBeingReadException.class)
            .hasMessage("The scan is still being read. Try again in a minute.");
        verifyNoInteractions(scanPrefillService);
    }

    @Test
    void shouldOpenWhenTheExtractionFailed() {
        // Given
        PaperScanSnapshot failed = new PaperScanSnapshot(PaperScanStatus.FAILED, "url", "reason", UUID.randomUUID(),
            "url", "binaryUrl", "scan.pdf", "statementsOfCase", List.of(), null);
        when(paperScanService.findSnapshot(TEST_CASE_REFERENCE)).thenReturn(Optional.of(failed));
        PCSCase caseData = PCSCase.builder().build();

        // When
        callStartHandler(caseData);

        // Then
        verify(scanPrefillService).prefill(caseData, failed);
    }

    @Test
    void shouldOfferOnlyTheClaimantTypesForThePrefilledCountry() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(paperScanService.findSnapshot(TEST_CASE_REFERENCE)).thenReturn(Optional.of(snapshot()));
        doAnswer(call -> {
            ((PCSCase) call.getArgument(0)).setLegislativeCountry(LegislativeCountry.WALES);
            return null;
        }).when(scanPrefillService).prefill(any(), any());

        // When
        PCSCase result = callStartHandler(caseData);

        // Then
        assertThat(result.getClaimantType().getListItems()).extracting(item -> item.getCode())
            .containsExactly("PRIVATE_LANDLORD", "COMMUNITY_LANDLORD", "MORTGAGE_LENDER", "OTHER");
    }

    @Test
    void shouldStartWithEmptyPagesWhenThereIsNoScanRecord() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(paperScanService.findSnapshot(TEST_CASE_REFERENCE)).thenReturn(Optional.empty());

        // When
        callStartHandler(caseData);

        // Then
        verifyNoInteractions(scanPrefillService);
    }

    @Test
    void shouldRefuseTheSubmitWhenTheClaimWasAlreadyReviewed() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(scanReviewService.applyReviewedClaim(TEST_CASE_REFERENCE, caseData)).thenReturn(false);

        // When
        SubmitResponse<State> response = callSubmitHandler(caseData);

        // Then
        assertThat(response.getErrors()).containsExactly("This claim has already been reviewed");
        assertThat(response.getState()).isNull();
    }

    @Test
    void shouldSaveTheReviewedClaimAndMoveToPendingCaseIssued() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(scanReviewService.applyReviewedClaim(TEST_CASE_REFERENCE, caseData)).thenReturn(true);

        // When
        SubmitResponse<State> response = callSubmitHandler(caseData);

        // Then
        verify(scanReviewService).applyReviewedClaim(TEST_CASE_REFERENCE, caseData);
        assertThat(response.getState()).isEqualTo(State.PENDING_CASE_ISSUED);
    }

    private static PaperScanSnapshot snapshot() {
        return new PaperScanSnapshot(PaperScanStatus.EXTRACTED, null, null, UUID.randomUUID(), "url", "binaryUrl",
                                     "scan.pdf",
                                     "statementsOfCase", List.of(), null);
    }
}
