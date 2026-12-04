package uk.gov.hmcts.reform.pcs.ccd.event.hearing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventMetadata;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.CaseLocation;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.hearing.ManageHearingOption;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.managehearing.ManageHearingConfigurer;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticeScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingReadiness;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService;
import uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingService.HearingUpdate;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.WelshLanguageUnit;
import uk.gov.hmcts.reform.pcs.exception.CaseDataValidationException;
import uk.gov.hmcts.reform.pcs.exception.HearingNotFoundException;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.manageHearing;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASEWORKER_EVENTS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASE_MANAGEMENT_R2;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_3;

@Component
@Slf4j
public class ManageHearing implements CCDConfig<PCSCase, State, UserRole> {

    private static final String HEARING_LOCATION_NOT_FOUND = "Unable to find hearing location";

    private final ManageHearingConfigurer manageHearingConfigurer;
    private final HearingService hearingService;
    private final LocationReferenceService locationReferenceService;
    private final PcsCaseService pcsCaseService;
    private final ConfirmationBodyRenderer confirmationBodyRenderer;
    private final HearingNoticeScheduler hearingNoticeScheduler;
    private final HearingReadiness hearingReadiness;
    private final FeatureToggleService featureToggleService;
    private final WelshLanguageUnit welshLanguageUnit;

    public ManageHearing(ManageHearingConfigurer manageHearingConfigurer,
                         HearingService hearingService,
                         LocationReferenceService locationReferenceService,
                         PcsCaseService pcsCaseService,
                         ConfirmationBodyRenderer confirmationBodyRenderer,
                         HearingNoticeScheduler hearingNoticeScheduler,
                         HearingReadiness hearingReadiness,
                         FeatureToggleService featureToggleService,
                         WelshLanguageUnit welshLanguageUnit) {

        this.manageHearingConfigurer = manageHearingConfigurer;
        this.hearingService = hearingService;
        this.locationReferenceService = locationReferenceService;
        this.pcsCaseService = pcsCaseService;
        this.confirmationBodyRenderer = confirmationBodyRenderer;
        this.hearingNoticeScheduler = hearingNoticeScheduler;
        this.hearingReadiness = hearingReadiness;
        this.featureToggleService = featureToggleService;
        this.welshLanguageUnit = welshLanguageUnit;
    }

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        Event.EventBuilder<PCSCase, UserRole, State> eventBuilder =
            configBuilder.decentralisedEvent(manageHearing.name(), this::submit, this::start)
                .forStates(EventStates.manageHearing())
                .nonConcurrent()
                .name("Manage hearing")
                .showCondition(ShowConditions.featureFlagsEnabled(RELEASE_1_DOT_3, CASEWORKER_EVENTS))
                .grant(Permission.CRUD, CASEWORKER_ROLES)
                .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
                .showSummary()
                .endButtonLabel("Submit");

        manageHearingConfigurer.configurePages(new PageBuilder(eventBuilder));
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase pcsCase = eventPayload.caseData();
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        pcsCase.setPartyMultiSelectionList(hearingService.buildPartyList(pcsCaseEntity));
        setHearingLocation(eventPayload, pcsCase);

        pcsCase.setSelectedHearingId(null);
        boolean hasHearing;
        if (pcsCase.caseManagementR2Enabled()) {
            var selection = hearingService.buildHearingSelection(pcsCaseEntity);
            pcsCase.setHearingSelection(selection);
            hasHearing = !selection.getListItems().isEmpty();
        } else {
            pcsCase.setHearingSelection(null);
            hasHearing = hearingService.findEditableHearing(pcsCaseEntity).isPresent();
        }
        if (!hasHearing) {
            hearingService.clearHearingForm(pcsCase);
            pcsCase.setShowManageHearingPage(VerticalYesNo.NO);
            pcsCase.setManageHearingOption(ManageHearingOption.ADD);
        } else {
            pcsCase.setHearingSummaryLocation(pcsCase.getHearingLocation());
            pcsCase.setShowManageHearingPage(VerticalYesNo.YES);
        }

        return pcsCase;
    }

    private void setHearingLocation(EventPayload<PCSCase, State> eventPayload, PCSCase pcsCase) {
        CaseLocation caseManagementLocation = pcsCase.getCaseManagementLocation();

        if (caseManagementLocation == null) {
            log.warn("Unable to find hearing location for case {}:", eventPayload.caseReference());
            pcsCase.setHearingLocation(HEARING_LOCATION_NOT_FOUND);
            return;
        }

        List<Integer> baseLocation = List.of(Integer.parseInt(caseManagementLocation.getBaseLocation()));

        try {
            List<CourtVenue> courtVenues = locationReferenceService.getCourtVenues(baseLocation);

            if (!CollectionUtils.isEmpty(courtVenues)) {
                CourtVenue courtVenue = courtVenues.getFirst();
                pcsCase.setHearingLocation(courtVenue.courtName());
            } else {
                log.warn("Unable to find hearing location for case {}:", eventPayload.caseReference());
                pcsCase.setHearingLocation(HEARING_LOCATION_NOT_FOUND);
            }
        } catch (Exception e) {
            log.warn("Unable to fetch hearing location for case {}:", eventPayload.caseReference(), e);
            pcsCase.setHearingLocation(HEARING_LOCATION_NOT_FOUND);
        }
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        State currentState = eventPayload.state();
        PCSCase caseData = eventPayload.caseData();

        if (caseData.getShowManageHearingPage() != VerticalYesNo.YES) {
            caseData.setManageHearingOption(ManageHearingOption.ADD);
        }

        // Hearing change notices follow the flag as the server has it, not as the case data last reported it.
        boolean changeNoticesEnabled = featureToggleService.isEnabled(CASE_MANAGEMENT_R2);
        String confirmationBody = "";
        EventMetadata amendment = null;
        State nextState = null;
        try {
            switch (caseData.getManageHearingOption()) {
                case ADD: {
                    HearingEntity addedHearing = hearingService.addHearing(caseReference, caseData);
                    hearingNoticeScheduler.scheduleHearingNoticeGeneration(caseReference, addedHearing,
                        changeNoticesEnabled);
                    nextState = hearingReadiness.afterAdding(caseReference, currentState, addedHearing).orElse(null);
                    welshLanguageUnit.referHearingNotice(addedHearing.getPcsCase(), addedHearing, null, "listed");
                    confirmationBody = confirmationBodyRenderer
                        .renderHearingAddedConfirmationBody(caseData, caseReference);
                    break;
                }
                case EDIT: {
                    HearingUpdate update = hearingService.updateHearing(caseReference, caseData,
                        changeNoticesEnabled);
                    // Shown in History as the event's Summary and Comment
                    amendment = EventMetadata.builder().summary(update.amendmentReason())
                        .description(update.changes()).build();
                    if (update.changeNotice() != null) {
                        hearingNoticeScheduler.scheduleHearingChangeNotice(caseReference, update.changeNotice());
                        if (!update.newlyIncludedPartyIds().isEmpty()) {
                            hearingNoticeScheduler.scheduleNoticeOfHearingFor(caseReference, update.hearing(),
                                update.newlyIncludedPartyIds());
                        }
                    } else {
                        hearingNoticeScheduler.scheduleHearingNoticeGeneration(caseReference, update.hearing(),
                            changeNoticesEnabled);
                    }
                    welshLanguageUnit.referHearingNotice(update.hearing().getPcsCase(), update.hearing(),
                        update.previousNoticeNumber(), "changed");
                    confirmationBody = confirmationBodyRenderer
                        .renderHearingEditedConfirmationBody(caseData, caseReference);
                    break;
                }
                case CANCEL: {
                    // Parties are not sent a notice when a hearing is cancelled: the judge's order gives the reason.
                    HearingEntity cancelledHearing = hearingService.cancelHearing(caseReference, caseData);
                    // Its notice no longer goes out, so the Welsh Language Unit need not translate it.
                    welshLanguageUnit.hearingCancelled(cancelledHearing);
                    nextState = hearingReadiness.afterCancelling(caseReference, currentState, cancelledHearing)
                        .orElse(null);
                    confirmationBody = confirmationBodyRenderer
                        .renderHearingCancelledConfirmationBody(caseData, caseReference);
                    break;
                }
            }
        } catch (HearingNotFoundException | CaseDataValidationException e) {
            return SubmitResponse.<State>builder().errors(List.of(e.getMessage())).build();
        }

        return SubmitResponse.<State>builder()
            .state(nextState)
            .confirmationBody(confirmationBody)
            .eventMetadata(amendment)
            .build();
    }


}
