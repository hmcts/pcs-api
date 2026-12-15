package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalEventId;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalRejection;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.camunda.TaskCompletionService;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.TranslationRoles;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationLink;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.UploadTranslationRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.order.OrderCaseContext;
import uk.gov.hmcts.reform.pcs.ccd.model.AttachDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.TranslationRows;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import com.github.kagkarlsson.scheduler.SchedulerClient;

import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ManageDocumentStates.MANAGE_DOCUMENT_STATES;
import static uk.gov.hmcts.reform.pcs.ccd.task.AttachDocumentTaskComponent.ATTACH_DOCUMENT_TASK_DESCRIPTOR;

/**
 * The Welsh Language Unit, or court staff for it, uploads translations in pcs-frontend's translation workspace: the
 * case's translations, each uploaded on its own, and a translation of something not on the case. A link from a
 * translation's task, the Translations tab or Next steps opens it, naming the translation to select, if any.
 */
@Component
@AllArgsConstructor
public class TranslationWorkspace implements CCDConfig<PCSCase, State, UserRole> {

    public static final ExternalEventId<TranslationStart, UploadTranslationRequest> UPLOAD_TRANSLATION =
        ExternalEventId.of("ext:uploadTranslation", TranslationStart.class, UploadTranslationRequest.class);

    /** As the ticket allows for the "Other" description. */
    static final int DESCRIPTION_LIMIT = 75;

    static final String NOT_AVAILABLE = "Uploading translations is not available";
    static final String NOT_PERMITTED = "You do not have permission to upload translations";
    static final String NOT_PENDING = "That document is not waiting for a translation";
    static final String NO_FILE = "You must upload a document";
    static final String NOT_PDF = "The selected file must be a PDF document";
    static final String NO_DESCRIPTION = "Enter what the document is";
    static final String DESCRIPTION_TOO_LONG =
        "What the document is must be %d characters or fewer".formatted(DESCRIPTION_LIMIT);
    static final String NO_LANGUAGE = "Select the language the translation is in";

    private final PcsCaseService pcsCaseService;
    private final DocumentTranslationService documentTranslationService;
    private final TranslationRows translationRows;
    private final OrderCaseContext orderCaseContext;
    private final UserRoleService userRoleService;
    private final TaskCompletionService taskCompletionService;
    private final DocumentIdExtractor documentIdExtractor;
    private final SchedulerClient schedulerClient;
    private final FeatureToggleService featureToggleService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        configBuilder
            .externalEvent(UPLOAD_TRANSLATION, this::submit)
            .forStates(MANAGE_DOCUMENT_STATES)
            .name("Upload translations")
            .showCondition(ShowConditions.featureFlagsEnabled(FeatureFlag.TRANSLATION_WORKSPACE))
            .grant(Permission.CRU, TranslationRoles.UPLOADERS)
            .onStart(this::start);
    }

    private ExternalStartResponse<TranslationStart> start(ExternalStartRequest start) {
        requireAvailable();
        // CCD's grant keeps the event from anyone else; this refuses them if it ever lets one through.
        if (!mayUpload()) {
            throw ExternalRejection.because(NOT_PERMITTED);
        }
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(start.caseReference());
        TranslationLink link = start.clientContext().as(TranslationLink.class).orElse(TranslationLink.NONE);
        return ExternalStartResponse.started(new TranslationStart(
            orderCaseContext.of(pcsCase),
            translationRows.of(pcsCase),
            selected(pcsCase, link).map(DocumentTranslationEntity::getId).orElse(null),
            DESCRIPTION_LIMIT));
    }

    private ExternalSubmitResponse<State> submit(ExternalSubmitRequest<UploadTranslationRequest> submit) {
        requireAvailable();
        if (!mayUpload()) {
            throw ExternalRejection.because(NOT_PERMITTED);
        }
        UploadTranslationRequest request = submit.payload();
        Document upload = validUpload(request.upload());
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(submit.caseReference());
        DocumentTranslationEntity translation;
        if (request.translationId() != null) {
            // The event holds the case's lock, so a translation is only ever uploaded once.
            translation = documentTranslationService.pending(pcsCase).stream()
                .filter(pending -> pending.getId().equals(request.translationId()))
                .findFirst()
                .orElseThrow(() -> ExternalRejection.because(NOT_PENDING));
            boolean fromItsTask = StringUtils.isNotBlank(request.taskId());
            documentTranslationService.complete(translation, upload, fromItsTask);
            if (fromItsTask) {
                submit.afterCommit(taskCompletionService.complete(request.taskId()));
            }
        } else {
            translation = documentTranslationService.upload(pcsCase, null, validDescription(request.description()),
                validLanguage(request.language()), upload);
        }
        attach(submit.caseReference(), upload, request.upload().hashToken());
        return ExternalSubmitResponse.accepted("Translation uploaded",
            "Uploaded the %s translation of %s".formatted(
                translation.getToLanguage().getLabel(), translation.sourceName()));
    }

    /** The translation the link names, or the one of the document it names still pending, if it is on the case. */
    private Optional<DocumentTranslationEntity> selected(PcsCaseEntity pcsCase, TranslationLink link) {
        if (link.translationId() != null) {
            return pcsCase.getTranslations().stream()
                .filter(translation -> translation.getId().equals(link.translationId()))
                .findFirst();
        }
        if (link.documentId() != null) {
            return documentTranslationService.pending(pcsCase).stream()
                .filter(translation -> translation.getDocument() != null
                    && link.documentId().equals(translation.getDocument().getId()))
                .findFirst();
        }
        return Optional.empty();
    }

    private boolean mayUpload() {
        return TranslationRoles.mayUpload(userRoleService.getCurrentUserOrganisationalRoles().roles());
    }

    private void requireAvailable() {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_WORKSPACE)) {
            throw ExternalRejection.because(NOT_AVAILABLE);
        }
    }

    private Document validUpload(UploadTranslationRequest.Upload upload) {
        if (upload == null || StringUtils.isBlank(upload.url()) || StringUtils.isBlank(upload.hashToken())) {
            throw ExternalRejection.because(NO_FILE);
        }
        if (upload.filename() == null || !upload.filename().toLowerCase(Locale.UK).endsWith(".pdf")) {
            throw ExternalRejection.because(NOT_PDF);
        }
        // Refuses a link that is not to a document in the document store.
        documentIdExtractor.extractDocumentId(upload.url());
        return Document.builder().url(upload.url()).binaryUrl(upload.binaryUrl()).filename(upload.filename())
            .build();
    }

    private static String validDescription(String description) {
        String described = StringUtils.trimToEmpty(description);
        if (described.isEmpty()) {
            throw ExternalRejection.because(NO_DESCRIPTION);
        }
        if (described.length() > DESCRIPTION_LIMIT) {
            throw ExternalRejection.because(DESCRIPTION_TOO_LONG);
        }
        return described;
    }

    private static LanguageUsed validLanguage(LanguageUsed language) {
        if (language != LanguageUsed.ENGLISH && language != LanguageUsed.WELSH) {
            throw ExternalRejection.because(NO_LANGUAGE);
        }
        return language;
    }

    /** The upload is the user's until it is attached to the case, which the document store's hash proves. */
    private void attach(long caseReference, Document upload, String hashToken) {
        UUID documentId = documentIdExtractor.extractDocumentId(upload.getUrl());
        schedulerClient.scheduleIfNotExists(ATTACH_DOCUMENT_TASK_DESCRIPTOR
            .instance("translation-" + caseReference + "-" + documentId)
            .data(AttachDocumentTaskData.builder().caseReference(caseReference).documentId(documentId)
                .hashToken(hashToken).build())
            .scheduledTo(Instant.now()));
    }
}
