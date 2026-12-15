package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.startPossessionClaimAgain;

/**
 * Lets a legal representative discard the saved answers of their claim, linked from the task list.
 */
@Slf4j
@Component
@AllArgsConstructor
public class StartPossessionClaimAgain implements CCDConfig<PCSCase, State, UserRole> {

    private final DraftCaseDataService draftCaseDataService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        new PageBuilder(configBuilder
                .decentralisedEvent(startPossessionClaimAgain.name(), this::submit)
                .forStates(EventStates.resumePossessionClaim())
                .name("Start your claim again")
                .showCondition(ShowConditions.NEVER_SHOW)
                .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
                .grant(Permission.CRUD, UserRole.GA_CLAIMANT_SOLICITOR)
                .endButtonLabel("Continue"))
            .page("startClaimAgain")
            .pageLabel("Start your claim again")
            .label("startClaimAgain-info", """
                ---
                <p class="govuk-body">If you start again, all the answers you have given so far will be deleted. \
                You cannot undo this.</p>""")
            .complex(PCSCase::getClaimDraftDetails)
                .mandatory(ClaimDraftDetails::getStartClaimAgain);
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        ClaimDraftDetails details = eventPayload.caseData().getClaimDraftDetails();
        if (details == null || details.getStartClaimAgain() != YesOrNo.YES) {
            return SubmitResponse.defaultResponse();
        }

        long caseReference = eventPayload.caseReference();
        draftCaseDataService.deleteUnsubmittedCaseData(caseReference, resumePossessionClaim);
        log.info("Deleted the draft claim answers for case {}", caseReference);

        return SubmitResponse.defaultResponse();
    }
}
