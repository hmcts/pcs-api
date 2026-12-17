package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimDraftDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.beans.PropertyDescriptor;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps a task list event's draft complete as the user moves between sections, and records which pages they have
 * saved.
 *
 * <p>Manage Case removes the answers of pages the user has not visited in the current session, and of pages that
 * are hidden, before it sends a mid-event or submit payload. So a user who enters at a task list section sends none
 * of the earlier sections' answers. {@link #mergeSavedAnswers} puts the saved draft back underneath the payload. It
 * reads the draft without the answers of pages whose show condition is false, the page being continued, the resume
 * page's routing answers, the feature flags, and the private landlord answers while that journey is switched off.
 * Reading never changes the draft, so a wrong guess about a show condition cannot delete an answer from it.
 * It can still leave an answer out of what a callback sees and of what is submitted.
 *
 * <p>{@link #saveAnswers} patches the draft and records the saved page. It deletes from the draft only what the
 * page's own callback cleared, or what the user emptied on the page, and takes the affected pages out of the saved
 * pages. For citizens, merging does nothing and saving is a plain patch.
 */
@Slf4j
@Service
public class DraftProgressService {

    /** Resume page routing and flags that are read live, never answers to bring back. */
    private static final Set<String> TRANSIENT_KEYS =
        Set.of("resumeClaimKeepAnswers", "hasUnsubmittedCaseData", "featureFlags");

    /** Answers for the private landlord journey, which the case does not use while the journey is off. */
    private static final Set<String> PRIVATE_LANDLORD_KEYS = Set.of("claimMadeFor", "clientClaimantDetails");

    private static final String FEATURE_FLAGS_KEY = "featureFlags";

    private final DraftCaseDataService draftCaseDataService;
    private final DraftCaseJsonMerger draftCaseJsonMerger;
    private final ObjectMapper objectMapper;
    private final TaskListRegistry taskListRegistry;
    private final SecurityContextService securityContextService;
    private final FeatureFlagView featureFlagView;
    private final TaskListSummaryRenderer summaryRenderer;
    private final ClaimRoutingFlags claimRoutingFlags;

    public DraftProgressService(DraftCaseDataService draftCaseDataService,
                                DraftCaseJsonMerger draftCaseJsonMerger,
                                @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                TaskListRegistry taskListRegistry,
                                SecurityContextService securityContextService,
                                FeatureFlagView featureFlagView,
                                TaskListSummaryRenderer summaryRenderer,
                                ClaimRoutingFlags claimRoutingFlags) {
        this.draftCaseDataService = draftCaseDataService;
        this.draftCaseJsonMerger = draftCaseJsonMerger;
        this.objectMapper = objectMapper;
        this.taskListRegistry = taskListRegistry;
        this.securityContextService = securityContextService;
        this.featureFlagView = featureFlagView;
        this.summaryRenderer = summaryRenderer;
        this.claimRoutingFlags = claimRoutingFlags;
    }

    public <T> JsonNode mergeSavedAnswers(long caseReference, EventId eventId, T caseData) {
        return mergeSavedAnswers(caseReference, eventId, null, caseData);
    }

    /**
     * Fills {@code caseData} in place from the saved draft, where the payload has no value of its own.
     * Values in the payload always win. Fields the draft does not persist, such as derived markdown, are left
     * as the payload has them. The payload's feature flags are kept, and live ones are used when it has none.
     *
     * <p>The merged answers are read into a new object and copied across, because Jackson's update-in-place
     * ignores {@code @JsonUnwrapped} fields, which most of the claim is made of.
     *
     * @param currentPageId the page being continued, or null
     * @return the saved draft as it was read, or null when there is none or the user is a citizen
     */
    @SuppressWarnings("unchecked")
    public <T> JsonNode mergeSavedAnswers(long caseReference, EventId eventId, String currentPageId, T caseData) {
        return mergeSavedAnswers(caseReference, eventId, currentPageId, caseData, false);
    }

    @SuppressWarnings("unchecked")
    private <T> JsonNode mergeSavedAnswers(long caseReference, EventId eventId, String currentPageId, T caseData,
                                           boolean forSubmit) {
        if (securityContextService.isCitizen()) {
            return null;
        }
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId).map(savedJson -> {
            try {
                EventPages pages = pagesFor(eventId);
                FeatureFlags liveFlagValues = liveFeatureFlags();

                ObjectNode draft = (ObjectNode) objectMapper.readTree(savedJson);
                draft.remove(TRANSIENT_KEYS);
                pages.removeAnswers(draft, pages.ownedKeys(currentPageId));
                if (!privateLandlordJourneyIsOn(liveFlagValues)) {
                    draft.remove(PRIVATE_LANDLORD_KEYS);
                }

                String payloadJson = objectMapper.writeValueAsString(caseData);
                JsonNode liveFlags = asJson(liveFlagValues);
                ObjectNode merged = mergeWithDerivedRouting(draft, payloadJson, liveFlags);
                Set<String> hiddenPages = Set.of();
                while (true) {
                    Set<String> nowHidden = pages.hiddenPages(withLiveFlags(merged, liveFlags),
                                                              currentPageSet(currentPageId));
                    if (nowHidden.equals(hiddenPages)) {
                        break;
                    }
                    hiddenPages = nowHidden;
                    Set<String> hiddenKeys = forSubmit
                        ? pages.ownedKeysOf(hiddenPages) : pages.answerKeysOf(hiddenPages);
                    pages.removeAnswers(draft, hiddenKeys);
                    merged = mergeWithDerivedRouting(draft, payloadJson, liveFlags);
                }
                if (!merged.has(FEATURE_FLAGS_KEY) && liveFlags != null) {
                    merged.set(FEATURE_FLAGS_KEY, liveFlags);
                }
                copyNonNullProperties(objectMapper.treeToValue(merged, (Class<T>) caseData.getClass()), caseData);
                return objectMapper.readTree(savedJson);
            } catch (JsonProcessingException e) {
                throw new UnsubmittedDataException("Failed to read saved answers", e);
            }
        }).orElse(null);
    }

    /**
     * As {@link #mergeSavedAnswers}, for the data a submit builds the claim from: nothing a hidden page owns is
     * brought back, including answers other pages' conditions refer to, which a mid-event keeps for routing.
     */
    public <T> void mergeSavedAnswersForSubmit(long caseReference, EventId eventId, T caseData) {
        mergeSavedAnswers(caseReference, eventId, null, caseData, true);
    }

    /**
     * Sets the summary of the answers in {@code caseData}, as the event's task list sections group them, for a
     * page that shows the whole claim. Citizens have no task list, and a summary that cannot be built is left out
     * rather than stopping the user.
     */
    public void setSummary(EventId eventId, PCSCase caseData) {
        if (securityContextService.isCitizen()) {
            return;
        }
        taskListRegistry.find(eventId).ifPresent(taskList -> {
            try {
                String summary = summaryRenderer.render(
                    taskList, caseData, withLiveFlags(snapshot(caseData), asJson(liveFeatureFlags())));
                setSummaryMarkdown(caseData, summary.isEmpty() ? null : summary);
            } catch (RuntimeException e) {
                log.warn("Could not build the summary of the answers for event {}", eventId, e);
                setSummaryMarkdown(caseData, null);
            }
        });
    }

    private static void setSummaryMarkdown(PCSCase caseData, String markdown) {
        ClaimDraftDetails details = caseData.getClaimDraftDetails();
        if (details == null && markdown != null) {
            details = new ClaimDraftDetails();
            caseData.setClaimDraftDetails(details);
        }
        if (details != null) {
            details.setClaimSummaryMarkdown(markdown);
        }
    }

    public <T> JsonNode snapshot(T caseData) {
        return objectMapper.valueToTree(caseData);
    }

    /**
     * Saves the answers and, when {@code pageAccepted}, records {@code pageId} as saved. A page whose callback
     * returned errors saves its answers but is no longer recorded as saved, nor is its section's completion, so the
     * section is In progress and the claim cannot be submitted while the rejected answers are in the draft.
     *
     * <p>The editable keys the page owns take the payload's value wholesale, not merged into the draft's, so
     * a part of an answer that the user removed does not survive in the draft. Those that are now empty, which the
     * user cleared, are removed. So are answers that were in {@code before} but a callback has since cleared, which
     * a patch of non-null values cannot clear; a page that loses answers to a callback is no longer recorded as
     * saved. When the page changes the value of one of its keys, its own section is no longer confirmed unless the page
     * completes it: that section's terminal pages are no longer recorded as saved. No other section is touched.
     */
    void saveAnswers(long caseReference, EventId eventId, String pageId, boolean pageAccepted,
                     PCSCase caseData, JsonNode before) {
        saveAnswers(caseReference, eventId, pageId, pageAccepted, caseData, before, null);
    }

    /**
     * As above, writing only the keys whose values differ from {@code draftAtRead}, the draft as it was read when
     * the page's answers were merged, and the keys the page owns. A value merged in from the draft and left alone
     * is not written back, so it cannot overwrite what a colleague saved since. A null {@code draftAtRead} writes
     * every value.
     */
    public void saveAnswers(long caseReference, EventId eventId, String pageId, boolean pageAccepted,
                            PCSCase caseData, JsonNode before, JsonNode draftAtRead) {
        if (securityContextService.isCitizen()) {
            draftCaseDataService.patchUnsubmittedEventData(caseReference, caseData, eventId);
            return;
        }
        if (!pageAccepted) {
            Set<String> unsaved = new HashSet<>(terminalPagesOfOwnSection(eventId, pageId, caseData));
            if (pageId != null) {
                unsaved.add(pageId);
            }
            JsonNode draft = draftAtRead != null ? draftAtRead : readDraft(caseReference, eventId);
            Set<String> seeded = legacyPagesWithAnswers(eventId, draft, caseData);
            seeded.removeAll(unsaved);
            patch(caseReference, eventId, caseData, draftAtRead, Set.of(),
                  new DraftChanges(seeded, Set.of(), unsaved, Set.of()));
            return;
        }

        EventPages pages = pagesFor(eventId);
        JsonNode after = snapshot(caseData);
        Set<String> ownedKeys = pages.ownedKeys(pageId);
        JsonNode saved = draftAtRead != null ? draftAtRead : readDraft(caseReference, eventId);

        Set<String> clearedByCallback = new HashSet<>();
        collectRemovedPointers(JsonPointer.empty(), before, after, clearedByCallback);
        Set<String> removed = new HashSet<>(clearedByCallback);
        Set<String> replaced = new HashSet<>();
        for (String key : ownedKeys) {
            Optional<Set<String>> members = pages.editableMembers(key);
            if (members.isPresent() && !isList(after.get(key), saved == null ? null : saved.get(key))) {
                members.get().stream()
                    .filter(member -> AnswerValues.isEmpty(memberOf(after.get(key), member)))
                    .forEach(member -> removed.add(
                        JsonPointer.empty().appendProperty(key).appendProperty(member).toString()));
            } else {
                replaced.add(key);
                if (AnswerValues.isEmpty(after.get(key))) {
                    removed.add(JsonPointer.empty().appendProperty(key).toString());
                }
            }
        }

        Set<String> clearedKeys = new HashSet<>();
        clearedByCallback.forEach(pointer -> clearedKeys.add(JsonPointer.compile(pointer).getMatchingProperty()));
        Set<String> unsaved = pages.pagesOwning(clearedKeys, pageId);
        if (changesAnAnswer(pages, ownedKeys, saved, after)) {
            unsaved.addAll(terminalPagesToWithdraw(eventId, pageId, caseData));
        }

        Set<String> savedPages = legacyPagesWithAnswers(eventId, saved, caseData);
        savedPages.removeAll(unsaved);
        if (pageId != null) {
            savedPages.add(pageId);
        }
        patch(caseReference, eventId, caseData, draftAtRead, replaced,
              new DraftChanges(savedPages, removed, unsaved, replaced));
    }

    private JsonNode readDraft(long caseReference, EventId eventId) {
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId).map(this::readTree)
            .orElse(null);
    }

    /**
     * For a draft with answers but no {@code savedPageIds} key, every task list page that has answers in it, and
     * the terminal pages of each section whose shown questions are all answered, so that recording the first page
     * does not lose what the draft already shows is done. Empty for any other draft.
     */
    private Set<String> legacyPagesWithAnswers(EventId eventId, JsonNode draft, PCSCase caseData) {
        Set<String> pages = new HashSet<>();
        if (!isLegacyDraft(draft)) {
            return pages;
        }
        taskListRegistry.find(eventId).ifPresent(taskList -> {
            EventPages eventPages = taskList.getEventPages();
            taskList.getSections().forEach(section -> section.getPageIds().stream()
                .filter(page -> eventPages.ownedKeys(page).stream()
                    .anyMatch(key -> EventPages.hasValue(draft.get(key))))
                .forEach(pages::add));
            Set<String> hidden = eventPages.hiddenPages(draft, Set.of());
            taskList.getSections().forEach(section -> {
                TaskList.QuestionProgress progress = progressOf(section, eventPages, hidden, pages, draft, true);
                if (progress.answered() > 0 && progress.allAnswered()) {
                    pages.addAll(section.terminalPagesFor(caseData));
                }
            });
        });
        return pages;
    }

    private void patch(long caseReference, EventId eventId, PCSCase caseData, JsonNode draftAtRead,
                       Set<String> alwaysWritten, DraftChanges changes) {
        if (draftAtRead == null) {
            draftCaseDataService.patchUnsubmittedEventData(caseReference, caseData, eventId, changes);
            return;
        }
        ObjectNode changed = objectMapper.createObjectNode();
        snapshot(caseData).properties().forEach(entry -> {
            if (alwaysWritten.contains(entry.getKey()) || !entry.getValue().equals(draftAtRead.get(entry.getKey()))) {
                changed.set(entry.getKey(), entry.getValue());
            }
        });
        draftCaseDataService.patchUnsubmittedCaseData(caseReference, eventId, changed.toString(), changes);
    }

    /** A list is one answer, which is replaced or removed whole; an omitted one is a list when the draft held one. */
    private static boolean isList(JsonNode now, JsonNode saved) {
        return now != null ? now.isArray() : saved != null && saved.isArray();
    }

    Set<String> savedPageIds(long caseReference, EventId eventId) {
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId)
            .map(json -> readPageIds(json, DraftChanges.SAVED_PAGE_IDS_KEY))
            .orElse(Set.of());
    }

    /**
     * The statuses of the event's task list sections, worked out from the current {@code answers} and the pages the
     * user has saved. A section's questions are those of its pages that are shown, with the routing flags a callback
     * would set worked out again from the answers, and with the live feature flags. Without a draft nothing is
     * answered.
     */
    public List<SectionStatus<PCSCase>> sectionStatuses(long caseReference, EventId eventId, PCSCase answers) {
        Optional<TaskList<PCSCase>> found = taskListRegistry.find(eventId);
        if (found.isEmpty()) {
            return List.of();
        }
        TaskList<PCSCase> taskList = found.get();
        Optional<String> draft = draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId);
        PCSCase evaluated = withDerivedRouting(answers, asJson(liveFeatureFlags()));
        JsonNode data = snapshot(evaluated);
        EventPages pages = taskList.getEventPages();
        Set<String> hidden = pages.hiddenPages(data, Set.of());
        if (draft.isEmpty()) {
            return taskList.statuses(evaluated, Set.of(), section -> new TaskList.QuestionProgress(
                shownQuestionPages(section, pages, hidden).size(), 0));
        }

        boolean legacy = isLegacyDraft(readTree(draft.get()));
        Set<String> saved = legacy
            ? legacyPagesWithAnswers(eventId, data, evaluated)
            : new HashSet<>(readPageIds(draft.get(), DraftChanges.SAVED_PAGE_IDS_KEY));
        saved.removeAll(hidden);
        return taskList.statuses(evaluated, saved, section -> progressOf(section, pages, hidden, saved, data, legacy));
    }

    private static List<String> shownQuestionPages(TaskListSection<PCSCase> section, EventPages pages,
                                                   Set<String> hidden) {
        return section.getPageIds().stream()
            .filter(page -> !hidden.contains(page) && pages.isQuestionPage(page))
            .toList();
    }

    private static TaskList.QuestionProgress progressOf(TaskListSection<PCSCase> section, EventPages pages,
                                                        Set<String> hidden, Set<String> saved, JsonNode data,
                                                        boolean legacy) {
        List<String> shown = shownQuestionPages(section, pages, hidden);
        long answered = shown.stream()
            .filter(page -> pages.isAnswered(page, data, legacy || saved.contains(page))).count();
        return new TaskList.QuestionProgress(shown.size(), (int) answered);
    }

    /**
     * Whether every section other than the final one, where it applies, is Done for the merged {@code answers}.
     * Citizens are not held to the task list, and neither is a submit with no draft for this event and the current
     * user or organisation. Every Manage Case page has a saving mid-event, so a submit made through the UI, even by
     * a deep link to the final section, has a draft and is checked. Only direct API callers, such as testing support
     * and functional tests, submit with none. A draft with answers but no
     * {@code savedPageIds} key is not checked.
     */
    public boolean isReadyToSubmit(long caseReference, EventId eventId, PCSCase answers) {
        if (securityContextService.isCitizen()
            || !draftCaseDataService.hasUnsubmittedCaseData(caseReference, eventId)
            || draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId)
                .map(this::readTree).filter(DraftProgressService::isLegacyDraft).isPresent()) {
            return true;
        }
        return sectionStatuses(caseReference, eventId, answers).stream()
            .filter(status -> !status.section().requiresOtherSectionsDone())
            .allMatch(status -> status.status() == TaskStatus.DONE);
    }

    /**
     * Whether the draft has answers but no {@code savedPageIds} key. A draft with no answers is not one.
     */
    private static boolean isLegacyDraft(JsonNode draft) {
        if (!(draft instanceof ObjectNode answers) || draft.has(DraftChanges.SAVED_PAGE_IDS_KEY)) {
            return false;
        }
        ObjectNode withoutRouting = answers.deepCopy();
        withoutRouting.remove(TRANSIENT_KEYS);
        return withoutRouting.properties().stream().anyMatch(entry -> !AnswerValues.isEmpty(entry.getValue()));
    }

    private ObjectNode mergeWithDerivedRouting(ObjectNode draft, String payloadJson, JsonNode liveFlags)
        throws JsonProcessingException {
        ObjectNode merged = (ObjectNode) objectMapper.readTree(draftCaseJsonMerger.mergeJson(
            objectMapper.writeValueAsString(draft), payloadJson));
        PCSCase answers = objectMapper.treeToValue(withLiveFlags(merged, liveFlags), PCSCase.class);
        JsonNode before = snapshot(answers);
        snapshot(withDerivedRouting(answers)).properties().forEach(entry -> {
            if (!entry.getValue().equals(before.get(entry.getKey()))) {
                merged.set(entry.getKey(), entry.getValue());
            }
        });
        return merged;
    }

    private PCSCase withDerivedRouting(PCSCase answers, JsonNode liveFlags) {
        try {
            return withDerivedRouting(objectMapper.treeToValue(withLiveFlags(snapshot(answers), liveFlags),
                                                              PCSCase.class));
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to read answers", e);
        }
    }

    private PCSCase withDerivedRouting(PCSCase answers) {
        claimRoutingFlags.applyTo(answers);
        return answers;
    }

    /**
     * Whether the user's answer for any of the keys replaces or clears one the draft held. Only what the user can
     * answer counts: the members of a complex key that are read-only, and the options of a list, are filled in by
     * the service and are the same for any user.
     */
    private boolean changesAnAnswer(EventPages pages, Set<String> keys, JsonNode saved, JsonNode after) {
        return keys.stream().anyMatch(key -> replacesAnAnswer(
            answerOf(saved == null ? null : saved.get(key), pages.editableMembers(key)),
            answerOf(after.get(key), pages.editableMembers(key))));
    }

    private static JsonNode answerOf(JsonNode value, Optional<Set<String>> editableMembers) {
        if (value == null) {
            return null;
        }
        JsonNode answer = value.deepCopy();
        if (editableMembers.isPresent() && answer instanceof ObjectNode complex) {
            complex.retain(editableMembers.get());
        }
        removeListOptions(answer);
        return answer;
    }

    private static void removeListOptions(JsonNode node) {
        if (node instanceof ObjectNode object) {
            object.remove(EventPages.LIST_OPTION_KEYS);
        }
        node.forEach(DraftProgressService::removeListOptions);
    }

    private static JsonNode memberOf(JsonNode complex, String member) {
        return complex == null ? null : complex.get(member);
    }

    /** A change is an answer the draft held being replaced or cleared; a first answer is not one. */
    private static boolean replacesAnAnswer(JsonNode saved, JsonNode now) {
        return !AnswerValues.isEmpty(saved) && (AnswerValues.isEmpty(now) || !sameAnswer(saved, now));
    }

    /** Equal as JSON, except that an array of scalars is a set, whose order does not matter. */
    private static boolean sameAnswer(JsonNode saved, JsonNode now) {
        if (saved.isArray() && now.isArray() && isScalarArray(saved) && isScalarArray(now)) {
            return saved.size() == now.size() && toSet(saved).equals(toSet(now));
        }
        if (saved.isObject() && now.isObject() && saved.size() == now.size()) {
            return saved.properties().stream().allMatch(entry -> now.has(entry.getKey())
                && sameAnswer(entry.getValue(), now.get(entry.getKey())));
        }
        if (saved.isArray() && now.isArray() && saved.size() == now.size()) {
            for (int i = 0; i < saved.size(); i++) {
                if (!sameAnswer(saved.get(i), now.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return saved.equals(now);
    }

    private static boolean isScalarArray(JsonNode array) {
        for (JsonNode element : array) {
            if (!element.isValueNode()) {
                return false;
            }
        }
        return true;
    }

    private static Set<JsonNode> toSet(JsonNode array) {
        Set<JsonNode> elements = new HashSet<>();
        array.forEach(elements::add);
        return elements;
    }

    private Set<String> terminalPagesOfOwnSection(EventId eventId, String pageId, PCSCase caseData) {
        Set<String> terminalPages = new HashSet<>();
        taskListRegistry.find(eventId).ifPresent(taskList -> taskList.getSections().stream()
            .filter(section -> section.containsPage(pageId))
            .forEach(section -> terminalPages.addAll(section.allTerminalPagesFor(caseData))));
        return terminalPages;
    }

    /**
     * The terminal pages of the saved page's own section, unless the page is one of them, which completes the
     * section.
     */
    private Set<String> terminalPagesToWithdraw(EventId eventId, String pageId, PCSCase caseData) {
        Set<String> terminalPages = new HashSet<>();
        taskListRegistry.find(eventId).ifPresent(taskList -> taskList.getSections().stream()
            .filter(section -> section.containsPage(pageId))
            .filter(section -> !section.terminalPagesFor(caseData).contains(pageId))
            .forEach(section -> terminalPages.addAll(section.allTerminalPagesFor(caseData))));
        return terminalPages;
    }

    private EventPages pagesFor(EventId eventId) {
        return taskListRegistry.find(eventId)
            .map(TaskList::getEventPages)
            .orElseGet(() -> new EventPages(Map.of(), Map.of()));
    }

    /** The flags as they are now, which a saved draft's flags may no longer be. Null when none can be read. */
    private FeatureFlags liveFeatureFlags() {
        PCSCase live = PCSCase.builder().build();
        featureFlagView.setCaseFields(live);
        return live.getFeatureFlags();
    }

    private JsonNode asJson(FeatureFlags flags) {
        return flags == null ? null : objectMapper.valueToTree(flags);
    }

    private static boolean privateLandlordJourneyIsOn(FeatureFlags liveFlags) {
        return liveFlags != null && liveFlags.getLrPrivateLandlordMakeAClaimEnabled() == VerticalYesNo.YES;
    }

    /** Show conditions refer to the feature flags, so they are evaluated against the live ones. */
    private JsonNode withLiveFlags(JsonNode data, JsonNode liveFlags) {
        if (!(data instanceof ObjectNode answers) || liveFlags == null) {
            return data;
        }
        ObjectNode copy = answers.deepCopy();
        copy.set(FEATURE_FLAGS_KEY, liveFlags);
        return copy;
    }

    private static Set<String> currentPageSet(String pageId) {
        return pageId == null ? Set.of() : Set.of(pageId);
    }

    private Set<String> readPageIds(String draftJson, String key) {
        Set<String> pageIds = new HashSet<>();
        JsonNode pages = readTree(draftJson).get(key);
        if (pages != null && pages.isArray()) {
            pages.forEach(page -> pageIds.add(page.asText()));
        }
        return pageIds;
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to read saved answers", e);
        }
    }

    private void collectRemovedPointers(JsonPointer pointer, JsonNode before, JsonNode after, Set<String> removed) {
        if (before == null || !before.isObject()) {
            return;
        }
        before.properties().forEach(field -> {
            JsonPointer fieldPointer = pointer.appendProperty(field.getKey());
            JsonNode afterValue = after == null ? null : after.get(field.getKey());
            if (afterValue == null || afterValue.isNull()) {
                removed.add(fieldPointer.toString());
            } else if (field.getValue().isObject() && afterValue.isObject()) {
                collectRemovedPointers(fieldPointer, field.getValue(), afterValue, removed);
            }
        });
    }

    private static void copyNonNullProperties(Object source, Object target) {
        BeanWrapper from = new BeanWrapperImpl(source);
        BeanWrapper to = new BeanWrapperImpl(target);
        for (PropertyDescriptor property : from.getPropertyDescriptors()) {
            String name = property.getName();
            if (from.isReadableProperty(name) && to.isWritableProperty(name)) {
                Object value = from.getPropertyValue(name);
                if (value != null) {
                    to.setPropertyValue(name, value);
                }
            }
        }
    }
}
