package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackRecipients;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import java.util.ArrayList;
import java.util.List;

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
        pageBuilder.page("releasePackWhichPacks", this::midEvent)
            .pageLabel("Manually notify packs")
            .label("releasePackWhichPacks-lineSeparator", "---")
            .label("releasePackWhichPacks-intro", INTRO_MARKDOWN)
            .mandatory(PCSCase::getReleasePackSelection, null, null,
                       "Which packs do you want to release?", "Select all that apply")
            .readonly(PCSCase::getHasHeldPacks, NEVER_SHOW, true);
    }


    // SPIKE ONLY: fake parties, every one ticked.
    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase pcsCase = details.getData();
        List<DynamicStringListElement> parties = List.of(
            DynamicStringListElement.builder().code("p1").label("Treetops Housing (Claimant)").build(),
            DynamicStringListElement.builder().code("p2").label("Billy Wright (Defendant)").build());
        List<ListValue<ReleasePackRecipients>> sections = new ArrayList<>();
        for (DynamicStringListElement pack : pcsCase.getReleasePackSelection().getValue()) {
            sections.add(ListValue.<ReleasePackRecipients>builder()
                .value(ReleasePackRecipients.builder()
                    .packCode(pack.getCode())
                    .packName(pack.getLabel())
                    .recipients(DynamicMultiSelectStringList.builder()
                        .value(new ArrayList<>(parties))
                        .listItems(parties)
                        .build())
                    .build())
                .build());
        }
        pcsCase.setReleasePackRecipients(sections);
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(pcsCase).build();
    }
}
