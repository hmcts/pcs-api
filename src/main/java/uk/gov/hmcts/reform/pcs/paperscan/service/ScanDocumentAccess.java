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
     * Asks CDAM for the document and compares its creator with the signed-in caseworker. The binary URL must name the
     * same document.
     *
     * @param url the document's URL
     * @param binaryUrl the document's binary URL
     */
    public boolean currentUserCanRead(String url, String binaryUrl) {
        Optional<UUID> documentId = DocumentEntity.dmStoreDocumentId(url);
        if (documentId.isEmpty() || !documentId.equals(DocumentEntity.dmStoreDocumentId(binaryUrl))) {
            return false;
        }
        try {
            Document document = caseDocumentClientApi.getMetadataForDocument(
                securityContextService.getCurrentUserAuthToken(), authTokenGenerator.generate(), documentId.get());
            return document != null && document.createdBy != null
                && IdamUserIds.normalise(document.createdBy).equals(securityContextService.getCurrentUserId());
        } catch (FeignException.NotFound | FeignException.Forbidden | FeignException.Unauthorized e) {
            return false;
        }
    }
}
