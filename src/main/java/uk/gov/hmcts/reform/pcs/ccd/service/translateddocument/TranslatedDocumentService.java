package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentEntry;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;

import java.util.List;

/**
 * Saves the translated documents from the Upload translated document event, one document row each,
 * in the Uncategorised folder (HDPI-9693 AC06).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TranslatedDocumentService {

    /** "Other" has no "What have you translated?" answer; until the BA says otherwise it's a supporting document. */
    static final DocumentType OTHER_DOCUMENT_TYPE = DocumentType.SUPPORTING_DOCUMENT_TRANSLATED;

    private final PcsCaseService pcsCaseService;
    private final DocumentRepository documentRepository;
    private final DocumentIdExtractor documentIdExtractor;

    @Transactional
    public List<DocumentEntity> saveTranslatedDocuments(long caseReference, TranslatedDocumentDetails details) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);

        List<DocumentEntity> documents = TranslatedDocumentEntries.of(details).stream()
            .map(this::toDocumentEntity)
            .toList();
        documents.forEach(pcsCase::addDocument);

        List<DocumentEntity> saved = documentRepository.saveAll(documents);
        log.info("Saved {} translated documents for case {}", saved.size(), caseReference);
        return saved;
    }

    private DocumentEntity toDocumentEntity(TranslatedDocumentEntry entry) {
        Document document = entry.getDocument();
        return DocumentEntity.builder()
            .url(document.getUrl())
            .binaryUrl(document.getBinaryUrl())
            .fileName(document.getFilename())
            .documentId(documentIdExtractor.extractDocumentId(document.getUrl()))
            .categoryId(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId())
            .language(entry.getLanguage().getDocumentLanguage())
            .type(entry.getWhatTranslated() == null ? OTHER_DOCUMENT_TYPE : entry.getWhatTranslated().getDocumentType())
            .build();
    }
}
