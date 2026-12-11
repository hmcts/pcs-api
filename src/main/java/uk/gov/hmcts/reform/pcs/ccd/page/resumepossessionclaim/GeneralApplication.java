package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.page.CommonPageContent;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagNotEnabled;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagsEnabled;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM;

public class GeneralApplication implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
                .page("generalApplication")
                .pageLabel("Applications")
                .label("generalApplication-info",
                        """
                  ---
                  <section tabindex="0">
                    <p class="govuk-body">
                    If you need to ask the court for something before your case can be given
                    a hearing date or sent to the defendants, you’ll need to make an application.
                    </p>
                    <p class="govuk-body">
                    Applications could include:
                    </p>

                    <ul class="govuk-list govuk-list--bullet">
                        <li class="govuk-!-font-size-19">permission to make your claim</li>
                        <li class="govuk-!-font-size-19">permission to send papers to a defendant
                          outside England or Wales
                        </li>
                        <li class="govuk-!-font-size-19">a request for a hearing without notifying the defendants</li>
                    </ul>

                    <p class="govuk-body">
                    After you submit and pay for your claim, you’ll have 24 hours to make your application.
                    If you do it any later, a hearing date might be scheduled automatically and your application
                    will be considered by the court separately. It might not be considered or listed before the
                    scheduled first hearing date.
                    </p>

                    <p class="govuk-body">
                    If you’re not sure whether you need to make an application as part of your claim,
                    you should get legal advice.
                    </p>
                  </section>

                  """,
                        featureFlagNotEnabled(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM))
                .label("generalApplication-infoPrivateLandlord",
                        """
                  ---
                  <section tabindex="0">
                    <p class="govuk-body">
                    After you submit a claim, the court will usually schedule a possession hearing automatically.
                    </p>
                    <p class="govuk-body">
                    If you need to ask the court for something before it schedules a hearing, you must make
                    a general application immediately after you submit this claim.
                    </p>
                    <p class="govuk-body">
                    Examples of a general application include:
                    </p>

                    <ul class="govuk-list govuk-list--bullet">
                        <li class="govuk-!-font-size-19">asking for permission to make your claim</li>
                        <li class="govuk-!-font-size-19">asking for permission to send details of this claim to a
                          defendant outside England or Wales
                        </li>
                        <li class="govuk-!-font-size-19">asking for a hearing that the defendants will not be aware of
                        </li>
                    </ul>

                    <p class="govuk-body">
                    You must make a general application within 24 hours of submitting this claim.
                    </p>
                    <p class="govuk-body">
                    If you apply later than this, the court might schedule a hearing before it considers your
                    application. It might not be considered until after the hearing.
                    </p>
                  </section>

                  """,
                        featureFlagsEnabled(LR_PRIVATE_LANDLORD_MAKE_A_CLAIM))
                .mandatory(PCSCase::getApplicationWithClaim)
            .label("generalApplication-saveAndReturn", CommonPageContent.SAVE_AND_RETURN);
    }
}
