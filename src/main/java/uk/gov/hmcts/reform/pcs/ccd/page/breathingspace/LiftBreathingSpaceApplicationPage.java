package uk.gov.hmcts.reform.pcs.ccd.page.breathingspace;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.breathingspace.BreathingSpaceDetails;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

@Component
public class LiftBreathingSpaceApplicationPage implements CcdPageConfiguration {

    private static final String APP_TYPE_LABEL = """
        <h3 class="govuk-heading-m govuk-!-font-size-19 govuk-!-margin-bottom-1">
            Which type of breathing space is it?
        </h3>
        <p class="govuk-body govuk-!-font-size-19">${breathingSpace_TypeDisplay}</p>
        """;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("liftBreathingSpaceApplication")
            .label("liftBreathingSpaceApplication-lineSeparator", "---")
            .complex(PCSCase::getBreathingSpaceDetails)
            .readonly(BreathingSpaceDetails::getTypeDisplay, NEVER_SHOW)
            .done()
            .label("liftBreathingSpaceApplication-type", APP_TYPE_LABEL);
    }

}
