package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.assigncase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.assigncase.FindBailiff;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService;
import uk.gov.hmcts.reform.pcs.ccd.util.ConfirmationPanelBuilder;
import uk.gov.hmcts.reform.pcs.exception.BailiffAssignmentException;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.assignCase;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.BAILIFF_MANAGEMENT;

@Component
@RequiredArgsConstructor
public class AssignCase implements CCDConfig<PCSCase, State, UserRole> {

    private final BailiffAssignmentService assignmentService;
    private final FindBailiff findBailiff;
    private final ConfirmationPanelBuilder confirmationPanelBuilder;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        Event.EventBuilder<PCSCase, UserRole, State> event = configBuilder
            .decentralisedEvent(assignCase.name(), this::submit, this::start)
            .forAllStates()
            .name("Assign case")
            .showCondition(ShowConditions.and(ShowConditions.featureFlagsEnabled(BAILIFF_MANAGEMENT),
                ShowConditions.fieldEquals("bailiffAssignmentAvailable", YesOrNo.YES)))
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grant(Permission.CRU, UserRole.BAILIFF_ADMIN)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .showSummary()
            .endButtonLabel("Continue");
        new PageBuilder(event).add(findBailiff);
    }

    private PCSCase start(EventPayload<PCSCase, State> payload) {
        return assignmentService.start(payload.caseReference(), payload.caseData());
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> payload) {
        try {
            var allocated = assignmentService.assign(payload.caseReference(), payload.caseData());
            String panel = confirmationPanelBuilder.buildStandardConfirmationPanel(
                "Case assigned to " + allocated.fullName(), payload.caseData(), payload.caseReference());
            return SubmitResponse.<State>builder().confirmationBody("---\n" + panel).build();
        } catch (BailiffAssignmentException ex) {
            return SubmitResponse.<State>builder().errors(List.of(ex.getMessage())).build();
        } catch (StaffLookupException ex) {
            return SubmitResponse.<State>builder().errors(List.of(FindBailiff.LOOKUP_FAILED)).build();
        }
    }
}
