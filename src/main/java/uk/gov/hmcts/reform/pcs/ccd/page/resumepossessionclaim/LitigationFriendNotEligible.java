package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagsEnabled;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.fieldEquals;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM;

public class LitigationFriendNotEligible implements CcdPageConfiguration {

    public static final String PAGE_ID = "litigationFriendNotEligible";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID, this::midEvent)
            .pageLabel("You cannot use this online service")
            .showCondition(and(
                featureFlagsEnabled(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM),
                fieldEquals("claimMadeFor", ClaimMadeFor.LITIGATION_FRIEND)
            ))
            .label(PAGE_ID + "-info", """
                ---
                <p class="govuk-body">
                You cannot make a claim as a litigation friend using this service yet.
                </p>

                <p class="govuk-body">
                Use <a href="https://www.gov.uk/government/publications/form-n5-claim-form-for-possession-of-property"
                    rel="noreferrer noopener"
                    target="_blank"
                    class="govuk-link">form N5 (opens in new tab)</a> to make your claim instead.
                </p>

                <div class="govuk-warning-text" role="alert" aria-labelledby="warning-message">
                  <span class="govuk-warning-text__icon" aria-hidden="true">!</span>
                  <strong class="govuk-warning-text__text">
                    <span class="govuk-warning-text__assistive">Warning</span>
                    <span id="warning-message">
                      To exit to the case list, select ‘Cancel’
                    </span>
                  </strong>
                </div>
                """);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errorMessageOverride("You cannot use this online service")
            .build();
    }

}
