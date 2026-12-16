package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack.ReleasePackRecipientsPage;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack.WhichPacksPage;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackFinder;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.and;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagsEnabled;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.releasePack;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_PACK;

/**
 * Lets court staff release packs that bulk print is holding back, for example for translation.
 * Shown only while something is held. Choosing recipients and sending comes later with HDPI-9031 and HDPI-9043.
 */
@Component
@AllArgsConstructor
public class ReleasePack implements CCDConfig<PCSCase, State, UserRole> {

    static final String NOT_AVAILABLE = "Releasing packs is not available";

    private final PcsCaseService pcsCaseService;
    private final HeldPackFinder heldPackFinder;
    private final FeatureToggleService featureToggleService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        Event.EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(releasePack.name(), this::submit, this::start)
            .forStates(
                State.CASE_ISSUED,
                State.CASE_PROGRESSION,
                State.JUDICIAL_REFERRAL,
                State.HEARING_READINESS,
                State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
                State.BREATHING_SPACE,
                State.DECISION_OUTCOME,
                State.CASE_STAYED,
                State.ALL_FINAL_ORDERS_ISSUED
            )
            .name("Release Pack")
            .showCondition(and(featureFlagsEnabled(RELEASE_PACK), "hasHeldPacks=\"Yes\""))
            .grant(Permission.CRUD, CASEWORKER_ROLES)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .showSummary()
            .endButtonLabel("Submit");

        new PageBuilder(eventBuilder)
            .add(new WhichPacksPage())
            .add(new ReleasePackRecipientsPage());
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        // The show condition only hides the event in XUI, so the handlers check the flag too.
        if (!featureToggleService.isEnabled(RELEASE_PACK)) {
            throw new CaseAccessException(NOT_AVAILABLE);
        }
        PCSCase pcsCase = eventPayload.caseData();
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(eventPayload.caseReference());

        List<DynamicStringListElement> heldPacks = heldPackFinder.findHeldPacks(pcsCaseEntity).stream()
            .map(heldPack -> DynamicStringListElement.builder()
                .code(heldPack.code())
                .label(heldPack.label())
                .build())
            .toList();
        if (heldPacks.isEmpty()) { // SPIKE ONLY: fake packs, no document store locally
            heldPacks = List.of(
                DynamicStringListElement.builder().code("claim").label("Claim pack").build(),
                DynamicStringListElement.builder().code("ga2").label("General application (GA2)").build(),
                DynamicStringListElement.builder().code("cc1").label("Counterclaim (CC1)").build());
        }

        pcsCase.setReleasePackSelection(DynamicMultiSelectStringList.builder()
                                            .value(new ArrayList<>())
                                            .listItems(heldPacks)
                                            .build());
        return pcsCase;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (!featureToggleService.isEnabled(RELEASE_PACK)) {
            return SubmitResponse.<State>builder().errors(List.of(NOT_AVAILABLE)).build();
        }
        return SubmitResponse.defaultResponse();
    }
}
