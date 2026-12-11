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
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.UPLOAD_TRANSLATED_DOCUMENT;

@ExtendWith(MockitoExtension.class)
class TranslationRelatesToPageTest extends BasePageTest {

    private static final DynamicStringListElement MAIN_CLAIM = DynamicStringListElement.builder()
        .code("MAIN_CLAIM").label("Main claim - submitted 20 January 2026").build();
    private static final DynamicStringListElement OTHER = DynamicStringListElement.builder()
        .code("OTHER").label("Other").build();
    private static final DynamicStringListElement GEN_APP = DynamicStringListElement.builder()
        .code("GEN_APP:7a1b").label("General Application GA1 - Claimant 1 - submitted 3 March 2026").build();

    @Mock
    private FeatureToggleService featureToggleService;

    @BeforeEach
    void setUp() {
        lenient().when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(true);
        setPageUnderTest(new TranslationRelatesToPage(new TextAreaValidationService(), featureToggleService));
    }

    @Test
    void shouldRejectWhenFlagOff() {
        when(featureToggleService.isEnabled(UPLOAD_TRANSLATED_DOCUMENT)).thenReturn(false);

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(MAIN_CLAIM, null));

        assertThat(response.getErrorMessageOverride()).isEqualTo("Uploading a translated document is not available");
    }

    @Test
    void shouldErrorWhenNothingSelected() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(null, null));

        assertThat(response.getErrorMessageOverride()).isEqualTo("Select what the translation relates to");
    }

    @Test
    void shouldErrorWhenDetailsMissing() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(PCSCase.builder().build());

        assertThat(response.getErrorMessageOverride()).isEqualTo("Select what the translation relates to");
    }

    @Test
    void shouldPassWhenMainClaimSelected() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(MAIN_CLAIM, null));

        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    void shouldErrorWhenOtherSelectedWithoutDocumentType() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(OTHER, "  "));

        assertThat(response.getErrorMessageOverride()).isEqualTo("Enter the type of document");
    }

    @Test
    void shouldErrorWhenOtherDocumentTypeOver75Characters() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(OTHER, "a".repeat(76)));

        assertThat(response.getErrorMessageOverride())
            .isEqualTo("In ‘Other’, you have entered more than the maximum number of characters (75)");
    }

    @Test
    void shouldPassWhenOtherDocumentTypeIs75Characters() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(OTHER, "a".repeat(75)));

        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    void shouldIgnoreLeftoverOtherTextWhenAnotherOptionSelected() {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(caseWith(MAIN_CLAIM, "a".repeat(100)));

        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    void shouldSetKindAndSummaryForMainClaim() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(MAIN_CLAIM, null));

        TranslatedDocumentDetails details = response.getData().getTranslatedDocumentDetails();
        assertThat(details.getRelatesToKind()).isEqualTo(TranslationRelatesToKind.MAIN_CLAIM);
        assertThat(details.getRelatesToSummary()).isEqualTo("Main claim - submitted 20 January 2026");
    }

    @Test
    void shouldSetKindAndSummaryForGenApp() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(GEN_APP, null));

        TranslatedDocumentDetails details = response.getData().getTranslatedDocumentDetails();
        assertThat(details.getRelatesToKind()).isEqualTo(TranslationRelatesToKind.GEN_APP);
        assertThat(details.getRelatesToSummary())
            .isEqualTo("General Application GA1 - Claimant 1 - submitted 3 March 2026");
    }

    @Test
    void shouldNameTheTypedDocumentTypeForOther() {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(caseWith(OTHER, "  rent statement "));

        TranslatedDocumentDetails details = response.getData().getTranslatedDocumentDetails();
        assertThat(details.getRelatesToKind()).isEqualTo(TranslationRelatesToKind.OTHER);
        assertThat(details.getRelatesToSummary()).isEqualTo("Other - rent statement");
    }

    @Test
    void shouldTakeTheSummaryFromTheListWhenOnlyTheCodeComesBack() {
        DynamicStringListElement codeOnly = DynamicStringListElement.builder().code("GEN_APP:7a1b").build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(codeOnly, null));

        assertThat(response.getData().getTranslatedDocumentDetails().getRelatesToSummary())
            .isEqualTo(GEN_APP.getLabel());
    }

    @Test
    void shouldNotSetKindWhenValidationFails() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(OTHER, " "));

        assertThat(response.getData().getTranslatedDocumentDetails().getRelatesToKind()).isNull();
    }

    private static PCSCase caseWith(DynamicStringListElement selected, String otherDocumentType) {
        DynamicStringList relatesTo = DynamicStringList.builder()
            .value(selected)
            .listItems(List.of(MAIN_CLAIM, GEN_APP, OTHER))
            .build();
        return PCSCase.builder()
            .translatedDocumentDetails(TranslatedDocumentDetails.builder()
                .relatesTo(relatesTo)
                .otherDocumentType(otherDocumentType)
                .build())
            .build();
    }
}
