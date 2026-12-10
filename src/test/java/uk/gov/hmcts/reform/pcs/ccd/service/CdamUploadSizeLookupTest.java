package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.util.OptionalLong;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// CDAM is a remote Feign client, so it is stubbed here.
class CdamUploadSizeLookupTest {

    private static final UUID ID = UUID.randomUUID();
    private static final String URL = "http://dm-store/documents/" + ID;

    private CaseDocumentClientApi cdam;
    private CdamUploadSizeLookup lookup;

    @BeforeEach
    void setUp() {
        cdam = mock(CaseDocumentClientApi.class);
        IdamTokenProvider idam = mock(IdamTokenProvider.class);
        AuthTokenGenerator s2s = mock(AuthTokenGenerator.class);
        when(idam.getAuthToken()).thenReturn("user");
        when(s2s.generate()).thenReturn("s2s");
        lookup = new CdamUploadSizeLookup(cdam, idam, s2s, new DocumentIdExtractor());
    }

    @Test
    void readsTheSizeFromCdamMetadata() {
        when(cdam.getMetadataForDocument("user", "s2s", ID)).thenReturn(
            uk.gov.hmcts.reform.ccd.document.am.model.Document.builder().size(12_345L).build());

        assertThat(lookup.sizeOf(Document.builder().url(URL).build())).hasValue(12_345L);
    }

    @Test
    void givesNoSizeWhenCdamFails() {
        when(cdam.getMetadataForDocument("user", "s2s", ID)).thenThrow(new IllegalStateException("403"));

        assertThat(lookup.sizeOf(Document.builder().url(URL).build())).isEqualTo(OptionalLong.empty());
    }

    @Test
    void givesNoSizeForAnUploadWithoutAUrl() {
        assertThat(lookup.sizeOf(Document.builder().filename("a.pdf").build())).isEqualTo(OptionalLong.empty());
    }
}
