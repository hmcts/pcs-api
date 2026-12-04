package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.welshtranslation;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.WelshTranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.WelshTranslationRelease;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ManageDocumentStates.MANAGE_DOCUMENT_STATES;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASEWORKER_EVENTS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_3;

/**
 * The Welsh Language Unit, or court staff for it, uploads the Welsh version of an order or hearing notice held for a
 * translation, which releases both to the parties.
 */
@Component
@AllArgsConstructor
public class UploadWelshTranslation implements CCDConfig<PCSCase, State, UserRole> {

    static final String NOTHING_HELD = "There are no documents waiting for a Welsh translation on this case";

    private final PcsCaseService pcsCaseService;
    private final WelshTranslationRelease welshTranslationRelease;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(EventId.uploadWelshTranslation.name(), this::submit, this::start)
            .forStates(MANAGE_DOCUMENT_STATES)
            .name("Upload Welsh translation")
            .description("Upload the Welsh version of an order or hearing notice and send both to the parties")
            .showCondition(ShowConditions.featureFlagsEnabled(RELEASE_1_DOT_3, CASEWORKER_EVENTS))
            .showSummary()
            .endButtonLabel("Submit")
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grant(Permission.CRU, UserRole.WLU_ADMIN, UserRole.WLU_TEAM_LEADER)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .page("uploadWelshTranslation")
            .pageLabel("Upload a Welsh translation")
            .complex(PCSCase::getWelshTranslationUpload)
            .mandatory(WelshTranslationUpload::getOriginal)
            .mandatory(WelshTranslationUpload::getTranslation)
            .done();
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        PCSCase caseData = eventPayload.caseData();
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(eventPayload.caseReference());
        caseData.setWelshTranslationUpload(WelshTranslationUpload.builder()
            .original(welshTranslationRelease.choices(pcsCase))
            .build());
        return caseData;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        WelshTranslationUpload upload = eventPayload.caseData().getWelshTranslationUpload();
        if (upload == null || upload.getTranslation() == null) {
            return SubmitResponse.<State>builder().errors(List.of(NOTHING_HELD)).build();
        }
        Optional<UUID> originalId = Optional.ofNullable(upload.getOriginal())
            .map(DynamicStringList::getValue)
            .map(DynamicStringListElement::getCode)
            .map(UUID::fromString);
        if (originalId.isEmpty()) {
            return SubmitResponse.<State>builder().errors(List.of(NOTHING_HELD)).build();
        }
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(eventPayload.caseReference());
        try {
            welshTranslationRelease.release(pcsCase, originalId.get(), upload.getTranslation());
        } catch (IllegalArgumentException e) {
            return SubmitResponse.<State>builder().errors(List.of(e.getMessage())).build();
        }
        return SubmitResponse.<State>builder()
            .confirmationBody("""
                ---
                ## Welsh translation uploaded

                The document and its Welsh version have been sent to the parties.
                """)
            .build();
    }
}
