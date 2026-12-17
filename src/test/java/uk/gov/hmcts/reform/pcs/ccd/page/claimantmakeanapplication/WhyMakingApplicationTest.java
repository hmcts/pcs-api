package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.StatementMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.WhyMakingApplication.ERROR_MESSAGE;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.ADDITIONAL_DOCUMENT_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.DISALLOWED_FILE_TYPE_ERROR;

class WhyMakingApplicationTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new WhyMakingApplication(DocumentTestData.restrictionEnabledFileUploadValidationService()));
    }

    @Test
    void shouldShowOnlyForTransferToHighCourt() {
        assertThat(event.getFields().getPageShowConditions())
            .containsEntry("whyMakingApplication", "xui_genapp_ApplicationType=\"TRANSFER_TO_HIGH_COURT\"");
    }

    @Test
    void shouldExplainTheWaysToGiveTheStatementBeforeTheQuestion() {

        var fieldIds = event.getFields().getFields().stream().map(field -> field.build().getId()).toList();

        assertThat(fieldIds).containsSubsequence("cma-whyMakingApplication-info", "xui_genapp_StatementMethod");
    }

    @Test
    void shouldAskHowTheClaimantWantsToGiveTheirStatement() {

        var fields = event.getFields().getFields().stream().map(Field.FieldBuilder::build).toList();

        assertThat(fields)
            .filteredOn(field -> "xui_genapp_StatementMethod".equals(field.getId()))
            .singleElement()
            .satisfies(field -> {
                assertThat(field.getPage()).isEqualTo("whyMakingApplication");
                assertThat(field.getContext()).isEqualTo(DisplayContext.Mandatory);
            });
    }

    @Test
    void shouldRequireTheStatementWhenTheClaimantWritesAStatement() {

        var fields = event.getFields().getFields().stream().map(Field.FieldBuilder::build).toList();

        assertThat(fields)
            .filteredOn(field -> "xui_genapp_TransferStatement".equals(field.getId()))
            .singleElement()
            .satisfies(field -> {
                assertThat(field.getPage()).isEqualTo("whyMakingApplication");
                assertThat(field.getContext()).isEqualTo(DisplayContext.Mandatory);
                assertThat(field.getShowCondition()).isEqualTo("xui_genapp_StatementMethod=\"WRITE_STATEMENT\"");
            });
    }

    @Test
    void shouldAlwaysRequireTheDraftOrderAfterTheStatementOptions() {

        var fields = event.getFields().getFields().stream().map(Field.FieldBuilder::build).toList();

        assertThat(fields)
            .filteredOn(field -> "xui_genapp_TransferDraftOrder".equals(field.getId()))
            .singleElement()
            .satisfies(field -> {
                assertThat(field.getPage()).isEqualTo("whyMakingApplication");
                assertThat(field.getContext()).isEqualTo(DisplayContext.Mandatory);
                assertThat(field.getShowCondition()).isNull();
            });
        assertThat(fields.stream().map(Field::getId).toList())
            .containsSubsequence("genAppStatementDocuments", "xui_genapp_TransferDraftOrder");
    }

    @Test
    void shouldShowTheDocumentUploadWhenTheClaimantUploadsAStatement() {

        var fields = event.getFields().getFields().stream().map(Field.FieldBuilder::build).toList();

        assertThat(fields)
            .filteredOn(field -> "genAppStatementDocuments".equals(field.getId()))
            .singleElement()
            .satisfies(field -> {
                assertThat(field.getPage()).isEqualTo("whyMakingApplication");
                assertThat(field.getShowCondition()).isEqualTo("xui_genapp_StatementMethod=\"UPLOAD_STATEMENT\"");
            });
    }

    @Test
    void shouldHaveTheLegislativeCountryToPickTheEnglandOrWalesDocumentTypes() {

        var fields = event.getFields().getFields().stream().map(Field.FieldBuilder::build).toList();

        assertThat(fields)
            .filteredOn(field -> "legislativeCountry".equals(field.getId()))
            .singleElement()
            .satisfies(field -> {
                assertThat(field.getContext()).isEqualTo(DisplayContext.ReadOnly);
                assertThat(field.getShowCondition()).isEqualTo(ShowConditions.NEVER_SHOW);
            });
    }

    @Test
    @DisplayName("Blocks the flow when the claimant writes a statement")
    void whenClaimantWritesAStatementThenTheJourneyIsBlocked() {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(caseData(StatementMethod.WRITE_STATEMENT, null));

        assertThat(response.getErrorMessageOverride()).isEqualTo(ERROR_MESSAGE);
        assertThat(response.getErrors()).isNull();
    }

    @Test
    @DisplayName("Requires a file when uploading a statement is selected")
    void whenNoDocumentIsUploadedThenADocumentIsRequired() {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(caseData(StatementMethod.UPLOAD_STATEMENT, null));

        assertThat(response.getErrors()).containsExactly(ADDITIONAL_DOCUMENT_REQUIRED);
        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    @DisplayName("Rejects a disallowed file type")
    void whenADisallowedFileIsUploadedThenTheFileTypeIsRejected() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(
            caseData(StatementMethod.UPLOAD_STATEMENT,
                     DocumentTestData.additionalDocumentsWithFilenames("statement.exe")));

        assertThat(response.getErrors()).contains(DISALLOWED_FILE_TYPE_ERROR);
        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    @DisplayName("Blocks the journey when the uploaded statement is valid")
    void whenAValidStatementIsUploadedThenTheJourneyIsBlocked() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(
            caseData(StatementMethod.UPLOAD_STATEMENT,
                     DocumentTestData.additionalDocumentsWithFilenames("statement.pdf")));

        assertThat(response.getErrors()).isNull();
        assertThat(response.getErrorMessageOverride()).isEqualTo(ERROR_MESSAGE);
    }

    private static PCSCase caseData(StatementMethod statementMethod,
                                    List<ListValue<AdditionalDocument>> documents) {
        return PCSCase.builder()
            .xuiGenAppRequest(XuiGenAppRequest.builder().statementMethod(statementMethod).build())
            .genAppStatementDocuments(documents)
            .build();
    }

}
