package uk.gov.hmcts.reform.pcs.paperscan.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.ccd.document.am.model.Document;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.idam.IdamUserIds;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Optional;
import java.util.UUID;

/**
 * Whether a document the signed-in caseworker names is one they uploaded. CDAM answers a document's metadata to any
 * service while the document is unattached, so the answer is not proof of access; the uploader is, as CDAM passes the
 * uploader's IDAM id to the document store, which keeps it as the document's creator.
 */
@Component
@RequiredArgsConstructor
public class ScanDocumentAccess {

    private final CaseDocumentClientApi caseDocumentClientApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final SecurityContextService securityContextService;

    /**
     * The links to a document, as CDAM gives them, that is the signed-in caseworker's own upload. The links the
     * caller sent are only used to name the document: they are never kept, as the case's document is read from them.
     *
     * @param url the document's URL
     * @param binaryUrl the document's binary URL
     * @return the document's self and binary links from CDAM, empty when the document is not the caseworker's
     */
    public Optional<DocumentLinks> verifiedLinks(String url, String binaryUrl) {
        Optional<UUID> documentId = DocumentEntity.dmStoreDocumentId(url);
        if (documentId.isEmpty() || !documentId.equals(DocumentEntity.dmStoreDocumentId(binaryUrl))) {
            return Optional.empty();
        }
        try {
            Document document = caseDocumentClientApi.getMetadataForDocument(
                securityContextService.getCurrentUserAuthToken(), authTokenGenerator.generate(), documentId.get());
            if (document == null || document.createdBy == null
                || !IdamUserIds.normalise(document.createdBy).equals(securityContextService.getCurrentUserId())
                || document.links == null || document.links.self == null || document.links.binary == null) {
                return Optional.empty();
            }
            String self = document.links.self.href;
            String binary = document.links.binary.href;
            return documentId.equals(DocumentEntity.dmStoreDocumentId(self))
                && documentId.equals(DocumentEntity.dmStoreDocumentId(binary))
                ? Optional.of(new DocumentLinks(self, binary)) : Optional.empty();
        } catch (FeignException.NotFound | FeignException.Forbidden | FeignException.Unauthorized e) {
            return Optional.empty();
        }
    }

    /**
     * Whether CDAM still holds the document. CDAM deletes a document that is attached to no case after a day.
     */
    public boolean documentStillHeld(UUID documentId) {
        try {
            return caseDocumentClientApi.getMetadataForDocument(
                securityContextService.getCurrentUserAuthToken(), authTokenGenerator.generate(), documentId) != null;
        } catch (FeignException.NotFound e) {
            return false;
        }
    }

    public record DocumentLinks(String url, String binaryUrl) {
    }
}
