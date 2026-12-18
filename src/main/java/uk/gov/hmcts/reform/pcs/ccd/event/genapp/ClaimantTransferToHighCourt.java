package uk.gov.hmcts.reform.pcs.ccd.event.genapp;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.StartTransferToHighCourt;
import uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.UploadDocumentsOptional;
import uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication.WhyMakingApplication;
import uk.gov.hmcts.reform.pcs.ccd.page.makeanapplication.WhichLanguage;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.claimantTransferToHighCourt;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventStates.claimantMakeAnApplication;


@Component
public class ClaimantTransferToHighCourt implements CCDConfig<PCSCase, State, UserRole> {

    private final StartEventHandler startEventHandler;
    private final SubmitEventHandler submitEventHandler;
    private final FeatureToggleService featureToggleService;
    private final WhyMakingApplication whyMakingApplication;
    private final UploadDocumentsOptional uploadDocumentsOptional;
    private final StatementOfTruth statementOfTruth;

    public ClaimantTransferToHighCourt(@Qualifier("genAppStartEventHandler") StartEventHandler startEventHandler,
                                       @Qualifier("genAppSubmitEventHandler") SubmitEventHandler submitEventHandler,
                                       FeatureToggleService featureToggleService,
                                       WhyMakingApplication whyMakingApplication,
                                       UploadDocumentsOptional uploadDocumentsOptional,
                                       StatementOfTruth statementOfTruth) {

        this.startEventHandler = startEventHandler;
        this.submitEventHandler = submitEventHandler;
        this.featureToggleService = featureToggleService;
        this.whyMakingApplication = whyMakingApplication;
        this.uploadDocumentsOptional = uploadDocumentsOptional;
        this.statementOfTruth = statementOfTruth;
    }

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(claimantTransferToHighCourt.name(), submitEventHandler, this::start)
            .forStates(claimantMakeAnApplication())
            .showCondition(ShowConditions.NEVER_SHOW)
            .name("Transfer to the High Court")
            .grant(Permission.CRUD, UserRole.CLAIMANT_SOLICITOR)
            .grant(Permission.CRUD, UserRole.GA_CLAIMANT_SOLICITOR)
            .grant(Permission.CRUD, UserRole.CLAIMANT)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .endButtonLabel("Submit")
            .showSummary();

        new PageBuilder(eventBuilder)
            .add(new StartTransferToHighCourt());

        eventBuilder.fields()
            .complex(PCSCase::getXuiGenAppRequest)
            .readonly(XuiGenAppRequest::getStandardFee, NEVER_SHOW, true)
            .readonly(XuiGenAppRequest::getMaxFee, NEVER_SHOW, true)
            .readonly(XuiGenAppRequest::getApplicationType, NEVER_SHOW, true)
            .done();

        new PageBuilder(eventBuilder)
            .add(whyMakingApplication)
            .add(uploadDocumentsOptional)
            .add(new WhichLanguage())
            .add(statementOfTruth);
    }

    PCSCase start(EventPayload<PCSCase, State> eventPayload) {

        if (!featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)) {
            throw ExternalRejection.because("Not Available");
        }

        PCSCase caseData = startEventHandler.start(eventPayload);
        caseData.getXuiGenAppRequest().setApplicationType(GenAppType.TRANSFER_TO_HIGH_COURT);
        return caseData;
    }

}
