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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostedEvidenceStoreTest {

    @Mock
    private CaseDocumentClientApi caseDocumentClientApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private IdamTokenProvider systemUpdateUserTokenProvider;

    @Test
    void shouldStoreTheEvidenceAsARestrictedPcsDocument() {
        UUID id = UUID.randomUUID();
        when(systemUpdateUserTokenProvider.getAuthToken()).thenReturn("Bearer system");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.uploadDocuments(eq("Bearer system"), eq("s2s"),
            any())).thenReturn(response(id));
        PostedEvidenceStore underTest = new PostedEvidenceStore(caseDocumentClientApi, authTokenGenerator,
            systemUpdateUserTokenProvider, new DocumentIdExtractor());

        PostedEvidence stored = underTest.store(LetterType.DEFENDANT_CLAIM_PACK,
            "evidence".getBytes(StandardCharsets.UTF_8));

        ArgumentCaptor<DocumentUploadRequest> request = ArgumentCaptor.forClass(DocumentUploadRequest.class);
        verify(caseDocumentClientApi).uploadDocuments(eq("Bearer system"), eq("s2s"), request.capture());
        assertThat(request.getValue().getClassification()).isEqualTo("RESTRICTED");
        assertThat(request.getValue().getCaseTypeId()).isEqualTo("PCS");
        assertThat(request.getValue().getFiles()).singleElement().satisfies(file -> {
            assertThat(file.getOriginalFilename()).isEqualTo("CPD-01-IN1-evidence.pdf");
            assertThat(file.getContentType()).isEqualTo("application/pdf");
            assertThat(new String(file.getBytes(), StandardCharsets.UTF_8)).isEqualTo("evidence");
        });
        assertThat(stored.documentId()).isEqualTo(id);
        assertThat(stored.url()).isEqualTo("http://dm-store/documents/" + id);
        assertThat(stored.binaryUrl()).isEqualTo("http://dm-store/documents/" + id + "/binary");
        assertThat(stored.size()).isEqualTo(8);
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
