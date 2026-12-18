package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.decideenforcement;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.AcceptReject;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnforcementDecision;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationDecisionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationDecisionEntity.EnforcementApplicationDecisionEntityBuilder;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.decideenforcement.AcceptOrRejectPage;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WarrantRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WritRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.view.EnforcementEventShowConditionsView;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.WarrantNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.WritNotFoundException;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.decideEnforcement;
import static uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter.COMMA_DELIMITER;

@Component
@RequiredArgsConstructor
public class DecideEnforcement implements CCDConfig<PCSCase, State, UserRole> {

    private final AddressFormatter addressFormatter;
    private final PcsCaseService pcsCaseService;
    private final EnforcementOrderMediator enforcementOrderMediator;
    private final WarrantRepository warrantRepository;
    private final WritRepository writRepository;
    private final AcceptOrRejectPage acceptOrRejectPage;
    private final EnforcementEventShowConditionsView enforcementEventShowConditionsView;

    private static final String EVENT_NOT_AVAILABLE = "Decide enforcement is not available for this case";

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        Event.EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(decideEnforcement.name(), this::submit, this::start)
            .forAllStates()
            .name("Decide enforcement")
            .showCondition("enfShowConditions.decideEnforcement=\"Yes\"")
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES)
            .endButtonLabel("Submit")
            .showSummary();

        new PageBuilder(eventBuilder)
            .add(acceptOrRejectPage);
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        if (isEventUnavailable(caseReference)) {
            throw new IllegalStateException(EVENT_NOT_AVAILABLE);
        }

        PCSCase caseData = eventPayload.caseData();
        EnforcementDecision enforcementDecision = caseData.getEnforcementDecision();

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        EnforcementApplicationEntity enforcementApplicationEntity = enforcementOrderMediator
            .getEnforcementOrder(pcsCaseEntity)
            .orElseThrow(
                () -> new EnforcementApplicationNotFoundException(
                    "No enforcement application found for case " + caseReference)
            );

        if (enforcementApplicationEntity.getWarrantDetails() != null) {
            enforcementDecision.setWarrantId(enforcementApplicationEntity.getWarrantDetails().getId());
        } else if (enforcementApplicationEntity.getWritDetails() != null) {
            enforcementDecision.setWritId(enforcementApplicationEntity.getWritDetails().getId());
        } else {
            throw new IllegalStateException("No warrant or writ found for enforcement order "
                                                + enforcementApplicationEntity.getId());
        }

        return caseData;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        if (isEventUnavailable(caseReference)) {
            return SubmitResponse.<State>builder()
                .errors(List.of(EVENT_NOT_AVAILABLE))
                .build();
        }

        PCSCase caseData = eventPayload.caseData();
        EnforcementDecision enforcementDecision = caseData.getEnforcementDecision();

        EnforcementApplicationDecisionEntity decisionEntity = createEnforcementDecisionEntity(enforcementDecision);
        if (enforcementDecision.getWarrantId() != null) {
            Integer warrantId = enforcementDecision.getWarrantId();
            WarrantEntity warrantEntity = warrantRepository.findById(warrantId)
                .orElseThrow(() -> new WarrantNotFoundException("Unable to find warrant " + warrantId));

            warrantEntity.setEnforcementApplicationDecision(decisionEntity);
            EnforcementApplicationEntity application = warrantEntity.getEnfApplication();
            applyEnforcementState(
                application,
                enforcementDecision.getAcceptReject(),
                EnforcementState.AWAITING_BAILIFF_ALLOCATION
            );
        } else if (enforcementDecision.getWritId() != null) {
            Integer writId = enforcementDecision.getWritId();
            WritEntity writEntity = writRepository.findById(writId)
                .orElseThrow(() -> new WritNotFoundException("Unable to find writ " + writId));

            writEntity.setEnforcementApplicationDecision(decisionEntity);
            EnforcementApplicationEntity application = writEntity.getEnfApplication();
            applyEnforcementState(application, enforcementDecision.getAcceptReject(), EnforcementState.WRIT_ISSUED);
        } else {
            throw new IllegalStateException("No warrant or writ ID provided");
        }

        return SubmitResponse.<State>builder()
            .confirmationBody(buildConfirmationMarkdown(
                caseData,
                caseReference,
                caseData.getCaseNameHmctsInternal(),
                enforcementDecision.getAcceptReject()
            ))
            .build();
    }

    private EnforcementApplicationDecisionEntity createEnforcementDecisionEntity(EnforcementDecision decision) {
        EnforcementApplicationDecisionEntityBuilder builder = EnforcementApplicationDecisionEntity.builder()
            .decision(decision.getAcceptReject());

        if (decision.getAcceptReject() == AcceptReject.REJECT) {
            builder.rejectionReason(decision.getRejectionReason());
            builder.rejectionReasonAdditionalDetails(getRejectionDetails(decision));
        }

        return builder.build();
    }

    private String getRejectionDetails(EnforcementDecision enforcementDecision) {
        return switch (enforcementDecision.getRejectionReason()) {
            case CHANGE_IN_PARTY_CIRCUMSTANCES -> enforcementDecision.getChangeInPartyCircumstancesDetails();
            case ORDER_NOT_ENFORCEABLE -> enforcementDecision.getOrderNotEnforceableDetails();
            case ORDER_SET_ASIDE_OR_SUSPENDED -> enforcementDecision.getSetAsideOrSuspendedDetails();
            case OTHER -> enforcementDecision.getOtherRejectionDetails();
            default -> null;
        };
    }

    private String buildConfirmationMarkdown(PCSCase pcsCase,
                                             long caseReference,
                                             String caseName,
                                             AcceptReject decision) {

        String address = addressFormatter.formatShortAddress(pcsCase.getPropertyAddress(), COMMA_DELIMITER);

        String title = getConfirmationTitle(decision);
        String whatNextDescription = getWhatNextDescription(decision);

        return """
            ---
            <div class="govuk-panel govuk-panel--confirmation govuk-!-padding-top-3 govuk-!-padding-bottom-3">
            <span class="govuk-panel__title govuk-!-font-size-36">%s</span><br>
            <span class="govuk-panel__body govuk-!-font-size-24">
                Case number #%s<br>
                %s<br>
                %s
            </span>
            </div>

            <h3 class="govuk-heading-s">What happens next</h3>
            %s
            """.formatted(title, caseReference, address, caseName, whatNextDescription);
    }

    private void applyEnforcementState(
        EnforcementApplicationEntity enforcementOrder,
        AcceptReject acceptReject,
        EnforcementState acceptedState
    ) {
        enforcementOrder.setState(acceptReject.equals(AcceptReject.ACCEPT) ? acceptedState : EnforcementState.CLOSED);
    }

    private static String getConfirmationTitle(AcceptReject decision) {
        return decision == AcceptReject.ACCEPT ? "Warrant or writ approved" : "Warrant or writ rejected";
    }

    private static String getWhatNextDescription(AcceptReject decision) {
        if (decision == AcceptReject.ACCEPT) {
            return """
                <p class="govuk-body govuk-!-margin-bottom-3">
                    If a warrant was approved, it will be sent to the bailiff.
                </p>
                <p class="govuk-body govuk-!-margin-bottom-6">
                    If a writ was approved, it will be sent to the applicant.
                </p>
                """;
        } else {
            return """
                <p class="govuk-body govuk-!-margin-bottom-3">
                    A notification will be sent to the applicant.
                </p>
                """;

        }
    }

    private boolean isEventUnavailable(Long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        PCSCase pcsCase = PCSCase.builder().build();
        enforcementEventShowConditionsView.setCaseFields(pcsCaseEntity, pcsCase);
        return !pcsCase.getEnfShowConditions().getDecideEnforcement().toBoolean();
    }

}
