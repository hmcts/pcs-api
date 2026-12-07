package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.uploadtranslateddocument;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslatedDocumentDetails;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TranslationRelatesToPageTest extends BasePageTest {

    private static final DynamicStringListElement MAIN_CLAIM = DynamicStringListElement.builder()
        .code("MAIN_CLAIM").label("Main claim - submitted 20 January 2026").build();
    private static final DynamicStringListElement OTHER = DynamicStringListElement.builder()
        .code("OTHER").label("Other").build();

    @BeforeEach
    void setUp() {
        setPageUnderTest(new TranslationRelatesToPage(new TextAreaValidationService()));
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

    private static PCSCase caseWith(DynamicStringListElement selected, String otherDocumentType) {
        DynamicStringList relatesTo = DynamicStringList.builder()
            .value(selected)
            .listItems(List.of(MAIN_CLAIM, OTHER))
            .build();
        return PCSCase.builder()
            .translatedDocumentDetails(TranslatedDocumentDetails.builder()
                .relatesTo(relatesTo)
                .otherDocumentType(otherDocumentType)
                .build())
            .build();
    }
}
