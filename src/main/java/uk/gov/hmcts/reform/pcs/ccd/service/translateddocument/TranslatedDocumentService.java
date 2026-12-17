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
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Saves the translated documents from the Upload translated document event, one document row each,
 * in the Uncategorised folder. Each row is linked to the main claim, general application, counterclaim
 * or response it translates, so it is shown only to the parties who can see that original.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TranslatedDocumentService {

    /** "Other" has no "What have you translated?" options; the description typed on page 1 is the answer. */
    static final DocumentType OTHER_DOCUMENT_TYPE = DocumentType.SUPPORTING_DOCUMENT_TRANSLATED;

    private final PcsCaseService pcsCaseService;
    private final DocumentRepository documentRepository;
    private final DocumentIdExtractor documentIdExtractor;

    @Transactional
    public List<DocumentEntity> saveTranslatedDocuments(long caseReference, TranslatedDocumentDetails details) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        Consumer<DocumentEntity> linkToOriginal = linkToOriginal(pcsCase, details);
        String description = otherDescription(details);

        List<DocumentEntity> documents = TranslatedDocumentEntries.of(details).stream()
            .map(entry -> toDocumentEntity(entry, description))
            .toList();
        documents.forEach(linkToOriginal);
        documents.forEach(pcsCase::addDocument);

        List<DocumentEntity> saved = documentRepository.saveAll(documents);
        log.info("Saved {} translated documents for case {}", saved.size(), caseReference);
        return saved;
    }

    private DocumentEntity toDocumentEntity(TranslatedDocumentEntry entry, String description) {
        Document document = entry.getDocument();
        return DocumentEntity.builder()
            .url(document.getUrl())
            .binaryUrl(document.getBinaryUrl())
            .fileName(document.getFilename())
            .documentId(documentIdExtractor.extractDocumentId(document.getUrl()))
            .categoryId(CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId())
            .language(entry.getLanguage().getDocumentLanguage())
            .type(entry.getWhatTranslated() == null ? OTHER_DOCUMENT_TYPE : entry.getWhatTranslated().getDocumentType())
            .description(description)
            .build();
    }

    private static String otherDescription(TranslatedDocumentDetails details) {
        if (details == null || details.getRelatesToKind() != TranslationRelatesToKind.OTHER
            || details.getOtherDocumentType() == null) {
            return null;
        }
        return details.getOtherDocumentType().trim();
    }

    // Looks the original up in this case's own submissions, so a translation can't be linked to another case.
    private static Consumer<DocumentEntity> linkToOriginal(PcsCaseEntity pcsCase, TranslatedDocumentDetails details) {
        if (details == null || details.getRelatesToKind() == null) {
            return document -> { };
        }
        String id = originalId(details);
        return switch (details.getRelatesToKind()) {
            case GEN_APP -> {
                GenAppEntity genApp = find(pcsCase.getGenApps(), GenAppEntity::getId, id, "general application");
                yield document -> document.setGeneralApplication(genApp);
            }
            case COUNTERCLAIM -> {
                CounterClaimEntity counterClaim =
                    find(pcsCase.getCounterClaims(), CounterClaimEntity::getId, id, "counterclaim");
                yield document -> document.setCounterClaim(counterClaim);
            }
            case RESPONSE -> {
                DefendantResponseEntity response =
                    find(pcsCase.getDefendantResponses(), DefendantResponseEntity::getId, id, "response");
                yield document -> document.setDefendantResponse(response);
            }
            case MAIN_CLAIM -> {
                ClaimEntity claim = pcsCase.getMainClaim();
                yield document -> document.setClaim(claim);
            }
            case OTHER -> document -> { };
        };
    }

    // Page 1 codes are "<KIND>:<id>" (see TranslationRelatesToListService).
    private static String originalId(TranslatedDocumentDetails details) {
        String code = details.getRelatesTo() == null ? null : details.getRelatesTo().getValueCode();
        int separator = code == null ? -1 : code.indexOf(':');
        return separator < 0 ? null : code.substring(separator + 1);
    }

    private static <T> T find(Collection<T> originals, Function<T, ?> idOf, String id, String what) {
        return originals.stream()
            .filter(Objects::nonNull)
            .filter(original -> id != null && id.equals(String.valueOf(idOf.apply(original))))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("No " + what + " " + id + " on this case"));
    }
}
