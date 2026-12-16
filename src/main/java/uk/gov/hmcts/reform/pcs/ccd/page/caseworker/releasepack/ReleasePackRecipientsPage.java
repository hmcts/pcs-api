package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackRecipients;

/**
 * SPIKE: one section per selected pack, each with a tick list of recipients.
 */
@AllArgsConstructor
@Component
public class ReleasePackRecipientsPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page("releasePackRecipients")
            .pageLabel("Who should the packs be sent to?")
            .label("releasePackRecipients-lineSeparator", "---")
            .list(PCSCase::getReleasePackRecipients)
                .readonly(ReleasePackRecipients::getPackCode, ShowConditions.NEVER_SHOW)
                .readonly(ReleasePackRecipients::getPackName)
                .mandatory(ReleasePackRecipients::getRecipients)
            .done();
    }

}
