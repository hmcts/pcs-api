package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

/**
 * Lists every answer in the claim, which Manage Case's own check your answers page does not, as it only lists the
 * pages visited in the current session.
 */
public class ClaimSummaryPage implements CcdPageConfiguration {

    public static final String PAGE_ID = "claimSummary";

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page(PAGE_ID)
            .pageLabel("Check your answers")
            .showCondition("claimSummaryMarkdown=\"*\"")
            .complex(PCSCase::getClaimDraftDetails)
                .readonly(ClaimDraftDetails::getClaimSummaryMarkdown, NEVER_SHOW, true)
            .done()
            .label(PAGE_ID + "-info", """
                ---
                <p class="govuk-body">Check your answers before you continue to the statement of truth.</p>""")
            .label(PAGE_ID + "-answers", "${claimSummaryMarkdown}");
    }
}
