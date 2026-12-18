package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.RECIPIENTS;

/**
 * A tick list of recipients for each chosen pack, under a heading with the pack's name. Slots with no pack are hidden.
 * The pack in each slot is set on {@link WhichPacksPage}.
 */
@AllArgsConstructor
@Component
public class ReleasePackRecipientsPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        var page = pageBuilder.page("releasePackRecipients")
            .pageLabel("Who should the packs be sent to?")
            .label("releasePackRecipients-lineSeparator", "---");
        for (int slot = 0; slot < MAX_PACKS; slot++) {
            int number = slot + 1;
            String packChosen = "releasePack_Pack%dName=\"*\"".formatted(number);
            // ExUI shows a tick list's own label as small plain text, so the pack's name also goes in a heading.
            page.label("releasePackRecipients-pack%dHeading".formatted(number), heading(number), packChosen)
                .complex(PCSCase::getReleasePackSlots)
                .mandatory(RECIPIENTS.get(slot), packChosen)
                .done();
        }
    }

    static String heading(int number) {
        return "<h2 class=\"govuk-heading-m govuk-!-margin-bottom-2\">${releasePack_Pack%dName}</h2>".formatted(number);
    }

}
