package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@ExtendWith(MockitoExtension.class)
class UploadTranslatedDocumentSubmitHandlerTest {

    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private UploadTranslatedDocumentSubmitHandler underTest;

    @Test
    void shouldSubmitWithoutErrorsWhenFlagOn() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(true);

        SubmitResponse<State> response = underTest.submit(payload());

        assertThat(response.getErrors()).isNullOrEmpty();
    }

    @Test
    void shouldRejectWhenFlagOff() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(false);

        SubmitResponse<State> response = underTest.submit(payload());

        assertThat(response.getErrors()).containsExactly("Uploading a translated document is not available");
    }

    private static EventPayload<PCSCase, State> payload() {
        return new EventPayload<>(1234L, PCSCase.builder().build(), null);
    }
}
