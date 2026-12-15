package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;

//TODO: placeholder for testing, to be completed in HDPI-9719
public class WhyMakingApplication implements CcdPageConfiguration {

    static final String ERROR_MESSAGE =
        "You cannot apply to transfer enforcement of the possession order to the High Court online yet";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("whyMakingApplication", this::midEvent)
            .pageLabel("Why are you making this application?")
            .showCondition(ShowConditions.fieldEquals("xui_genapp_ApplicationType", GenAppType.TRANSFER_TO_HIGH_COURT))
            .label("cma-whyMakingApplication-lineSeparator", "---")
            .complex(PCSCase::getXuiGenAppRequest)
            .mandatory(XuiGenAppRequest::getStatementMethod)
            .done();
    }


    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> before) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errorMessageOverride(ERROR_MESSAGE)
            .build();
    }

}
