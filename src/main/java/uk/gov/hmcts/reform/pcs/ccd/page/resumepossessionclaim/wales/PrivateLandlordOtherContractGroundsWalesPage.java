package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.WALES;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;

/**
 * The five grounds a private landlord is offered on an occupation contract of type "Other", in place of the
 * standard contract grounds.
 */
@Component
public class PrivateLandlordOtherContractGroundsWalesPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "privateLandlordOtherContractGroundsWales";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("What are your grounds for possession?")
            .showCondition(and(WALES, "showPrivateLandlordOtherContractGroundsWales=\"Yes\""))
            .complex(PCSCase::getPrivateLandlordClaim)
                .readonly(PrivateLandlordClaim::getShowPrivateLandlordOtherContractReasonsWales, NEVER_SHOW, true)
            .done()
            .label(PAGE_ID + "-info", """
                ---
                <p class="govuk-body">You may have already given the defendants notice of your intention to begin
                possession proceedings. If you have, you should have written the grounds you’re making your claim
                under. You should select these grounds here and select any extra grounds you’d like to add to your
                claim, if you need to.</p>
                <p class="govuk-body">
                  <a href="https://www.gov.wales/understanding-possession-action-process-guidance-tenants-contract-holders-html" class="govuk-link" rel="noreferrer noopener" target="_blank">More information about possession grounds (opens in new tab)</a>.
                </p>
                """)
            .complex(PCSCase::getPrivateLandlordClaim)
                .mandatory(PrivateLandlordClaim::getPrivateLandlordOtherContractGroundsWales)
            .done()
            .label(PAGE_ID + "-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        Set<IntroductoryDemotedOrOtherGrounds> grounds =
            caseData.privateLandlordClaim().getPrivateLandlordOtherContractGroundsWales();
        if (grounds == null || grounds.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride("Please select at least one ground")
                .build();
        }

        boolean groundNeedingReason = grounds.stream()
            .anyMatch(ground -> ground != IntroductoryDemotedOrOtherGrounds.RENT_ARREARS);
        caseData.privateLandlordClaim()
            .setShowPrivateLandlordOtherContractReasonsWales(YesOrNo.from(groundNeedingReason));
        // The standard contract reasons and antisocial behaviour pages are not asked on this route.
        caseData.setShowReasonsForGroundsPageWales(YesOrNo.NO);
        caseData.setShowASBQuestionsPageWales(YesOrNo.NO);

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

}
