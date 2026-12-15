package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.TranslationRoles;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TranslationUpload;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.OtherTranslation;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationRow;
import uk.gov.hmcts.reform.pcs.ccd.domain.translation.TranslationStart;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentTranslationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.TranslationLinks;
import uk.gov.hmcts.reform.pcs.ccd.service.document.TranslationRows;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.ManageDocumentStates.MANAGE_DOCUMENT_STATES;

/**
 * Uploads translations in XUI: every document on the case waiting for translation in one list, each with its source to
 * download and a place for its translation, and any number of translations of something not listed. Each one uploaded
 * completes its translation and its task; the rest stay waiting. Started from a task, its translation comes first and
 * must be among those uploaded, as XUI then completes the task.
 */
@Component
@AllArgsConstructor
public class UploadTranslations implements CCDConfig<PCSCase, State, UserRole> {

    /** As the ticket allows in one event. */
    static final int MAX_UPLOADS = 25;
    static final int DESCRIPTION_LIMIT = 75;
    static final String NOT_AVAILABLE = "Uploading translations is not available";
    static final String NOTHING_UPLOADED = "Upload at least one translated document";
    static final String TOO_MANY = "You can upload up to %d translated documents at a time".formatted(MAX_UPLOADS);
    static final String NOT_PDF = "%s must be a PDF document";
    static final String NO_DESCRIPTION = "Enter what each document not listed is";
    static final String DESCRIPTION_TOO_LONG =
        "What a document not listed is must be %d characters or fewer".formatted(DESCRIPTION_LIMIT);
    static final String NO_LANGUAGE = "Select the language each translation not listed is in";
    static final String NO_FILE = "Upload the translated document for each document not listed";
    static final String TASK_NOT_UPLOADED = "Upload the translation of %s, which your task is for";
    static final String NOT_PENDING = "%s is no longer waiting for a translation. Reload the page";

    /** Where XUI puts the translation a task is for, which the task carries as a message's task does its message. */
    private static final String TASK_TRANSLATION_ID =
        "/client_context/user_task/task_data/additional_properties/messageId";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);

    private final PcsCaseService pcsCaseService;
    private final DocumentTranslationService documentTranslationService;
    private final TranslationRows translationRows;
    private final FeatureToggleService featureToggleService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(TranslationLinks.UPLOAD_TRANSLATIONS, this::submit, this::start)
            .forStates(MANAGE_DOCUMENT_STATES)
            .name("Upload translations")
            .showCondition(ShowConditions.featureFlagsEnabled(FeatureFlag.TRANSLATION_UPLOAD_EVENT))
            .showSummary()
            .endButtonLabel("Submit")
            .grant(Permission.CRU, TranslationRoles.UPLOADERS);

        new PageBuilder(eventBuilder)
            .page("uploadTranslations", this::midEvent)
            .pageLabel("Upload translations")
            .label("uploadTranslations-intro", """
                Upload the translation of each document you have translated. The others stay waiting for you, or
                anyone else, to upload later.""")
            .complex(PCSCase::getTranslation)
                .readonly(TranslationUpload::getTranslationTaskId, ShowConditions.NEVER_SHOW, true)
                // Staff upload against the case's waiting documents; they neither add nor remove one.
                .optional(TranslationUpload::getTranslationRows)
                .displayContextParameter("#COLLECTION(allowUpdate)")
                .complex(TranslationUpload::getTranslationRows, TranslationRow.class)
                    .readonly(TranslationRow::getDetails)
                    .readonly(TranslationRow::getSource)
                    .optional(TranslationRow::getTranslatedDocument)
                .done()
                .optional(TranslationUpload::getOtherTranslations)
            .done();
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        requireAvailable();
        PCSCase caseData = eventPayload.caseData();
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(eventPayload.caseReference());
        Map<UUID, TranslationStart.Translation> shown = translationRows.of(pcsCase).stream()
            .collect(Collectors.toMap(TranslationStart.Translation::id, Function.identity()));
        // XUI can keep a task's context after the user has left it, so only this case's waiting translations count.
        Optional<UUID> task = eventPayload.clientContext().as(JsonNode.class)
            .map(context -> context.at(TASK_TRANSLATION_ID).asText())
            .flatMap(id -> documentTranslationService.pending(pcsCase).stream()
                .map(DocumentTranslationEntity::getId).filter(pending -> pending.toString().equals(id)).findFirst());
        List<ListValue<TranslationRow>> rows = documentTranslationService.pending(pcsCase).stream()
            .sorted(Comparator.comparing(translation -> !task.map(translation.getId()::equals).orElse(false)))
            .map(translation -> ListValue.<TranslationRow>builder()
                .id(translation.getId().toString())
                .value(row(shown.get(translation.getId())))
                .build())
            .toList();
        caseData.setTranslation(TranslationUpload.builder()
            .translationTaskId(task.map(UUID::toString).orElse(null))
            .translationRows(rows)
            .otherTranslations(new ArrayList<>())
            .build());
        return caseData;
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(details.getData())
            .errors(problems(form(details.getData())))
            .build();
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        requireAvailable();
        TranslationUpload form = form(eventPayload.caseData());
        List<String> problems = problems(form);
        if (!problems.isEmpty()) {
            return SubmitResponse.<State>builder().errors(problems).build();
        }
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(eventPayload.caseReference());
        Map<String, DocumentTranslationEntity> pending = documentTranslationService.pending(pcsCase).stream()
            .collect(Collectors.toMap(translation -> translation.getId().toString(), Function.identity()));
        List<ListValue<TranslationRow>> uploaded = uploaded(form);
        // The event holds the case's lock, so a translation is only ever uploaded once.
        List<String> gone = uploaded.stream().filter(row -> !pending.containsKey(row.getId()))
            .map(row -> NOT_PENDING.formatted(row.getValue().getSource() == null ? "A document"
                : row.getValue().getSource().getFilename()))
            .toList();
        if (!gone.isEmpty()) {
            return SubmitResponse.<State>builder().errors(gone).build();
        }
        uploaded.forEach(row -> documentTranslationService.complete(pending.get(row.getId()),
            row.getValue().getTranslatedDocument(), row.getId().equals(form.getTranslationTaskId())));
        others(form).forEach(other -> documentTranslationService.upload(pcsCase, null,
            other.getDescription().trim(), other.getLanguage().getLanguage(), other.getTranslatedDocument()));
        int count = uploaded.size() + others(form).size();
        return SubmitResponse.<State>builder()
            .confirmationHeader("# Translations uploaded")
            .confirmationBody(count == 1 ? "1 translation has been added to the case."
                : "%d translations have been added to the case.".formatted(count))
            .build();
    }

    /** What is wrong with the uploads, in the ticket's words where it has them. */
    private static List<String> problems(TranslationUpload form) {
        List<String> problems = new ArrayList<>();
        List<ListValue<TranslationRow>> uploaded = uploaded(form);
        List<OtherTranslation> others = others(form);
        if (uploaded.isEmpty() && others.isEmpty()) {
            return List.of(NOTHING_UPLOADED);
        }
        if (uploaded.size() + others.size() > MAX_UPLOADS) {
            problems.add(TOO_MANY);
        }
        Stream.concat(uploaded.stream().map(row -> row.getValue().getTranslatedDocument()),
                others.stream().map(OtherTranslation::getTranslatedDocument))
            .filter(Objects::nonNull)
            .filter(document -> !isPdf(document))
            .forEach(document -> problems.add(NOT_PDF.formatted(document.getFilename())));
        if (others.stream().anyMatch(other -> StringUtils.isBlank(other.getDescription()))) {
            problems.add(NO_DESCRIPTION);
        } else if (others.stream().anyMatch(other -> other.getDescription().trim().length() > DESCRIPTION_LIMIT)) {
            problems.add(DESCRIPTION_TOO_LONG);
        }
        if (others.stream().anyMatch(other -> other.getLanguage() == null)) {
            problems.add(NO_LANGUAGE);
        }
        if (others.stream().anyMatch(other -> other.getTranslatedDocument() == null)) {
            problems.add(NO_FILE);
        }
        String task = form.getTranslationTaskId();
        if (StringUtils.isNotBlank(task) && uploaded.stream().noneMatch(row -> task.equals(row.getId()))) {
            String name = Optional.ofNullable(form.getTranslationRows()).orElse(List.of()).stream()
                .filter(row -> task.equals(row.getId()))
                .map(row -> row.getValue().getSource() == null ? "the document" : row.getValue().getSource()
                    .getFilename())
                .findFirst().orElse("the document");
            problems.add(TASK_NOT_UPLOADED.formatted(name));
        }
        return problems;
    }

    private static List<ListValue<TranslationRow>> uploaded(TranslationUpload form) {
        return Optional.ofNullable(form.getTranslationRows()).orElse(List.of()).stream()
            .filter(row -> row.getValue() != null && row.getValue().getTranslatedDocument() != null)
            .toList();
    }

    private static List<OtherTranslation> others(TranslationUpload form) {
        return Optional.ofNullable(form.getOtherTranslations()).orElse(List.of()).stream()
            .map(ListValue::getValue).filter(Objects::nonNull).toList();
    }

    private static TranslationUpload form(PCSCase caseData) {
        return Optional.ofNullable(caseData.getTranslation()).orElseGet(TranslationUpload::new);
    }

    private static boolean isPdf(Document document) {
        return document.getFilename() != null && document.getFilename().toLowerCase(Locale.UK).endsWith(".pdf");
    }

    /** A waiting translation as its row names it: its name, date, who it is for and the languages. */
    private static TranslationRow row(TranslationStart.Translation translation) {
        List<String> details = new ArrayList<>();
        details.add(translation.name());
        LocalDate date = translation.date();
        if (date != null) {
            details.add("%s %s".formatted(translation.dateLabel(), DATE.format(date)));
        }
        details.add("For " + translation.recipient());
        details.add(translation.from() == null ? translation.to().getLabel()
            : "%s to %s".formatted(translation.from().getLabel(), translation.to().getLabel()));
        TranslationStart.Document source = translation.source();
        return TranslationRow.builder()
            .details(String.join(" · ", details))
            .source(source == null ? null : Document.builder().url(source.url()).binaryUrl(source.binaryUrl())
                .filename(source.filename()).build())
            .build();
    }

    private void requireAvailable() {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_UPLOAD_EVENT)) {
            throw new IllegalStateException(NOT_AVAILABLE);
        }
    }
}
