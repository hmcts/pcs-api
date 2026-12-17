package uk.gov.hmcts.reform.pcs.ccd.event.bailiff.recordwarrantreturn;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.WarrantReturn;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.WarrantReturnService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.featureFlagsEnabled;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

@AllArgsConstructor
@Component
public class RecordWarrantReturn implements CCDConfig<PCSCase, State, UserRole> {

    private WarrantReturnService warrantReturnService;
    private PcsCaseService pcsCaseService;
    private EnforcementOrderMediator enforcementOrderMediator;
    private static final String NO_WARRANT_ERROR_MESSAGE = "There is no warrant on this case";
    private static final String CAN_RECORD_WARRANT_RETURN = "enfShowConditions.recordWarrantReturn=\"Yes\"";

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        Event.EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent("ext:recordWarrantReturn", this::submit)
            .forStates(EventStates.recordWarrantOutcome())
            .name("Record warrant return")
            .showCondition(ShowConditions.and(
                featureFlagsEnabled(FeatureFlag.RECORD_WARRANT_RETURN),
                CAN_RECORD_WARRANT_RETURN
            ))
            .grant(Permission.CRU, UserRole.BAILIFF_ADMIN)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .add(new PlaceholderPage());

    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        Long caseReference = eventPayload.caseReference();
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Optional<EnforcementApplicationEntity> enforcementApplicationEntity = enforcementOrderMediator
            .getEnforcementOrder(pcsCaseEntity);

        Optional<WarrantEntity> warrantEntityOptional = enforcementApplicationEntity.map(
            EnforcementApplicationEntity::getWarrantDetails
        );

        if (warrantEntityOptional.isEmpty()) {
            return createErrorMessage();
        }

        WarrantEntity warrantEntity = warrantEntityOptional.get();
        PCSCase caseData = eventPayload.caseData();
        WarrantReturn warrantReturn = caseData.getWarrantReturn();

        warrantReturnService.addWarrantReturn(warrantEntity, warrantReturn);
        return SubmitResponse.<State>builder().build();
    }

    private SubmitResponse<State> createErrorMessage() {
        return SubmitResponse.<State>builder()
            .errors(List.of(NO_WARRANT_ERROR_MESSAGE))
            .build();
    }

    /**
     * A workaround so that the bailiff-admin role configured for this event gets at least one field permission
     * from the event, (as opposed to explicit assignment). The means that the role will then be granted read access
     * to all fields on any tabs that have either no configured roles, or a list of roles including `bailiff-admin`.
     * This is primarily needed so that this user gets access to the fields on the HiddenFields tab, specifically
     * the featureFlags and caseTitleMarkdown fields.
     * <br>
     * The alternative is to add an explicit access grant on the field itself in PCSCase, but that means that
     * all other roles that get R access via the tab permissions mechanism would lose access.
     */
    private static class PlaceholderPage implements CcdPageConfiguration {
        @Override
        public void addTo(PageBuilder pageBuilder) {
            pageBuilder
                .page("placeholder")
                .readonly(PCSCase::getFeatureFlags);
        }
    }
}
