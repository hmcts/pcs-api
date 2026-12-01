package uk.gov.hmcts.reform.pcs.ccd.event;


import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.LanguageFlagDuplicateValidator;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseFlagsView;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

@Component
@Slf4j
@AllArgsConstructor
public class CreateFlags implements CCDConfig<PCSCase, State, UserRole> {

    /**
     * Case flags may also be created before the case is issued. The shared
     * {@link EventStates#createFlags()} set is not extended for this, because Make an application shares
     * it and is only available once the case has been issued.
     */
    static final State[] CREATE_FLAG_STATES =
        ArrayUtils.addAll(EventStates.createFlags(), State.PENDING_CASE_ISSUED);

    private  final PcsCaseService pcsCaseService;
    private final LanguageFlagDuplicateValidator languageFlagDuplicateValidator;
    private final CaseFlagsView caseFlagsView;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        new PageBuilder(configBuilder
                .decentralisedEvent(EventId.createFlags.name(), this::submit, this::start)
                .forStates(CREATE_FLAG_STATES)
                .nonConcurrent()
                .name("Create case flags")
                .description("To create flags")
                .showSummary()
                .endButtonLabel("Submit")
                .grant(Permission.CRU,
                       UserRole.HEARING_CENTRE_ADMIN,
                       UserRole.HEARING_CENTRE_TEAM_LEADER)
                .grantHistoryOnly(JUDICIAL_HISTORY_ROLES))
                .page("caseworkerCaseFlag", languageFlagDuplicateValidator::validateFlagsPage)
                .pageLabel("Create case flags")
                .label("caseworkerCaseFlag-lineSeparator", "---")
                .optional(PCSCase::getCaseFlags, ShowConditions.NEVER_SHOW, true, true)
                .optional(PCSCase::getAllDefendants, ShowConditions.NEVER_SHOW, true, true)
                .list(PCSCase::getAllDefendants, ShowConditions.NEVER_SHOW)
                .optional(Party::getDefendantFlags, ShowConditions.NEVER_SHOW, true)
                .optional(Party::getPartyFlagsExternal, ShowConditions.NEVER_SHOW, true)
                .done()
                .optional(PCSCase::getFlagLauncherInternal,
                      null, null, null, null,
                      "#ARGUMENT(CREATE,VERSION2.1)");

    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        caseFlagsView.setDefendantsCaseFlags(caseData, pcsCaseEntity);

        return caseData;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase pcsCase = eventPayload.caseData();

        log.debug("Caseworker created case flag for {}", caseReference);

        List<String> errors = languageFlagDuplicateValidator.validatePartyLanguageFlags(pcsCase.getAllDefendants());
        if (!errors.isEmpty()) {
            return SubmitResponse.<State>builder().errors(errors).build();
        }

        pcsCaseService.patchCaseFlags(caseReference, pcsCase, pcsCase.getAllDefendants());

        return SubmitResponse.defaultResponse();
    }

}
