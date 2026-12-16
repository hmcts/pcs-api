package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;

import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.RECIPIENTS;

/**
 * A tick list of recipients for each chosen pack, labelled with the pack's name. Slots with no pack are hidden.
 * The pack in each slot is set on {@link WhichPacksPage}.
 */
@AllArgsConstructor
@Component
public class ReleasePackRecipientsPage implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        var slots = pageBuilder.page("releasePackRecipients")
            .pageLabel("Who should the packs be sent to?")
            .label("releasePackRecipients-lineSeparator", "---")
            .complex(PCSCase::getReleasePackSlots);
        for (int slot = 0; slot < MAX_PACKS; slot++) {
            slots.mandatory(RECIPIENTS.get(slot), "releasePack_Pack%dName=\"*\"".formatted(slot + 1));
        }
        slots.done();
    }

}
