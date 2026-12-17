package uk.gov.hmcts.reform.pcs.ccd.event;

import com.github.kagkarlsson.scheduler.SchedulerClient;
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
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.model.RoleAssignmentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.CrossBorderPostcodeSelection;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.EnterPropertyAddress;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.PostcodeNotAssignedToCourt;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.PropertyNotEligible;
import uk.gov.hmcts.reform.pcs.ccd.page.createpossessionclaim.StartTheService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.task.CaseRoleAssignmentTaskComponent;
import uk.gov.hmcts.reform.pcs.ccd.util.FeeApplier;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.createPossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;


@Slf4j
@Component
@AllArgsConstructor
public class CreatePossessionClaim implements CCDConfig<PCSCase, State, UserRole> {

    public static final String NO_ORGANISATION_ERROR = "You cannot make a claim because your account is not linked "
        + "to an organisation in MyHMCTS. Ask your organisation's MyHMCTS administrator to add you to your "
        + "organisation.";
    public static final String CITIZEN_ACCOUNT_ERROR = "You cannot make a claim because you are signed in with an "
        + "account that is also set up for members of the public. Sign in with your MyHMCTS professional account, "
        + "or contact MyHMCTS support to have your account corrected.";

    private final PcsCaseService pcsCaseService;
    private final FeeApplier feeApplier;
    private final EnterPropertyAddress enterPropertyAddress;
    private final CrossBorderPostcodeSelection crossBorderPostcodeSelection;
    private final PropertyNotEligible propertyNotEligible;
    private final SchedulerClient schedulerClient;
    private final SecurityContextService securityContextService;
    private final FeatureFlagView featureFlagView;
    private final OrganisationService organisationService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder =
            configBuilder
                .decentralisedEvent(createPossessionClaim.name(), this::submit)
                .initialState(State.AWAITING_SUBMISSION_TO_HMCTS)
                .aboutToStartCallback(this::aboutToStart)
                .showSummary()
                .name("Make a claim")
                .grant(Permission.CRUD, UserRole.PCS_SOLICITOR)
                .grant(Permission.CRUD, UserRole.GA_CLAIMANT_SOLICITOR)
                .grant(Permission.CRUD, UserRole.CLAIMANT)
                .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .add(new StartTheService())
            .add(enterPropertyAddress)
            .add(crossBorderPostcodeSelection)
            .add(propertyNotEligible)
            .add(new PostcodeNotAssignedToCourt());

    }

    /**
     * A case is created with the user's organisation as its only way in, so a user without one cannot make a
     * claim. They are told before filling in the claim rather than failing on submit.
     */
    private AboutToStartOrSubmitResponse<PCSCase, State> aboutToStart(CaseDetails<PCSCase, State> details) {
        String organisationError = organisationError();
        if (organisationError != null) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errors(List.of(organisationError))
                .build();
        }

        PCSCase caseData = details.getData();
        featureFlagView.setCaseFields(caseData);
        applyCaseIssueFeeAmount(caseData);
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    /**
     * The organisation {@code PartyService.createClaimantStub} creates the case under. A failed rd-professional
     * lookup is raised, not reported as "no organisation".
     */
    private String organisationError() {
        if (organisationService.requireOrganisationDetailsForCurrentUser() != null) {
            return null;
        }
        boolean citizen = isCitizen();
        log.warn("User {} has no organisation to create a possession claim with (citizen role: {})",
                 securityContextService.getCurrentUserId(), citizen);
        return citizen ? CITIZEN_ACCOUNT_ERROR : NO_ORGANISATION_ERROR;
    }

    private boolean isCitizen() {
        UserInfo user = securityContextService.getCurrentUserDetails();
        return user != null && user.getRoles() != null && user.getRoles().contains(UserRole.CITIZEN.getRole());
    }

    private void applyCaseIssueFeeAmount(PCSCase pcsCase) {
        feeApplier.applyFeeAmount(
            pcsCase,
            FeeType.CASE_ISSUE_FEE,
            PCSCase::setFeeAmount
        );
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        String organisationError = organisationError();
        if (organisationError != null) {
            return SubmitResponse.<State>builder().errors(List.of(organisationError)).build();
        }

        pcsCaseService.createCase(caseReference, caseData.getPropertyAddress(),
                                  caseData.getLegislativeCountry());

        String userId = securityContextService.getCurrentUserDetails().getUid();
        scheduleRoleAssignment(caseReference, userId);

        return SubmitResponse.defaultResponse();
    }

    private void scheduleRoleAssignment(long caseReference, String userId) {
        String taskId = UUID.randomUUID().toString();

        RoleAssignmentTaskData taskData = RoleAssignmentTaskData.builder()
            .caseReference(String.valueOf(caseReference))
            .userId(userId)
            .build();

        schedulerClient.scheduleIfNotExists(
            CaseRoleAssignmentTaskComponent.ROLE_ASSIGNMENT_TASK_DESCRIPTOR
                .instance(taskId)
                .data(taskData)
                .scheduledTo(Instant.now())
        );
    }
}
