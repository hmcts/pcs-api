package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanFieldEntity;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.Form;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanPage;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanRegion;
import uk.gov.hmcts.reform.pcs.paperscan.repository.PaperScanRepository;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService.AnswersOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.task.ScanExtractionScheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_URL;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.SCAN_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.USER_ID;

@ExtendWith(MockitoExtension.class)
class PaperScanServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @Mock
    private PaperScanRepository paperScanRepository;
    @Mock
    private ScanExtractionScheduler extractionScheduler;

    private PaperScanService underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperScanService(paperScanRepository, extractionScheduler,
                                         Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldStoreAnUploadedScanForItsUploaderAwaitingExtraction() {
        // Given
        when(paperScanRepository.save(any(PaperScanEntity.class))).thenAnswer(call -> {
            PaperScanEntity saved = call.getArgument(0);
            saved.setId(SCAN_ID);
            return saved;
        });

        // When
        UUID scanId = underTest.create(USER_ID, DOCUMENT_URL, DOCUMENT_URL + "/binary", "claim.pdf", "hash");

        // Then
        assertThat(scanId).isEqualTo(SCAN_ID);
        ArgumentCaptor<PaperScanEntity> saved = ArgumentCaptor.forClass(PaperScanEntity.class);
        verify(paperScanRepository).save(saved.capture());
        assertThat(saved.getValue().getCreatedBy()).isEqualTo(USER_ID);
        assertThat(saved.getValue().getDocumentUrl()).isEqualTo(DOCUMENT_URL);
        assertThat(saved.getValue().getDocumentHashToken()).isEqualTo("hash");
        assertThat(saved.getValue().getStatus()).isEqualTo(PaperScanStatus.AWAITING_EXTRACTION);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getValue().getPcsCase()).isNull();
        verify(extractionScheduler).schedule(SCAN_ID);
    }

    @Test
    void shouldFindAScanOnlyForItsUploader() {
        // Given
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan(PaperScanStatus.EXTRACTED)));

        // When / Then
        assertThat(underTest.findOwnedBy(SCAN_ID, USER_ID)).isPresent();
        assertThat(underTest.findOwnedBy(SCAN_ID, "someone-else")).isEmpty();
    }

    @Test
    void shouldRecordWhenTheAnalysisWasSubmitted() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.AWAITING_EXTRACTION);
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan));

        // When
        underTest.recordSubmitted(SCAN_ID, "http://document-intelligence/result", "prebuilt-layout");

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.EXTRACTION_SUBMITTED);
        assertThat(scan.getOperationLocation()).isEqualTo("http://document-intelligence/result");
        assertThat(scan.getSubmittedAt()).isEqualTo(NOW);
        assertThat(underTest.find(SCAN_ID).orElseThrow().submittedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldRecordTheExtractedFieldsRegionsAndPages() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.EXTRACTION_SUBMITTED);
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan));
        List<ScanRegion> regions = List.of(new ScanRegion(2, List.of(0.1, 0.2, 0.3, 0.2, 0.3, 0.25, 0.1, 0.25)));
        List<ScanPage> pages = List.of(new ScanPage(2, Form.N119, 8.2639, 11.6944, "inch"));

        // When
        boolean recorded = underTest.recordExtraction(SCAN_ID, List.of(
            new ExtractedField(ScanField.RENT_AMOUNT, "The rent is", "£120.50", 0.93, 2, FieldOutcome.EXTRACTED,
                               regions),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null)), pages);

        // Then
        assertThat(recorded).isTrue();
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.EXTRACTED);
        assertThat(scan.getExtractedAt()).isEqualTo(NOW);
        assertThat(scan.getFields()).hasSize(2).allSatisfy(field -> assertThat(field.getPaperScan()).isSameAs(scan));
        assertThat(scan.getFields().getFirst().getFieldKey()).isEqualTo("rentAmount");
        assertThat(scan.getFields().getFirst().getRegions()).isEqualTo(regions);
        assertThat(scan.getPages()).isEqualTo(pages);
    }

    @Test
    void shouldRecordWhyTheScanCouldNotBeRead() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.EXTRACTION_SUBMITTED);
        scan.replaceFields(List.of(PaperScanFieldEntity.builder().fieldKey("rentAmount")
                                       .outcome(FieldOutcome.EXTRACTED).build()));
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan));

        // When
        underTest.recordFailure(SCAN_ID, "InvalidContent: corrupt");

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.FAILED);
        assertThat(scan.getFailureReason()).isEqualTo("InvalidContent: corrupt");
        assertThat(scan.getFields()).isEmpty();
    }

    @Test
    void shouldNotOverwriteAScanThatHasMovedOnWithALateResult() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.ANSWERS_SAVED);
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan));

        // When
        boolean recorded = underTest.recordExtraction(SCAN_ID, List.of(), List.of());
        underTest.recordFailure(SCAN_ID, "late");

        // Then
        assertThat(recorded).isFalse();
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.ANSWERS_SAVED);
        assertThat(scan.getFailureReason()).isNull();
    }

    @Test
    void shouldSaveAnswersOnceTheScanIsReadOrHasFailed() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.FAILED);
        when(paperScanRepository.findWithLockById(SCAN_ID)).thenReturn(Optional.of(scan));
        PaperClaimReviewRequest answers = new PaperClaimReviewRequest(null, null, null, null, null, null, null, null,
                                                                      null, null, null, null);

        // When
        AnswersOutcome outcome = underTest.saveAnswers(SCAN_ID, answers);

        // Then
        assertThat(outcome).isEqualTo(AnswersOutcome.SAVED);
        assertThat(scan.getAnswers()).isSameAs(answers);
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.ANSWERS_SAVED);
    }

    @Test
    void shouldNotSaveAnswersWhileTheScanIsBeingReadOrOnceItHasACase() {
        // Given
        PaperScanEntity reading = scan(PaperScanStatus.EXTRACTION_SUBMITTED);
        PaperScanEntity created = scan(PaperScanStatus.CASE_CREATED);
        when(paperScanRepository.findWithLockById(SCAN_ID))
            .thenReturn(Optional.of(reading)).thenReturn(Optional.of(created));

        // When / Then
        assertThat(underTest.saveAnswers(SCAN_ID, null)).isEqualTo(AnswersOutcome.STILL_BEING_READ);
        assertThat(underTest.saveAnswers(SCAN_ID, null)).isEqualTo(AnswersOutcome.ALREADY_CREATED);
        assertThat(created.getStatus()).isEqualTo(PaperScanStatus.CASE_CREATED);
    }

    @Test
    void shouldMarkTheScanAsMadeIntoACaseUnderTheLock() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.ANSWERS_SAVED);
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(1234L);
        when(paperScanRepository.findWithLockById(SCAN_ID)).thenReturn(Optional.of(scan));

        // When
        underTest.markCaseCreated(SCAN_ID, pcsCase);

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.CASE_CREATED);
        assertThat(scan.getDocumentHashToken()).isNull();
        assertThat(pcsCase.getPaperScans()).containsExactly(scan);
    }

    @Test
    void shouldSnapshotTheDocumentAndTheCaseReference() {
        // Given
        PaperScanEntity scan = scan(PaperScanStatus.CASE_CREATED);
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(1234L);
        scan.setPcsCase(pcsCase);
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.of(scan));

        // When
        PaperScanSnapshot snapshot = underTest.find(SCAN_ID).orElseThrow();

        // Then
        assertThat(snapshot.caseReference()).isEqualTo(1234L);
        assertThat(snapshot.documentId()).isEqualTo(DOCUMENT_ID);
        assertThat(snapshot.toDocument().getUrl()).isEqualTo(DOCUMENT_URL);
    }

    @Test
    void shouldLockTheScanForCaseCreation() {
        // Given
        when(paperScanRepository.findWithLockById(SCAN_ID))
            .thenReturn(Optional.of(scan(PaperScanStatus.ANSWERS_SAVED)));

        // When / Then
        assertThat(underTest.lockForCaseCreation(SCAN_ID).orElseThrow().status())
            .isEqualTo(PaperScanStatus.ANSWERS_SAVED);
    }

    @Test
    void shouldFailWhenTheScanDoesNotExist() {
        // Given
        when(paperScanRepository.findById(SCAN_ID)).thenReturn(Optional.empty());
        when(paperScanRepository.findWithLockById(SCAN_ID)).thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> underTest.recordSubmitted(SCAN_ID, "x", "y"))
            .isInstanceOf(ScanNotFoundException.class);
        assertThat(underTest.lockForCaseCreation(SCAN_ID)).isEmpty();
    }

    @Test
    void shouldDeleteTheUnusedScansOlderThanTheGivenAge() {
        // Given
        when(paperScanRepository.deleteUnusedCreatedBefore(NOW.minus(Duration.ofDays(7)))).thenReturn(3);

        // When / Then
        assertThat(underTest.deleteUnusedOlderThan(Duration.ofDays(7))).isEqualTo(3);
    }

    private static PaperScanEntity scan(PaperScanStatus status) {
        return PaperScanEntity.builder().id(SCAN_ID).createdBy(USER_ID).documentUrl(DOCUMENT_URL)
            .documentBinaryUrl(DOCUMENT_URL + "/binary").documentFileName("claim.pdf").status(status).build();
    }
}
