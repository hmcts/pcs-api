package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;

/**
 * Where court staff will choose who each released pack goes to. The recipients will be added later in HDPI-9031.
 */
@AllArgsConstructor
@Component
public class ReleasePackRecipientsPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page("releasePackRecipients")
            .pageLabel("Who should the packs be sent to?")
            .label("releasePackRecipients-lineSeparator", "---");
    }

}
