package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.tasklist.AnswerValues;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftChanges;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListDraftStore;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Keeps the make a claim task list's draft in PCS's draft table, one for each case and event, shared by the users
 * of the current user's organisation.
 *
 * <p>A draft saved before the task list existed has answers but no {@code savedPageIds}, so the SDK would find no
 * progress in it and hold the claim to starting again. {@link #load} and {@link #patch} give such a draft the pages
 * its answers show to be done, which {@link ClaimTaskListHooks} could not do as it does not see the draft. The
 * stored draft is rewritten with them by the first save, which makes it a draft the SDK wrote.
 */
@Component
public class ClaimDraftStore implements TaskListDraftStore {

    /** Worked out again from the answers, so never saved. */
    private static final String CLAIM_SUMMARY_KEY = "claimSummaryMarkdown";

    private final DraftCaseDataService draftCaseDataService;
    private final PcsCaseService pcsCaseService;
    private final ClaimTaskList claimTaskList;
    private final ClaimTaskListHooks hooks;
    private final ObjectMapper objectMapper;

    public ClaimDraftStore(DraftCaseDataService draftCaseDataService, PcsCaseService pcsCaseService,
                           ClaimTaskList claimTaskList, ClaimTaskListHooks hooks, ObjectMapper objectMapper) {
        this.draftCaseDataService = draftCaseDataService;
        this.pcsCaseService = pcsCaseService;
        this.claimTaskList = claimTaskList;
        this.hooks = hooks;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<String> load(long caseReference, String eventId) {
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, EventId.valueOf(eventId))
            .map(json -> write(withLegacyProgress(caseReference, readDraft(json))));
    }

    @Override
    public void patch(long caseReference, String eventId, TaskListDraftChanges changes) {
        Map<String, JsonNode> values = new HashMap<>(changes.values());
        values.remove(CLAIM_SUMMARY_KEY);
        TaskListDraftChanges stored = new TaskListDraftChanges(
            values, changes.removedKeys(), changes.savedPageIds(), changes.unsavedPageIds());

        draftCaseDataService.updateUnsubmittedCaseData(caseReference, EventId.valueOf(eventId), json ->
            write(stored.applyTo(withLegacyProgress(caseReference, readDraft(json)))));
    }

    @Override
    public void reset(long caseReference, String eventId) {
        draftCaseDataService.resetUnsubmittedCaseData(caseReference, EventId.valueOf(eventId));
    }

    private ObjectNode withLegacyProgress(long caseReference, ObjectNode draft) {
        if (!isLegacy(draft)) {
            return draft;
        }
        ArrayNode saved = draft.putArray(TaskListDraftChanges.SAVED_PAGE_IDS_KEY);
        legacyPages(caseReference, draft).forEach(saved::add);
        return draft;
    }

    /** Whether the draft has answers but no record of saved pages. A draft with no answers is not one. */
    private static boolean isLegacy(ObjectNode draft) {
        return !draft.has(TaskListDraftChanges.SAVED_PAGE_IDS_KEY)
            && draft.properties().stream()
                .filter(entry -> !ClaimTaskListHooks.TRANSIENT_KEYS.contains(entry.getKey()))
                .anyMatch(entry -> !AnswerValues.isEmpty(entry.getValue()));
    }

    /**
     * The pages a legacy draft's answers show to be done: every page with an answer in it, and, for each section
     * whose shown questions are all answered, its questions' pages and the pages that complete it.
     */
    private Set<String> legacyPages(long caseReference, ObjectNode draft) {
        Optional<TaskList<PCSCase>> found = claimTaskList.find();
        if (found.isEmpty()) {
            return Set.of();
        }
        TaskList<PCSCase> taskList = found.get();
        EventPages pages = taskList.getEventPages();
        Set<String> saved = new TreeSet<>();
        taskList.getSections().forEach(section -> section.getPageIds().stream()
            .filter(page -> pages.ownedKeys(page).stream().anyMatch(key -> EventPages.hasValue(draft.get(key))))
            .forEach(saved::add));

        PCSCase answers = answersOf(caseReference, draft);
        JsonNode data = objectMapper.valueToTree(answers);
        Set<String> hidden = pages.hiddenPages(data, Set.of());
        taskList.getSections().forEach(section -> {
            List<String> shown = section.getPageIds().stream()
                .filter(page -> !hidden.contains(page) && pages.isQuestionPage(page))
                .toList();
            long answered = shown.stream().filter(page -> pages.isAnswered(page, data, true)).count();
            if (answered > 0 && answered == shown.size()) {
                saved.addAll(shown);
                saved.addAll(section.completedByFor(answers, hidden));
            }
        });
        return saved;
    }

    /**
     * The draft's answers as the task list evaluates them: with the case's legislative country, which the draft
     * does not hold, and the routing worked out from them.
     */
    private PCSCase answersOf(long caseReference, ObjectNode draft) {
        try {
            PCSCase answers = objectMapper.treeToValue(draft, PCSCase.class);
            if (answers.getLegislativeCountry() == null) {
                PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
                answers.setLegislativeCountry(pcsCase.getLegislativeCountry());
            }
            hooks.deriveRouting(answers);
            return answers;
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to read saved answers", e);
        }
    }

    private ObjectNode readDraft(String json) {
        try {
            return objectMapper.readTree(json) instanceof ObjectNode object
                ? inSdkCasing(object) : objectMapper.createObjectNode();
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to read saved answers", e);
        }
    }

    /** A draft with saved pages was written by the SDK, so is in its casing and has its progress already. */
    private ObjectNode inSdkCasing(ObjectNode draft) {
        return draft.has(TaskListDraftChanges.SAVED_PAGE_IDS_KEY) ? draft : withSdkCasing(draft);
    }

    /**
     * Drafts saved before the task list write YesOrNo as "YES" and "NO", where the SDK writes "Yes" and "No", and
     * it counts a value that differs only in case as a changed answer. Each answer is taken in the SDK's form when
     * it differs from the saved one in case alone, so nothing else in the draft changes.
     */
    private ObjectNode withSdkCasing(ObjectNode draft) {
        JsonNode sdkForm = objectMapper.valueToTree(objectMapper.convertValue(draft, PCSCase.class));
        ObjectNode normalised = draft.deepCopy();
        draft.properties().forEach(entry -> {
            JsonNode written = sdkForm.get(entry.getKey());
            if (written != null && sameIgnoringCase(entry.getValue(), written)) {
                normalised.set(entry.getKey(), written);
            }
        });
        return normalised;
    }

    private static boolean sameIgnoringCase(JsonNode saved, JsonNode written) {
        if (saved.isTextual() && written.isTextual()) {
            return saved.asText().equalsIgnoreCase(written.asText());
        }
        if (saved.isObject() && written.isObject() && saved.size() == written.size()) {
            return saved.properties().stream().allMatch(entry -> written.has(entry.getKey())
                && sameIgnoringCase(entry.getValue(), written.get(entry.getKey())));
        }
        if (saved.isArray() && written.isArray() && saved.size() == written.size()) {
            for (int i = 0; i < saved.size(); i++) {
                if (!sameIgnoringCase(saved.get(i), written.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return saved.equals(written);
    }

    private String write(JsonNode draft) {
        try {
            return objectMapper.writeValueAsString(draft);
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to save answers", e);
        }
    }
}
