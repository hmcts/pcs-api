package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

/**
 * Lists the packs bulk print is holding back, for court staff to choose which to release.
 */
@AllArgsConstructor
@Component
public class WhichPacksPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page("releasePackWhichPacks")
            .pageLabel("Manually notify packs")
            .label("releasePackWhichPacks-lineSeparator", "---")
            .mandatory(PCSCase::getReleasePackSelection, null, null,
                       "Which packs do you want to release?", "Select all that apply");
    }

}
