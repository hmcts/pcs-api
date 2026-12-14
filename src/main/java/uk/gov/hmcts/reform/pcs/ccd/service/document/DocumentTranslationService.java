package uk.gov.hmcts.reform.pcs.ccd.service.document;

import lombok.AllArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TaskDescriptionService;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Gets a case's documents translated by the Welsh Language Unit. Each translation is a row linking the source document
 * to its translated document, and each one requested has its own task, which carries the row's id and closes when the
 * translation is uploaded. A withheld document, such as an order, is seen only by court staff, the unit and judges
 * until its translation arrives, when whoever withheld it hears {@link DocumentTranslated} and sends both out.
 */
@Service
@AllArgsConstructor
public class DocumentTranslationService {

    private final CamundaService camundaService;
    private final TaskDescriptionService taskDescriptionService;
    private final DocumentRepository documentRepository;
    private final DocumentIdExtractor documentIdExtractor;
    private final ApplicationEventPublisher eventPublisher;

    /** Published in the transaction that completes a translation of one of the case's documents. */
    public record DocumentTranslated(DocumentEntity original) {
    }

    /** Asks for the document to be translated, keeping it from the parties until it is. */
    public void withhold(DocumentEntity document, LanguageUsed from, LanguageUsed to) {
        request(document, from, to, true);
    }

    /** Asks for the document to be translated, once into each language, leaving it where the parties see it. */
    public void request(DocumentEntity document, LanguageUsed from, LanguageUsed to) {
        request(document, from, to, false);
    }

    private void request(DocumentEntity document, LanguageUsed from, LanguageUsed to, boolean withholds) {
        Optional<DocumentTranslationEntity> existing = document.getTranslations().stream()
            .filter(translation -> translation.getToLanguage() == to)
            .findFirst();
        if (existing.isPresent() && existing.get().getCancelledAt() == null) {
            return;
        }
        DocumentTranslationEntity translation = existing.orElseGet(() -> add(document.getPcsCase(),
            DocumentTranslationEntity.builder().id(UUID.randomUUID()).document(document).toLanguage(to).build()));
        translation.setFromLanguage(from);
        translation.setWithholdsSource(withholds);
        translation.setRequestedAt(Instant.now());
        translation.setCancelledAt(null);
        long caseReference = document.getPcsCase().getCaseReference();
        camundaService.createTask(caseReference, TaskType.TRANSLATE_DOCUMENT,
            taskDescriptionService.createTranslateDocumentDescription(caseReference, translation), false,
            translation.getId());
    }

    /** The case's translations still waiting for their translated document, oldest first. */
    public List<DocumentTranslationEntity> pending(PcsCaseEntity pcsCase) {
        return pcsCase.getTranslations().stream()
            .filter(DocumentTranslationEntity::isPending)
            .sorted(Comparator.comparing(DocumentTranslationEntity::getRequestedAt))
            .toList();
    }

    /**
     * Adds a translation of one of the case's documents, completing its request if it has one, or of something
     * described that is not on the case.
     */
    public DocumentTranslationEntity upload(PcsCaseEntity pcsCase, DocumentEntity source, String description,
                                            LanguageUsed language, Document upload) {
        Optional<DocumentTranslationEntity> requested = pending(pcsCase).stream()
            .filter(translation -> source != null && translation.getDocument() == source
                && translation.getToLanguage() == language)
            .findFirst();
        if (requested.isPresent()) {
            complete(requested.get(), upload, false);
            return requested.get();
        }
        Instant now = Instant.now();
        DocumentTranslationEntity translation = add(pcsCase, DocumentTranslationEntity.builder()
            .id(UUID.randomUUID())
            .document(source)
            .sourceDescription(source == null ? description : null)
            .fromLanguage(language == LanguageUsed.WELSH ? LanguageUsed.ENGLISH : LanguageUsed.WELSH)
            .toLanguage(language)
            .requestedAt(now)
            .build());
        translated(translation, upload, now);
        return translation;
    }

    /** Adds the translated document to the case. XUI completes the task itself if the upload started from it. */
    public void complete(DocumentTranslationEntity translation, Document upload, boolean fromItsTask) {
        translated(translation, upload, Instant.now());
        if (!fromItsTask) {
            camundaService.cancelMessageTask(translation.getPcsCase().getCaseReference(), translation.getId(),
                TaskType.TRANSLATE_DOCUMENT);
        }
    }

    /** Stops waiting for a translation, closing its task, as when its document no longer goes out. */
    public void cancel(DocumentTranslationEntity translation) {
        translation.setCancelledAt(Instant.now());
        camundaService.cancelMessageTask(translation.getPcsCase().getCaseReference(), translation.getId(),
            TaskType.TRANSLATE_DOCUMENT);
    }

    // A translation takes its source's type and folder, so it sits beside it; it is seen by whoever sees its source.
    private void translated(DocumentTranslationEntity translation, Document upload, Instant at) {
        DocumentEntity original = translation.getDocument();
        DocumentEntity translated = DocumentEntity.builder()
            .url(upload.getUrl())
            .binaryUrl(upload.getBinaryUrl())
            .documentId(documentIdExtractor.extractDocumentId(upload.getUrl()))
            .fileName(upload.getFilename())
            .type(original == null ? DocumentType.OTHER : original.getType())
            .categoryId(original == null ? CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId() : original.getCategoryId())
            .issueDate(original == null ? null : original.getIssueDate())
            .build();
        translation.getPcsCase().addDocument(translated);
        translation.setTranslatedDocumentId(documentRepository.save(translated).getId());
        translation.setTranslatedAt(at);
        if (original != null) {
            eventPublisher.publishEvent(new DocumentTranslated(original));
        }
    }

    private static DocumentTranslationEntity add(PcsCaseEntity pcsCase, DocumentTranslationEntity translation) {
        translation.setPcsCase(pcsCase);
        pcsCase.getTranslations().add(translation);
        if (translation.getDocument() != null) {
            translation.getDocument().getTranslations().add(translation);
        }
        return translation;
    }
}
