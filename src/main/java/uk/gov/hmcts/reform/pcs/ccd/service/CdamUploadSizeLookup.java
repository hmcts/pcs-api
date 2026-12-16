package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.util.OptionalLong;

/**
 * Reads an upload's size from CDAM's metadata, which needs no download. Any failure gives no size, so a claimant is
 * never blocked by a lookup that did not work; bulk print checks sizes again before posting.
 */
@Service
@Slf4j
public class CdamUploadSizeLookup implements UploadSizeLookup {

    private final CaseDocumentClientApi caseDocumentClientApi;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    private final AuthTokenGenerator authTokenGenerator;
    private final DocumentIdExtractor documentIdExtractor;

    public CdamUploadSizeLookup(CaseDocumentClientApi caseDocumentClientApi,
                                @Qualifier("systemUpdateUserTokenProvider")
                                IdamTokenProvider systemUpdateUserTokenProvider,
                                AuthTokenGenerator authTokenGenerator,
                                DocumentIdExtractor documentIdExtractor) {
        this.caseDocumentClientApi = caseDocumentClientApi;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
        this.authTokenGenerator = authTokenGenerator;
        this.documentIdExtractor = documentIdExtractor;
    }

    @Override
    public OptionalLong sizeOf(Document document) {
        if (document == null || document.getUrl() == null) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(caseDocumentClientApi.getMetadataForDocument(
                systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                documentIdExtractor.extractDocumentId(document.getUrl())).size);
        } catch (RuntimeException e) {
            log.warn("Could not read the size of upload {}: {}", document.getUrl(), e.getMessage());
            return OptionalLong.empty();
        }
    }
}
