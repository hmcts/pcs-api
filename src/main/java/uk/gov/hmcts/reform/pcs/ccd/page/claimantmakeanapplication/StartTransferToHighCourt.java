package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;

public class StartTransferToHighCourt implements CcdPageConfiguration {

    static final String ERROR_MESSAGE =
        "You cannot apply to transfer enforcement of the possession order to the High Court online yet";

    private static final String INFO_MARKDOWN = """
        <p class="govuk-body">If you transfer enforcement of the possession order to the High Court, this means you can
        apply for a ‘writ of possession’.</p>

        <h2 class="govuk-heading-m">What you’ll need to apply</h2>
        <p class="govuk-body">You must provide a witness statement which explains why you are asking to transfer
        enforcement of the possession order to the High Court. You can either write this or upload a document.</p>
        <p class="govuk-body govuk-!-margin-bottom-1">You can also upload copies of any supporting documents that you
        think are relevant to this application. This could include:</p>
        <ul class="govuk-list govuk-list--bullet">
          <li class="govuk-!-font-size-19">the letters you must have already sent to the defendants and occupiers
          warning them that you will make this application</li>
          <li class="govuk-!-font-size-19">evidence of any loss you’re experiencing due to a delay in eviction, such
          as a mortgage statement</li>
        </ul>

        <h2 class="govuk-heading-m">Before you start</h2>
        <p class="govuk-body">Make sure that you have all of the evidence you need to apply.</p>
        <p class="govuk-body">Once you start the application, you cannot save your progress as a draft.</p>
        <p class="govuk-body">This means that if you leave the application before submitting, we will not save your
        answers so that you can return to them later.</p>

        <h2 class="govuk-heading-m">How long it takes</h2>
        <p class="govuk-body">Your application will be assessed on an urgent basis and will be considered by a
        judge.</p>

        <h2 class="govuk-heading-m">How much it will cost</h2>
        <p class="govuk-body">It will cost ${xui_genapp_StandardFee}.</p>
        """;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("startTransferToHighCourt", this::midEvent)
            .pageLabel("Transfer enforcement of the possession order to the High Court")
            .showCondition(ShowConditions.fieldEquals("xui_genapp_ApplicationType", GenAppType.TRANSFER_TO_HIGH_COURT))
            .label("cma-startTransferToHighCourt-lineSeparator", "---")
            .label("cma-startTransferToHighCourt-info", INFO_MARKDOWN);
    }


    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> before) {

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errorMessageOverride(ERROR_MESSAGE)
            .build();
    }

}
