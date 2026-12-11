package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.RespondToClaimCallbackError;
import uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim.CitizenMakePossessionClaimDraftSavePage;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.PartyEventHistoryRoles.PARTY_EVENT_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;

/**
 * The claim a citizen private landlord is making: starting it checks they created the claim and reads its draft, and
 * its single page saves the draft as a mid-event. Submitting the claim is not yet offered, so a submit is refused.
 */
@Slf4j
@Component
@AllArgsConstructor
public class CitizenMakePossessionClaim implements CCDConfig<PCSCase, State, UserRole> {

    public static final String CASE_ACCESS_DENIED = "CASE_ACCESS_DENIED";
    public static final String DRAFT_CHANGED = RespondToClaimCallbackError.DRAFT_CHANGED;

    private final CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    private final CitizenMakePossessionClaimDraftSavePage draftSavePage;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(citizenMakePossessionClaim.name(), this::submit)
            .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
            .name("Citizen make a claim")
            .description("Save a citizen private landlord claim as a draft, or submit it")
            .showCondition(ShowConditions.NEVER_SHOW)
            .aboutToStartCallback(this::aboutToStart)
            .grant(Permission.CRU, UserRole.CREATOR)
            .grantHistoryOnly(PARTY_EVENT_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .add(draftSavePage);
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> aboutToStart(CaseDetails<PCSCase, State> details) {
        ClaimCreatorAccess access = citizenPossessionClaimCaseService.accessAsClaimCreator(details.getId());
        if (access.isRefused()) {
            return startError(access.error());
        }
        PcsCaseEntity pcsCaseEntity = access.pcsCase();

        PCSCase caseData = details.getData();
        caseData.setCitizenPossessionClaim(citizenPossessionClaimCaseService.loadOrInitialiseDraft(pcsCaseEntity));

        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();

        ClaimCreatorAccess access = citizenPossessionClaimCaseService.accessAsClaimCreator(caseReference);
        if (access.isRefused()) {
            return refuse(List.of(access.error()));
        }

        log.info("Refusing citizen claim submit for case {}: submitting a claim is not available yet", caseReference);
        return refuse(List.of(SERVICE_NOT_AVAILABLE));
    }

    private static AboutToStartOrSubmitResponse<PCSCase, State> startError(String error) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errors(List.of(error))
            .build();
    }

    private static SubmitResponse<State> refuse(List<String> errors) {
        return SubmitResponse.<State>builder().errors(errors).build();
    }

}
