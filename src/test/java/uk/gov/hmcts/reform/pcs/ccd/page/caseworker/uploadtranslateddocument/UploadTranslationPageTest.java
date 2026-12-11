package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@ExtendWith(MockitoExtension.class)
class UploadTranslationPageTest extends BasePageTest {

    @Mock
    private FeatureToggleService featureToggleService;

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(true);
        setPageUnderTest(new UploadTranslationPage(
            new UploadTranslationValidator(), new TextAreaValidationService(), featureToggleService));
    }

    @Test
    void shouldRejectWhenFlagOff() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(false);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(emptyMainClaim());

        assertThat(response.getErrorMessageOverride()).isEqualTo("Uploading a translated document is not available");
    }

    @Test
    void shouldReturnTheValidationErrors() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(emptyMainClaim());

        assertThat(response.getErrorMessageOverride()).isEqualTo(String.join("\n",
            UploadTranslationValidator.DOCUMENT_REQUIRED,
            UploadTranslationValidator.LANGUAGE_REQUIRED,
            UploadTranslationValidator.WHAT_TRANSLATED_REQUIRED));
    }

    private static PCSCase emptyMainClaim() {
        return PCSCase.builder()
            .translatedDocumentDetails(TranslatedDocumentDetails.builder()
                .relatesToKind(TranslationRelatesToKind.MAIN_CLAIM)
                .build())
            .build();
    }
}
