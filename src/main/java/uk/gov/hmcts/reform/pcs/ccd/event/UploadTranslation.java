package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;

import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ManageDocumentStates.MANAGE_DOCUMENT_STATES;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.CASEWORKER_EVENTS;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.RELEASE_1_DOT_3;

/**
 * The Welsh Language Unit, or court staff for it, uploads the translation of a document, which sends both out. Started
 * from a task it is for that task's document; otherwise the user chooses one of the case's pending ones.
 */
@Component
@AllArgsConstructor
public class UploadTranslation implements CCDConfig<PCSCase, State, UserRole> {

    static final String NOT_PENDING = "That document is not waiting for a translation";
    /** Where XUI puts the translation a task is for, which the task carries as a message's task does its message. */
    private static final String TASK_TRANSLATION_ID =
        "/client_context/user_task/task_data/additional_properties/messageId";

    private final PcsCaseService pcsCaseService;
    private final DocumentTranslationService documentTranslationService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(EventId.uploadTranslation.name(), this::submit, this::start)
            .forStates(MANAGE_DOCUMENT_STATES)
            .name("Upload translation")
            .showCondition(ShowConditions.featureFlagsEnabled(RELEASE_1_DOT_3, CASEWORKER_EVENTS))
            .showSummary()
            .endButtonLabel("Submit")
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grant(Permission.CRU, UserRole.WLU_ADMIN, UserRole.WLU_TEAM_LEADER)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .page("uploadTranslation")
            .pageLabel("Upload a translation")
            .complex(PCSCase::getTranslation)
            .readonly(TranslationUpload::getTranslationTaskId, ShowConditions.NEVER_SHOW, true)
            .readonly(TranslationUpload::getTranslationDocumentName, "translationTaskId=\"*\"")
            .mandatory(TranslationUpload::getTranslationList, "translationTaskId!=\"*\"")
            .mandatory(TranslationUpload::getTranslationUpload)
            .done();
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        PCSCase caseData = eventPayload.caseData();
        List<DocumentTranslationEntity> pending = pending(eventPayload.caseReference());
        // XUI can keep a task's context after the user has left it, so only this case's pending translations count.
        Optional<DocumentTranslationEntity> tasks = eventPayload.clientContext().as(JsonNode.class)
            .flatMap(context -> find(pending, context.at(TASK_TRANSLATION_ID).asText()));
        caseData.setTranslation(TranslationUpload.builder()
            .translationTaskId(tasks.map(translation -> translation.getId().toString()).orElse(null))
            .translationDocumentName(tasks.map(translation -> translation.getDocument().getFileName()).orElse(null))
            .translationList(DynamicList.builder().listItems(pending.stream()
                .map(translation -> DynamicListElement.builder().code(translation.getId())
                    .label(translation.getDocument().getFileName()).build())
                .toList()).build())
            .build());
        return caseData;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        PCSCase caseData = eventPayload.caseData();
        long caseReference = eventPayload.caseReference();
        TranslationUpload form = Optional.ofNullable(caseData.getTranslation()).orElseGet(TranslationUpload::new);
        boolean fromItsTask = StringUtils.isNotBlank(form.getTranslationTaskId());
        DynamicList choice = form.getTranslationList();
        String id = fromItsTask ? form.getTranslationTaskId()
            : String.valueOf(choice == null ? null : choice.getValueCode());
        // The event holds the case's lock, so a document is only ever sent once.
        Optional<DocumentTranslationEntity> translation = find(pending(caseReference), id);
        if (translation.isEmpty()) {
            return SubmitResponse.<State>builder().errors(List.of(NOT_PENDING)).build();
        }
        documentTranslationService.complete(translation.get(), form.getTranslationUpload(), fromItsTask);
        return SubmitResponse.<State>builder()
            .confirmationHeader("# Translation uploaded")
            .confirmationBody("The document and its translation have been sent out.")
            .build();
    }

    private List<DocumentTranslationEntity> pending(long caseReference) {
        return pcsCaseService.loadCase(caseReference).getDocuments().stream()
            .flatMap(document -> document.getTranslations().stream())
            .filter(DocumentTranslationEntity::isPending)
            .toList();
    }

    private static Optional<DocumentTranslationEntity> find(List<DocumentTranslationEntity> pending, String id) {
        return pending.stream().filter(translation -> translation.getId().toString().equals(id)).findFirst();
    }
}
