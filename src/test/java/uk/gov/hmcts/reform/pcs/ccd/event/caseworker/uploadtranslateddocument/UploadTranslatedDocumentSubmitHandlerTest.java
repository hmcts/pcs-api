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
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.translateddocument.TranslatedDocumentService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@ExtendWith(MockitoExtension.class)
class UploadTranslatedDocumentSubmitHandlerTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private TranslatedDocumentService translatedDocumentService;
    @Mock
    private ConfirmationPanelBuilder confirmationPanelBuilder;

    @InjectMocks
    private UploadTranslatedDocumentSubmitHandler underTest;

    @Test
    void shouldSaveTheDocumentsAndConfirm() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(true);
        TranslatedDocumentDetails details = TranslatedDocumentDetails.builder().build();
        PCSCase caseData = PCSCase.builder().translatedDocumentDetails(details).build();
        when(confirmationPanelBuilder.buildStandardConfirmationPanel(
            "Translated document uploaded", caseData, CASE_REFERENCE)).thenReturn("<panel>");

        SubmitResponse<State> response = underTest.submit(new EventPayload<>(CASE_REFERENCE, caseData, null));

        verify(translatedDocumentService).saveTranslatedDocuments(CASE_REFERENCE, details);
        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getConfirmationBody())
            .contains("<panel>", "The translated documents have been added to the case.",
                      "A caseworker will check them and send them to the parties.",
                      "You do not need to do anything else.");
    }

    @Test
    void shouldRejectAndSaveNothingWhenFlagOff() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(false);

        SubmitResponse<State> response =
            underTest.submit(new EventPayload<>(CASE_REFERENCE, PCSCase.builder().build(), null));

        assertThat(response.getErrors()).containsExactly("Uploading a translated document is not available");
        verify(translatedDocumentService, never()).saveTranslatedDocuments(anyLong(), any());
    }
}
