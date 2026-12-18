package uk.gov.hmcts.reform.pcs.paperscan.service;

import feign.FeignException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.ccd.document.am.model.Document;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_ID;
import static uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures.DOCUMENT_URL;

@ExtendWith(MockitoExtension.class)
class ScanDocumentAccessTest {

    @Mock
    private CaseDocumentClientApi caseDocumentClientApi;
    @Mock
    private AuthTokenGenerator authTokenGenerator;
    @Mock
    private SecurityContextService securityContextService;

    private void signedInAs(String userId) {
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        lenient().when(securityContextService.getCurrentUserId()).thenReturn(userId.toLowerCase(java.util.Locale.ROOT));
        when(authTokenGenerator.generate()).thenReturn("s2s");
    }

    private static Document documentCreatedBy(String creator) {
        return documentCreatedBy(creator, DOCUMENT_URL, DOCUMENT_URL + "/binary");
    }

    private static Document documentCreatedBy(String creator, String self, String binary) {
        Document document = new Document();
        document.createdBy = creator;
        document.links = new Document.Links();
        document.links.self = new Document.Link();
        document.links.self.href = self;
        document.links.binary = new Document.Link();
        document.links.binary.href = binary;
        return document;
    }

    private ScanDocumentAccess underTest() {
        return new ScanDocumentAccess(caseDocumentClientApi, authTokenGenerator, securityContextService);
    }

    @Test
    void shouldAllowADocumentTheCaseworkerUploaded() {
        // Given
        signedInAs("Caseworker-1");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy("caseworker-1"));

        // When / Then
        assertThat(underTest().verifiedLinks("http://sent/documents/" + DOCUMENT_ID,
                                             "http://sent/documents/" + DOCUMENT_ID + "/binary"))
            .contains(new ScanDocumentAccess.DocumentLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary"));
    }

    @Test
    void shouldRefuseAnotherCaseworkersFreshUpload() {
        // Given
        signedInAs("caseworker-b");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy("caseworker-a"));

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldRefuseALinkCdamGivesToAnotherHostOrDocument() {
        // Given
        signedInAs("caseworker-1");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy("caseworker-1", DOCUMENT_URL,
                                          "http://dm-store/documents/" + UUID.randomUUID() + "/binary"));

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldRefuseADocumentCdamGivesNoLinksFor() {
        // Given
        signedInAs("caseworker-1");
        Document document = new Document();
        document.createdBy = "caseworker-1";
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID)).thenReturn(document);

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldSayWhetherCdamStillHoldsTheDocument() {
        // Given
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(new Document()).thenThrow(mock(FeignException.NotFound.class));

        // When / Then
        assertThat(underTest().documentStillHeld(DOCUMENT_ID)).isTrue();
        assertThat(underTest().documentStillHeld(DOCUMENT_ID)).isFalse();
    }

    @Test
    void shouldRefuseADocumentWithNoCreator() {
        // Given
        signedInAs("caseworker-1");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy(null));

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldRefuseADocumentCdamDoesNotShowTheCaseworker() {
        // Given
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.getMetadataForDocument(any(), any(), any(UUID.class)))
            .thenThrow(mock(FeignException.Forbidden.class));

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldRefuseADocumentCdamCannotFind() {
        // Given
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.getMetadataForDocument(any(), any(), any(UUID.class)))
            .thenThrow(mock(FeignException.NotFound.class));

        // When / Then
        assertThat(underTest().verifiedLinks(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isEmpty();
    }

    @Test
    void shouldRefuseABinaryUrlOfAnotherDocumentWithoutAskingCdam() {
        // When / Then
        assertThat(underTest().verifiedLinks(
            DOCUMENT_URL, "http://dm-store/documents/" + UUID.randomUUID() + "/binary")).isEmpty();
        assertThat(underTest().verifiedLinks("http://example/not-a-document", "http://example/binary")).isEmpty();
        verifyNoInteractions(caseDocumentClientApi);
    }
}
