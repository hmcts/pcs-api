package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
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

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaperScanServiceTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");
    private static final UUID DOCUMENT_ID = UUID.fromString("6b5c7c0e-6a6a-4a52-9f0a-1f3f5a2b9d11");

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PaperScanRepository paperScanRepository;
    @Mock
    private DocumentRepository documentRepository;

    private PaperScanService underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperScanService(pcsCaseService, paperScanRepository, documentRepository,
                                         new DocumentIdExtractor(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateTheCaseAndStoreTheScanAsACaseDocumentAwaitingExtraction() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        when(pcsCaseService.createCaseFromPaperScan(CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        Document scan = Document.builder()
            .url("http://dm-store/documents/" + DOCUMENT_ID)
            .binaryUrl("http://dm-store/documents/" + DOCUMENT_ID + "/binary")
            .filename("claim.pdf")
            .build();

        // When
        underTest.createCaseWithScan(CASE_REFERENCE, scan);

        // Then
        ArgumentCaptor<DocumentEntity> documentCaptor = ArgumentCaptor.forClass(DocumentEntity.class);
        verify(documentRepository).save(documentCaptor.capture());
        DocumentEntity document = documentCaptor.getValue();
        assertThat(document.getDocumentId()).isEqualTo(DOCUMENT_ID);
        assertThat(document.getFileName()).isEqualTo("claim.pdf");
        assertThat(document.getType()).isEqualTo(DocumentType.OTHER);
        assertThat(document.getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        assertThat(pcsCaseEntity.getDocuments()).containsExactly(document);

        ArgumentCaptor<PaperScanEntity> scanCaptor = ArgumentCaptor.forClass(PaperScanEntity.class);
        verify(paperScanRepository).save(scanCaptor.capture());
        assertThat(scanCaptor.getValue().getStatus()).isEqualTo(PaperScanStatus.AWAITING_EXTRACTION);
        assertThat(scanCaptor.getValue().getDocument()).isSameAs(document);
        assertThat(scanCaptor.getValue().getPcsCase()).isSameAs(pcsCaseEntity);
    }

    @Test
    void shouldReplaceTheFieldsAndMarkTheScanExtracted() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTION_SUBMITTED);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        List<ScanRegion> regions = List.of(new ScanRegion(2, List.of(0.1, 0.2, 0.3, 0.2, 0.3, 0.25, 0.1, 0.25)));
        List<ScanPage> pages = List.of(new ScanPage(2, Form.N119, 8.2639, 11.6944, "inch"));
        boolean recorded = underTest.recordExtraction(CASE_REFERENCE, List.of(
            new ExtractedField(ScanField.RENT_AMOUNT, "The rent is", "£120.50", 0.93, 2, FieldOutcome.EXTRACTED,
                               regions),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null)), pages);

        // Then
        assertThat(recorded).isTrue();
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.EXTRACTED);
        assertThat(scan.getExtractedAt()).isEqualTo(NOW);
        assertThat(scan.getFields()).hasSize(2).allSatisfy(field -> assertThat(field.getPaperScan()).isSameAs(scan));
        assertThat(scan.getFields().getFirst().getFieldKey()).isEqualTo("rentAmount");
        assertThat(scan.getFields().getFirst().getConfidence()).isEqualTo(0.93);
        assertThat(scan.getFields().getFirst().getRegions()).isEqualTo(regions);
        assertThat(scan.getPages()).isEqualTo(pages);
        assertThat(scan.getFields().getLast().getOutcome()).isEqualTo(FieldOutcome.MISSING);
    }

    @Test
    void shouldRecordWhyTheScanCouldNotBeRead() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTION_SUBMITTED);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.recordFailure(CASE_REFERENCE, "HTTP 403");

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.FAILED);
        assertThat(scan.getFailureReason()).isEqualTo("HTTP 403");
        assertThat(scan.getFields()).isEmpty();
    }

    @Test
    void shouldReadBackTheStoredFieldsAndSkipOnesThatNoLongerExist() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTED);
        scan.replaceFields(List.of(
            fieldEntity("rentAmount"),
            fieldEntity("removedFromTheCode")));
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        PaperScanSnapshot snapshot = underTest.findSnapshot(CASE_REFERENCE).orElseThrow();

        // Then
        assertThat(snapshot.fields()).extracting(ExtractedField::field).containsExactly(ScanField.RENT_AMOUNT);
        assertThat(snapshot.documentId()).isEqualTo(DOCUMENT_ID);
    }

    @Test
    void shouldReadASnapshotOfAScanWhoseDocumentWasRemoved() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTED);
        scan.setDocument(null);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        PaperScanSnapshot snapshot = underTest.findSnapshot(CASE_REFERENCE).orElseThrow();

        // Then
        assertThat(snapshot.documentRemoved()).isTrue();
        assertThat(snapshot.toDocument()).isNull();
    }

    @Test
    void shouldKeepTheCategoryOfTheScanOnItsDocument() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTED);
        scan.getDocument().setCategoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId());
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        PaperScanSnapshot snapshot = underTest.findSnapshot(CASE_REFERENCE).orElseThrow();

        // Then
        assertThat(snapshot.toDocument().getCategoryId()).isEqualTo(CaseFileCategory.STATEMENTS_OF_CASE.getId());
    }

    @Test
    void shouldDeleteTheScanOfTheCase() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.AWAITING_EXTRACTION);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.deleteScan(CASE_REFERENCE);

        // Then
        verify(paperScanRepository).delete(scan);
    }

    @Test
    void shouldMarkTheScanReviewedUnderTheWriteLock() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTED);
        when(paperScanRepository.findWithLockByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.markReviewed(CASE_REFERENCE);

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.REVIEWED);
    }

    @Test
    void shouldReportTheStatusOfTheScanItLocks() {
        // Given
        when(paperScanRepository.findWithLockByPcsCaseCaseReference(CASE_REFERENCE))
            .thenReturn(Optional.of(scanEntity(PaperScanStatus.REVIEWED)));

        // When / Then
        assertThat(underTest.lockForReview(CASE_REFERENCE)).isEqualTo(PaperScanStatus.REVIEWED);
    }

    @Test
    void shouldNotOverwriteAReviewedScanWithALateResult() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.REVIEWED);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        boolean recorded = underTest.recordExtraction(
            CASE_REFERENCE, List.of(ExtractedField.missing(ScanField.RENT_AMOUNT, null, null)), List.of());
        underTest.recordFailure(CASE_REFERENCE, "late");

        // Then
        assertThat(recorded).isFalse();
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.REVIEWED);
        assertThat(scan.getFields()).isEmpty();
        assertThat(scan.getFailureReason()).isNull();
    }

    @Test
    void shouldKeepTheFieldsOfAScanThatWasReadWhenTheCaseCouldNotBeMovedOn() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.EXTRACTED);
        scan.replaceFields(List.of(fieldEntity("rentAmount")));
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.recordFailure(CASE_REFERENCE, "The case could not be moved to review");

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.EXTRACTED);
        assertThat(scan.getFields()).hasSize(1);
        assertThat(scan.getFailureReason()).isEqualTo("The case could not be moved to review");
    }

    @Test
    void shouldNotRecordASubmittedOperationOnAScanThatWasReviewedMeanwhile() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.REVIEWED);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.recordSubmitted(CASE_REFERENCE, "http://document-intelligence/result", "prebuilt-layout");

        // Then
        assertThat(scan.getStatus()).isEqualTo(PaperScanStatus.REVIEWED);
        assertThat(scan.getOperationLocation()).isNull();
    }

    @Test
    void shouldRecordWhenTheAnalysisWasSubmittedAndExposeItOnTheSnapshot() {
        // Given
        PaperScanEntity scan = scanEntity(PaperScanStatus.AWAITING_EXTRACTION);
        when(paperScanRepository.findByPcsCaseCaseReference(CASE_REFERENCE)).thenReturn(Optional.of(scan));

        // When
        underTest.recordSubmitted(CASE_REFERENCE, "http://document-intelligence/result", "prebuilt-layout");

        // Then
        assertThat(scan.getSubmittedAt()).isEqualTo(NOW);
        assertThat(underTest.findSnapshot(CASE_REFERENCE).orElseThrow().submittedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldReadTheSnapshotFromTheScanOfACaseAlreadyLoaded() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.getPaperScans().add(scanEntity(PaperScanStatus.EXTRACTED));

        // When / Then
        assertThat(underTest.snapshotOf(pcsCaseEntity)).get()
            .returns(DOCUMENT_ID, PaperScanSnapshot::documentId);
        assertThat(underTest.snapshotOf(new PcsCaseEntity())).isEmpty();
    }

    private static PaperScanEntity scanEntity(PaperScanStatus status) {
        DocumentEntity document = DocumentEntity.builder()
            .documentId(DOCUMENT_ID).url("url").binaryUrl("binary").fileName("claim.pdf").build();
        return PaperScanEntity.builder().status(status).document(document).build();
    }

    private static PaperScanFieldEntity fieldEntity(String key) {
        return PaperScanFieldEntity.builder()
            .fieldKey(key).extractedText("£1.00").outcome(FieldOutcome.EXTRACTED).build();
    }
}
