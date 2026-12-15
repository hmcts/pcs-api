package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.ccd.document.am.model.Document;
import uk.gov.hmcts.reform.ccd.document.am.model.DocumentUploadRequest;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/**
 * Stores a print-ready letter's evidence in CDAM, unattached: CDAM deletes it after its time to live unless the
 * letter is posted and the evidence attached to the case.
 */
@Service
public class PostedEvidenceStore {

    private static final String RESTRICTED = "RESTRICTED";

    private final CaseDocumentClientApi caseDocumentClientApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    private final DocumentIdExtractor documentIdExtractor;

    public PostedEvidenceStore(CaseDocumentClientApi caseDocumentClientApi,
                               AuthTokenGenerator authTokenGenerator,
                               @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider
                                   systemUpdateUserTokenProvider,
                               DocumentIdExtractor documentIdExtractor) {
        this.caseDocumentClientApi = caseDocumentClientApi;
        this.authTokenGenerator = authTokenGenerator;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
        this.documentIdExtractor = documentIdExtractor;
    }

    public PostedEvidence store(LetterType letterType, byte[] letter, byte[] evidence) {
        String fileName = letterType.getCode() + "-evidence.pdf";
        Document stored = caseDocumentClientApi.uploadDocuments(
            systemUpdateUserTokenProvider.getAuthToken(),
            authTokenGenerator.generate(),
            new DocumentUploadRequest(RESTRICTED, CaseType.getCaseType(), CaseType.getJurisdictionId(),
                List.of(new PdfFile(fileName, evidence)))
        ).getDocuments().getFirst();
        String url = stored.links.self.href;
        return new PostedEvidence(documentIdExtractor.extractDocumentId(url), url, stored.links.binary.href,
            fileName, evidence.length, sha256(letter), sha256(evidence));
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class PdfFile implements MultipartFile {

        private final String fileName;
        private final byte[] content;

        private PdfFile(String fileName, byte[] content) {
            this.fileName = fileName;
            this.content = content;
        }

        @Override
        public String getName() {
            return "files";
        }

        @Override
        public String getOriginalFilename() {
            return fileName;
        }

        @Override
        public String getContentType() {
            return "application/pdf";
        }

        @Override
        public boolean isEmpty() {
            return content.length == 0;
        }

        @Override
        public long getSize() {
            return content.length;
        }

        @Override
        public byte[] getBytes() {
            return content;
        }

        @Override
        public InputStream getInputStream() {
            return new ByteArrayInputStream(content);
        }

        @Override
        public void transferTo(File dest) throws IOException {
            Files.write(dest.toPath(), content);
        }
    }
}
