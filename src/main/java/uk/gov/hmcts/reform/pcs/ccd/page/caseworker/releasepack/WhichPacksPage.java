package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import lombok.AllArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.releasepack.ReleasePackRecipientService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.releasepack.ReleasePack.NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.PACK_CODES;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.PACK_NAMES;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_PACK;

/**
 * Lists the packs bulk print is holding back, for court staff to choose which to release.
 */
@AllArgsConstructor
public class WhichPacksPage implements CcdPageConfiguration {

    static final String TOO_MANY_PACKS = "You can only release the first " + MAX_PACKS
        + " packs in the list. Release the others once these have been sent.";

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

    private final PcsCaseService pcsCaseService;
    private final ReleasePackRecipientService recipientService;
    private final FeatureToggleService featureToggleService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        var page = pageBuilder.page("releasePackWhichPacks", this::midEvent)
            .pageLabel("Which packs do you want to release?")
            .label("releasePackWhichPacks-lineSeparator", "---")
            .label("releasePackWhichPacks-intro", INTRO_MARKDOWN)
            .mandatory(PCSCase::getReleasePackSelection, null, null,
                       "Packs to release", "Select all that apply")
            .readonly(PCSCase::getHasHeldPacks, NEVER_SHOW, true);

        // The packs in each recipient slot sit on this page, so the mid-event can tell which slots already hold their
        // pack and leave the recipients ticked there as they are.
        var slots = page.complex(PCSCase::getReleasePackSlots);
        for (int slot = 0; slot < MAX_PACKS; slot++) {
            slots
                .readonly(PACK_CODES.get(slot), NEVER_SHOW, true)
                .readonly(PACK_NAMES.get(slot), NEVER_SHOW, true);
        }
        slots.done();
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        // The show condition only hides the event in XUI, so the handlers check the flag too.
        if (!featureToggleService.isEnabled(RELEASE_PACK)) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errors(List.of(NOT_AVAILABLE))
                .build();
        }
        PCSCase pcsCase = details.getData();
        List<DynamicStringListElement> heldPacks = pcsCase.getReleasePackSelection().getListItems();
        List<DynamicStringListElement> selectedPacks = pcsCase.getReleasePackSelection().getValue();
        if (!recipientService.fitsInSlots(heldPacks, selectedPacks)) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errors(List.of(TOO_MANY_PACKS))
                .build();
        }
        List<DynamicStringListElement> recipients =
            recipientService.recipients(pcsCaseService.loadCase(details.getId()).getMainClaim());
        pcsCase.setReleasePackSlots(
            recipientService.slots(heldPacks, selectedPacks, pcsCase.getReleasePackSlots(), recipients));
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(pcsCase).build();
    }
}
