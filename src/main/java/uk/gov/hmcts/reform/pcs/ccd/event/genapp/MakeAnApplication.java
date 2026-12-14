package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.AppliedForHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.ChooseAnApplication;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.DocumentUploadWanted;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.HearingInNext14Days;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.HelpWithFeesNeeded;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.MustApplyForHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.OtherPartiesAgreed;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.ReasonsNotToShare;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.SelectParty;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.StartAdjourn;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.StartSetAside;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.StartSomethingElse;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.UploadSupportingDocuments;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.WhatOrderWanted;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.WhichLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenClaimantEventAccess;

import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.makeAnApplication;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

@Slf4j
@Component
public class MakeAnApplication implements CCDConfig<PCSCase, State, UserRole> {

    private final StartEventHandler startEventHandler;
    private final SubmitEventHandler submitEventHandler;
    private final CitizenClaimantEventAccess citizenClaimantEventAccess;

    public MakeAnApplication(@Qualifier("genAppStartEventHandler") StartEventHandler startEventHandler,
                             @Qualifier("genAppSubmitEventHandler") SubmitEventHandler submitEventHandler,
                             CitizenClaimantEventAccess citizenClaimantEventAccess) {
        this.startEventHandler = startEventHandler;
        this.submitEventHandler = submitEventHandler;
        this.citizenClaimantEventAccess = citizenClaimantEventAccess;
    }

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(makeAnApplication.name(), this::submit, this::start)
            .forStates(EventStates.makeAnApplication())
            .name("Make an application")
            .grant(Permission.CRUD, UserRole.DEFENDANT)
            .grant(Permission.CRUD, UserRole.DEFENDANT_SOLICITOR)
            .grant(Permission.CRUD, UserRole.GA_DEFENDANT_SOLICITOR)
            // For the citizen claimant: see CitizenClaimantEventAccess for who else holds [CREATOR]
            .grant(Permission.CRUD, UserRole.CREATOR)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .endButtonLabel("Submit")
            .showSummary();

        new PageBuilder(eventBuilder)
            .add(new ChooseAnApplication())
            .add(new StartAdjourn())
            .add(new StartSetAside())
            .add(new StartSomethingElse())
            .add(new SelectParty())
            .add(new HearingInNext14Days())
            .add(new HelpWithFeesNeeded())
            .add(new AppliedForHelpWithFees())
            .add(new MustApplyForHelpWithFees())
            .add(new OtherPartiesAgreed())
            .add(new ReasonsNotToShare())
            .add(new WhatOrderWanted())
            .add(new DocumentUploadWanted())
            .add(new UploadSupportingDocuments())
            .add(new WhichLanguage())
            .add(new StatementOfTruth());
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        citizenClaimantEventAccess.requireAllowed(eventPayload.caseReference());
        return startEventHandler.start(eventPayload);
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        Optional<String> refusal = citizenClaimantEventAccess.refusal(eventPayload.caseReference());
        if (refusal.isPresent()) {
            return SubmitResponse.<State>builder().errors(List.of(refusal.get())).build();
        }
        return submitEventHandler.submit(eventPayload);
    }

}
