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
        Document document = new Document();
        document.createdBy = creator;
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
        assertThat(underTest().currentUserCanRead(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isTrue();
    }

    @Test
    void shouldRefuseAnotherCaseworkersFreshUpload() {
        // Given
        signedInAs("caseworker-b");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy("caseworker-a"));

        // When / Then
        assertThat(underTest().currentUserCanRead(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isFalse();
    }

    @Test
    void shouldRefuseADocumentWithNoCreator() {
        // Given
        signedInAs("caseworker-1");
        when(caseDocumentClientApi.getMetadataForDocument("Bearer user", "s2s", DOCUMENT_ID))
            .thenReturn(documentCreatedBy(null));

        // When / Then
        assertThat(underTest().currentUserCanRead(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isFalse();
    }

    @Test
    void shouldRefuseADocumentCdamDoesNotShowTheCaseworker() {
        // Given
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.getMetadataForDocument(any(), any(), any(UUID.class)))
            .thenThrow(mock(FeignException.Forbidden.class));

        // When / Then
        assertThat(underTest().currentUserCanRead(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isFalse();
    }

    @Test
    void shouldRefuseADocumentCdamCannotFind() {
        // Given
        when(securityContextService.getCurrentUserAuthToken()).thenReturn("Bearer user");
        when(authTokenGenerator.generate()).thenReturn("s2s");
        when(caseDocumentClientApi.getMetadataForDocument(any(), any(), any(UUID.class)))
            .thenThrow(mock(FeignException.NotFound.class));

        // When / Then
        assertThat(underTest().currentUserCanRead(DOCUMENT_URL, DOCUMENT_URL + "/binary")).isFalse();
    }

    @Test
    void shouldRefuseABinaryUrlOfAnotherDocumentWithoutAskingCdam() {
        // When / Then
        assertThat(underTest().currentUserCanRead(
            DOCUMENT_URL, "http://dm-store/documents/" + UUID.randomUUID() + "/binary")).isFalse();
        assertThat(underTest().currentUserCanRead("http://example/not-a-document", "http://example/binary")).isFalse();
        verifyNoInteractions(caseDocumentClientApi);
    }
}
