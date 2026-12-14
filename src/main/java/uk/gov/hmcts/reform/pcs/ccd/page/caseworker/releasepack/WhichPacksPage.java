package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

/**
 * Lists the packs bulk print is holding back, for court staff to choose which to release.
 */
@AllArgsConstructor
@Component
public class WhichPacksPage implements CcdPageConfiguration {

    // Wording and warning from the prototype's screen 01 (manually-notify-packs, iteration 4).
    static final String INTRO_MARKDOWN = """
        <p class="govuk-body">
        Use this event to release packs related to the case, including claim packs, applications, responses,
        counterclaims and orders. Select the packs you want to send and the recipients who should receive them.
        </p>

        <div class="govuk-warning-text">
          <span class="govuk-warning-text__icon" aria-hidden="true">!</span>
          <strong class="govuk-warning-text__text">
            <span class="govuk-visually-hidden">Warning</span>
            Releasing packs will notify the recipients you select, digitally or by post.
          </strong>
        </div>
        """;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page("releasePackWhichPacks")
            .pageLabel("Manually notify packs")
            .label("releasePackWhichPacks-lineSeparator", "---")
            .label("releasePackWhichPacks-intro", INTRO_MARKDOWN)
            .mandatory(PCSCase::getReleasePackSelection, null, null,
                       "Which packs do you want to release?", "Select all that apply")
            .readonly(PCSCase::getHasHeldPacks, NEVER_SHOW, true);
    }

}
