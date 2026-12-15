package uk.gov.hmcts.reform.pcs.ccd.service.document;

import lombok.AllArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;

import java.time.Instant;
import java.util.UUID;

/**
 * Gets a case's documents translated by the Welsh Language Unit. Only court staff, the unit and judges see a document
 * until its translation arrives, when whoever requested it hears {@link DocumentTranslated} and sends both out.
 */
@Service
@AllArgsConstructor
public class DocumentTranslationService {

    private final CamundaService camundaService;
    private final TaskDescriptionService taskDescriptionService;
    private final DocumentRepository documentRepository;
    private final DocumentIdExtractor documentIdExtractor;
    private final ApplicationEventPublisher eventPublisher;

    /** Published in the transaction that completes a translation. */
    public record DocumentTranslated(DocumentEntity original) {
    }

    public void request(DocumentEntity document, LanguageUsed from, LanguageUsed to) {
        UUID id = UUID.randomUUID();
        document.getTranslations().add(DocumentTranslationEntity.builder().id(id).document(document)
            .fromLanguage(from).toLanguage(to).requestedAt(Instant.now()).build());
        long caseReference = document.getPcsCase().getCaseReference();
        camundaService.createTask(caseReference, TaskType.TRANSLATE_DOCUMENT,
            taskDescriptionService.createTranslateDocumentDescription(caseReference, document, to), false, id);
    }

    /** Adds the translated document to the case. XUI completes the task itself if the upload started from it. */
    public void complete(DocumentTranslationEntity translation, Document upload, boolean fromItsTask) {
        DocumentEntity original = translation.getDocument();
        DocumentEntity translated = DocumentEntity.builder()
            .url(upload.getUrl())
            .binaryUrl(upload.getBinaryUrl())
            .documentId(documentIdExtractor.extractDocumentId(upload.getUrl()))
            .fileName(upload.getFilename())
            .type(original.getType())
            .categoryId(original.getCategoryId())
            .issueDate(original.getIssueDate())
            .build();
        original.getPcsCase().addDocument(translated);
        translation.setTranslatedDocumentId(documentRepository.save(translated).getId());
        translation.setTranslatedAt(Instant.now());
        if (!fromItsTask) {
            camundaService.cancelMessageTask(original.getPcsCase().getCaseReference(), translation.getId(),
                TaskType.TRANSLATE_DOCUMENT);
        }
        eventPublisher.publishEvent(new DocumentTranslated(original));
    }
}
