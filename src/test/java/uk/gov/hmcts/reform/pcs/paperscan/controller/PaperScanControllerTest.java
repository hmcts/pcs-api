package uk.gov.hmcts.reform.pcs.paperscan.controller;

import feign.FeignException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterDocumentFetcher;
import uk.gov.hmcts.reform.pcs.exception.PaperScanConflictException;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.controller.PaperScanController.DocumentReference;
import uk.gov.hmcts.reform.pcs.paperscan.controller.PaperScanController.Errors;
import uk.gov.hmcts.reform.pcs.paperscan.controller.PaperScanController.NewScan;
import uk.gov.hmcts.reform.pcs.paperscan.controller.PaperScanController.ScanCreated;
import uk.gov.hmcts.reform.pcs.paperscan.controller.PaperScanController.ScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess.DocumentLinks;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_URL;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.USER_ID;

@ExtendWith(MockitoExtension.class)
class PaperScanControllerTest {

    private static final String AUTH = "Bearer token";
    private static final String S2S = "s2s";

    @Mock
    private UserRoleService userRoleService;
    @Mock
    private PaperScanService paperScanService;
    @Mock
    private PaperClaimReviewService reviewService;
    @Mock
    private ScanDocumentAccess documentAccess;
    @Mock
    private LetterDocumentFetcher documentFetcher;

    private PaperScanController underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperScanController(userRoleService, paperScanService, reviewService, documentAccess,
                                            documentFetcher);
    }

    @Test
    void shouldStoreTheUploadedScanForTheCaseworker() {
        // Given
        signedInAs("hearing-centre-admin");
        when(documentAccess.verifiedLinks("http://sent/documents/" + DOCUMENT_ID, "http://sent/documents/" + DOCUMENT_ID + "/binary"))
            .thenReturn(Optional.of(new DocumentLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")));
        when(paperScanService.create(USER_ID, DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash"))
            .thenReturn(SCAN_ID);

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(new DocumentReference(
            "http://sent/documents/" + DOCUMENT_ID, "http://sent/documents/" + DOCUMENT_ID + "/binary", "claim.pdf",
            "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isEqualTo(new ScanCreated(SCAN_ID.toString()));
    }

    @Test
    void shouldAnswerWithTheExistingScanWhenTheSameCaseworkerRegistersTheSameDocumentAgain() {
        // Given
        signedInAs("hearing-centre-admin");
        when(documentAccess.verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary"))
            .thenReturn(Optional.of(new DocumentLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")));
        when(paperScanService.findForDocument(DOCUMENT_ID))
            .thenReturn(Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build()));

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(
            new DocumentReference(DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new ScanCreated(SCAN_ID.toString()));
        verify(paperScanService, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void shouldRefuseADocumentAnotherCaseworkerHasAlreadyRegistered() {
        // Given
        signedInAs("hearing-centre-admin");
        when(documentAccess.verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary"))
            .thenReturn(Optional.of(new DocumentLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")));
        when(paperScanService.findForDocument(DOCUMENT_ID)).thenReturn(Optional.of(
            PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).createdBy("someone-else").build()));

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(
            new DocumentReference(DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(paperScanService, never()).create(any(), any(), any(), any(), any());
    }

    @Test
    void shouldAnswerWithTheWinningScanWhenTwoRegistrationsOfTheDocumentRace() {
        // Given
        signedInAs("hearing-centre-admin");
        when(documentAccess.verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary"))
            .thenReturn(Optional.of(new DocumentLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")));
        when(paperScanService.findForDocument(DOCUMENT_ID)).thenReturn(Optional.empty())
            .thenReturn(Optional.of(PaperScanFixtures.snapshot(PaperScanStatus.AWAITING_EXTRACTION).build()));
        when(paperScanService.create(USER_ID, DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash"))
            .thenThrow(new DataIntegrityViolationException("idx_paper_scan_document_id"));

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(
            new DocumentReference(DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new ScanCreated(SCAN_ID.toString()));
    }

    @Test
    void shouldRefuseAnUploadWithNoDocument() {
        // Given
        signedInAs("hearing-centre-admin");

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(null));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isInstanceOf(Errors.class);
        verifyNoInteractions(paperScanService);
    }

    @Test
    void shouldRefuseAnUploadOfADocumentTheCaseworkerCannotRead() {
        // Given
        signedInAs("hearing-centre-admin");
        when(documentAccess.verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).thenReturn(Optional.empty());

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(
            new DocumentReference(DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo(new Errors(List.of("Upload the scanned claim again.")));
        verifyNoInteractions(paperScanService);
    }

    @Test
    void shouldAnswerBadRequestWhenTheBodyCannotBeRead() {
        assertThat(underTest.handleUnreadableBody().getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(underTest.handleUnreadableBody().getBody().errors())
            .containsExactly("The request could not be read.");
    }

    @Test
    void shouldAnswerBadRequestWhenTheAnswersAreMissing() {
        // Given
        signedInAs("hearing-centre-admin");
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build();
        owned(scan);
        when(reviewService.saveAnswers(scan, null)).thenReturn(List.of("Enter the claim details."));

        // When
        ResponseEntity<?> response = underTest.saveAnswers(AUTH, S2S, SCAN_ID, null);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo(new Errors(List.of("Enter the claim details.")));
    }

    @Test
    void shouldRefuseAnUploadWhoseDocumentCdamDoesNotShowTheCaseworker() {
        // Given
        signedInAs("hearing-centre-admin");

        // When
        ResponseEntity<?> response = underTest.create(AUTH, S2S, new NewScan(
            new DocumentReference("http://example/not-a-document", "http://example/binary", "claim.pdf", "hash")));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(paperScanService);
    }

    @Test
    void shouldAnswerNotFoundWhenCdamHasExpiredTheScan() {
        // Given
        signedInAs("hearing-centre-admin");
        owned(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build());
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenThrow(mock(FeignException.NotFound.class));

        // When / Then
        assertThat(underTest.document(AUTH, S2S, SCAN_ID).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldRefuseUsersWhoAreNotHearingCentreCaseworkers() {
        // Given
        signedInAs("citizen");

        // When / Then
        assertThat(underTest.create(AUTH, S2S, new NewScan(null)).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(underTest.status(AUTH, S2S, SCAN_ID).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(underTest.review(AUTH, S2S, SCAN_ID).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(underTest.document(AUTH, S2S, SCAN_ID).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(underTest.saveAnswers(AUTH, S2S, SCAN_ID, mock(PaperClaimReviewRequest.class)).getStatusCode())
            .isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(paperScanService);
    }

    @Test
    void shouldReportWhereTheScanIsUpTo() {
        // Given
        signedInAs("hearing-centre-team-leader");
        owned(PaperScanFixtures.snapshot(PaperScanStatus.CASE_CREATED).caseReference(1234L).build());

        // When
        ResponseEntity<?> response = underTest.status(AUTH, S2S, SCAN_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(new ScanStatus(SCAN_ID.toString(), "CASE_CREATED", null, "1234"));
    }

    @Test
    void shouldNotFindAScanSomeoneElseUploaded() {
        // Given
        signedInAs("hearing-centre-admin");
        when(paperScanService.findOwnedBy(SCAN_ID, USER_ID)).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.status(AUTH, S2S, SCAN_ID)).isInstanceOf(ScanNotFoundException.class);
        assertThat(underTest.handleNotFound().getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldGiveTheReviewOfTheScan() {
        // Given
        signedInAs("hearing-centre-admin");
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build();
        owned(scan);
        PaperClaimReviewStart start = mock(PaperClaimReviewStart.class);
        when(reviewService.review(scan)).thenReturn(start);

        // When / Then
        assertThat(underTest.review(AUTH, S2S, SCAN_ID).getBody()).isSameAs(start);
    }

    @Test
    void shouldAnswerWithTheConflictsTheReviewServiceRaises() {
        // When
        ResponseEntity<Errors> response = underTest.handleConflict(
            new PaperScanConflictException("The scan is still being read. Try again in a minute."));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().errors()).containsExactly("The scan is still being read. Try again in a minute.");
    }

    @Test
    void shouldStreamTheScanAsAnInlinePdf() {
        // Given
        signedInAs("hearing-centre-admin");
        owned(PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build());
        byte[] pdf = {'%', 'P', 'D', 'F'};
        when(documentFetcher.fetchBytes(DOCUMENT_ID)).thenReturn(pdf);

        // When
        ResponseEntity<?> response = underTest.document(AUTH, S2S, SCAN_ID);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PDF);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).isEqualTo("inline");
        assertThat(response.getBody()).isEqualTo(pdf);
    }

    @Test
    void shouldAnswerOkWithAnEmptyObjectWhenTheAnswersAreSaved() {
        // Given
        signedInAs("hearing-centre-admin");
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build();
        owned(scan);
        PaperClaimReviewRequest request = mock(PaperClaimReviewRequest.class);
        when(reviewService.saveAnswers(scan, request)).thenReturn(List.of());

        // When
        ResponseEntity<?> response = underTest.saveAnswers(AUTH, S2S, SCAN_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(Map.of());
    }

    @Test
    void shouldAnswerBadRequestWithTheReasonsWhenTheAnswersAreInvalid() {
        // Given
        signedInAs("hearing-centre-admin");
        PaperScanSnapshot scan = PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).build();
        owned(scan);
        PaperClaimReviewRequest request = mock(PaperClaimReviewRequest.class);
        when(reviewService.saveAnswers(scan, request)).thenReturn(List.of("Enter the claimant's name."));

        // When
        ResponseEntity<?> response = underTest.saveAnswers(AUTH, S2S, SCAN_ID, request);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo(new Errors(List.of("Enter the claimant's name.")));
    }

    private void signedInAs(String role) {
        when(userRoleService.getCurrentUserOrganisationalRoles()).thenReturn(new UserRoles(USER_ID, List.of(role)));
    }

    private void owned(PaperScanSnapshot scan) {
        when(paperScanService.findOwnedBy(SCAN_ID, USER_ID)).thenReturn(Optional.of(scan));
    }
}
