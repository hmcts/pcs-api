package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.WhyMakingApplication.ERROR_MESSAGE;

class WhyMakingApplicationTest extends BasePageTest {

    @BeforeEach
    void setUp() {
        setPageUnderTest(new WhyMakingApplication());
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
    void shouldBlockTheJourneyUntilTheTransferScreensExist() {
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(PCSCase.builder().build());

        assertThat(response.getErrorMessageOverride()).isEqualTo(ERROR_MESSAGE);
    }

}
