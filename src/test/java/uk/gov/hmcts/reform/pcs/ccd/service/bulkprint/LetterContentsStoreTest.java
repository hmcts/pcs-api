package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.ccd.document.am.model.Document;
import uk.gov.hmcts.reform.ccd.document.am.model.DocumentUploadRequest;
import uk.gov.hmcts.reform.ccd.document.am.model.UploadResponse;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LetterContentsStoreTest {

    // SHA-256 of "letter"
    private static final String LETTER_SHA256 = "f80105efab6d863fd8fc243d269094469e2277e8f12e5a0a9f401e88494f7b4b";

    @Mock
    private CaseDocumentClientApi caseDocumentClientApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private IdamTokenProvider systemUpdateUserTokenProvider;

    @Test
    void shouldStoreTheContentsAsARestrictedPcsDocumentAndHashBothFiles() throws IOException {
        UUID id = UUID.randomUUID();
        when(systemUpdateUserTokenProvider.getAuthToken()).thenReturn("Bearer system");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.uploadDocuments(eq("Bearer system"), eq("s2s"),
            any())).thenReturn(response(id));
        LetterContentsStore underTest = new LetterContentsStore(caseDocumentClientApi, authTokenGenerator,
            systemUpdateUserTokenProvider, new DocumentIdExtractor());

        LetterContents stored = underTest.store(1234567890123456L, LetterType.DEFENDANT_CLAIM_PACK,
            "letter".getBytes(StandardCharsets.UTF_8), "contents".getBytes(StandardCharsets.UTF_8));

        ArgumentCaptor<DocumentUploadRequest> request = ArgumentCaptor.forClass(DocumentUploadRequest.class);
        verify(caseDocumentClientApi).uploadDocuments(eq("Bearer system"), eq("s2s"), request.capture());
        assertThat(request.getValue().getClassification()).isEqualTo("RESTRICTED");
        assertThat(request.getValue().getCaseTypeId()).isEqualTo("PCS");
        assertThat(request.getValue().getFiles()).singleElement().satisfies(file -> {
            assertThat(file.getOriginalFilename()).isEqualTo("CPD-01-IN1-contents.pdf");
            assertThat(file.getContentType()).isEqualTo("application/pdf");
            assertThat(new String(file.getBytes(), StandardCharsets.UTF_8)).isEqualTo("contents");
        });
        assertThat(stored.documentId()).isEqualTo(id);
        assertThat(stored.url()).isEqualTo("http://dm-store/documents/" + id);
        assertThat(stored.binaryUrl()).isEqualTo("http://dm-store/documents/" + id + "/binary");
        assertThat(stored.size()).isEqualTo(8);
        assertThat(stored.letterSha256()).isEqualTo(LETTER_SHA256);
        assertThat(stored.contentsSha256()).hasSize(64).isNotEqualTo(LETTER_SHA256);
    }

    private static UploadResponse response(UUID id) {
        Document.Links links = new Document.Links();
        links.self = new Document.Link();
        links.self.href = "http://dm-store/documents/" + id;
        links.binary = new Document.Link();
        links.binary.href = "http://dm-store/documents/" + id + "/binary";
        Document document = Document.builder().links(links).build();
        return new UploadResponse(List.of(document));
    }
}
