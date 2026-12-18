package uk.gov.hmcts.reform.pcs.paperscan.service;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Optional;
import java.util.UUID;

/**
 * Whether the signed-in caseworker may read a document they name, which is asked of CDAM with their own token, so
 * that the scan they register is one they uploaded or can already see and not any document PCS can read.
 */
@Component
@RequiredArgsConstructor
public class ScanDocumentAccess {

    private final CaseDocumentClientApi caseDocumentClientApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final SecurityContextService securityContextService;

    /**
     * Asks CDAM, as the signed-in caseworker, for the document, which must be the same one that its binary URL names.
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
            caseDocumentClientApi.getMetadataForDocument(
                securityContextService.getCurrentUserAuthToken(), authTokenGenerator.generate(), documentId.get());
            return true;
        } catch (FeignException.NotFound | FeignException.Forbidden | FeignException.Unauthorized e) {
            return false;
        }
    }
}
