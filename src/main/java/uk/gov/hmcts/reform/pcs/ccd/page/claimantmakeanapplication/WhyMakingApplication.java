package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.StatementMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;

//TODO: placeholder for testing, to be completed in HDPI-9719
public class WhyMakingApplication implements CcdPageConfiguration {

    static final String ERROR_MESSAGE =
        "You cannot apply to transfer enforcement of the possession order to the High Court online yet";

    private static final String INFO_MARKDOWN = """
        <p class="govuk-body govuk-!-margin-bottom-1">You can explain your reasons for making this application by
        either:</p>
        <ul class="govuk-list govuk-list--bullet">
          <li class="govuk-!-font-size-19">writing a statement</li>
          <li class="govuk-!-font-size-19">uploading a witness statement you’ve already prepared</li>
        </ul>
        <p class="govuk-body">You will also be able to upload any documents that support your reasons later on.</p>
        """;

    private static final String WRITE_STATEMENT_SELECTED =
        ShowConditions.fieldEquals("xui_genapp_StatementMethod", StatementMethod.WRITE_STATEMENT);
    private static final String UPLOAD_STATEMENT_SELECTED =
        ShowConditions.fieldEquals("xui_genapp_StatementMethod", StatementMethod.UPLOAD_STATEMENT);

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("whyMakingApplication", this::midEvent)
            .pageLabel("Why are you making this application?")
            .showCondition(ShowConditions.fieldEquals("xui_genapp_ApplicationType", GenAppType.TRANSFER_TO_HIGH_COURT))
            .label("cma-whyMakingApplication-lineSeparator", "---")
            .label("cma-whyMakingApplication-info", INFO_MARKDOWN)
            .readonly(PCSCase::getLegislativeCountry, ShowConditions.NEVER_SHOW, true)
            .complex(PCSCase::getXuiGenAppRequest)
            .mandatory(XuiGenAppRequest::getStatementMethod)
            .mandatory(XuiGenAppRequest::getTransferStatement, WRITE_STATEMENT_SELECTED)
            .done()
            .list(PCSCase::getGenAppStatementDocuments, UPLOAD_STATEMENT_SELECTED)
                .readonly(AdditionalDocument::getDocumentType, ShowConditions.NEVER_SHOW, true)
                .mandatory(AdditionalDocument::getDocumentTypeEngland,
                           ShowConditions.or(ShowConditions.ENGLAND, "documentTypeEngland=\"*\""))
                .mandatory(AdditionalDocument::getDocumentTypeWales,
                           ShowConditions.or(ShowConditions.WALES, "documentTypeWales=\"*\""))
                .mandatory(AdditionalDocument::getDocument)
                .done()
            .complex(PCSCase::getXuiGenAppRequest)
            .mandatory(XuiGenAppRequest::getTransferDraftOrder)
            .done();
    }


    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> before) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errorMessageOverride(ERROR_MESSAGE)
            .build();
    }

}
