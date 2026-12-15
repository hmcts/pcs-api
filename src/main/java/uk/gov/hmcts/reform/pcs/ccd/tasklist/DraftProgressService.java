package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.beans.PropertyDescriptor;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps a task list event's draft complete and records which pages have been saved. Citizens are left as they were:
 * their drafts are only patched.
 *
 * <p>Manage Case removes the answers of pages the user has not visited in the current session, and of pages that
 * are hidden, before it sends a mid-event or submit payload. So a user who enters at a task list section sends none
 * of the earlier sections' answers, and a draft keeps answers that were given before a page became hidden.
 * {@link #mergeSavedAnswers} puts the saved draft back underneath the payload, leaving out the answers of hidden
 * pages and of the page being continued.
 */
@Service
public class DraftProgressService {

    /** Used only to route the legacy resume page, and not answers to bring back. */
    private static final Set<String> TRANSIENT_KEYS = Set.of("resumeClaimKeepAnswers", "hasUnsubmittedCaseData");

    private final DraftCaseDataService draftCaseDataService;
    private final DraftCaseJsonMerger draftCaseJsonMerger;
    private final ObjectMapper objectMapper;
    private final TaskListRegistry taskListRegistry;
    private final SecurityContextService securityContextService;
    private final FeatureFlagView featureFlagView;

    public DraftProgressService(DraftCaseDataService draftCaseDataService,
                                DraftCaseJsonMerger draftCaseJsonMerger,
                                @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                TaskListRegistry taskListRegistry,
                                SecurityContextService securityContextService,
                                FeatureFlagView featureFlagView) {
        this.draftCaseDataService = draftCaseDataService;
        this.draftCaseJsonMerger = draftCaseJsonMerger;
        this.objectMapper = objectMapper;
        this.taskListRegistry = taskListRegistry;
        this.securityContextService = securityContextService;
        this.featureFlagView = featureFlagView;
    }

    public <T> void mergeSavedAnswers(long caseReference, EventId eventId, T caseData) {
        mergeSavedAnswers(caseReference, eventId, null, caseData);
    }

    /**
     * Fills {@code caseData} in place from the saved draft, where the payload has no value of its own.
     * Values in the payload always win. Fields the draft does not persist, such as derived markdown, are left
     * as the payload has them.
     *
     * <p>The draft's values are not used for the page being continued, which owns those keys so what the payload
     * has for them, including nothing, is what the user answered, nor for pages whose show condition is false.
     *
     * <p>The merged answers are read into a new object and copied across, because Jackson's update-in-place
     * ignores {@code @JsonUnwrapped} fields, which most of the claim is made of.
     *
     * @param currentPageId the page being continued, or null
     */
    @SuppressWarnings("unchecked")
    public <T> void mergeSavedAnswers(long caseReference, EventId eventId, String currentPageId, T caseData) {
        if (securityContextService.isCitizen()) {
            return;
        }
        draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId).ifPresent(savedJson -> {
            try {
                EventPages pages = pagesFor(eventId);
                ObjectNode draft = (ObjectNode) objectMapper.readTree(savedJson);
                draft.remove(TRANSIENT_KEYS);
                draft.remove(pages.ownedKeys(currentPageId));

                String payloadJson = objectMapper.writeValueAsString(caseData);
                JsonNode merged = objectMapper.readTree(draftCaseJsonMerger.mergeJson(
                    objectMapper.writeValueAsString(draft), payloadJson));

                Set<String> hiddenKeys = pages.answerKeysOf(
                    pages.hiddenPages(withFeatureFlags(merged), currentPageSet(currentPageId)));
                if (!hiddenKeys.isEmpty()) {
                    draft.remove(hiddenKeys);
                    merged = objectMapper.readTree(draftCaseJsonMerger.mergeJson(
                        objectMapper.writeValueAsString(draft), payloadJson));
                }
                copyNonNullProperties(objectMapper.treeToValue(merged, (Class<T>) caseData.getClass()), caseData);
            } catch (JsonProcessingException e) {
                throw new UnsubmittedDataException("Failed to read saved answers", e);
            }
        });
    }

    public <T> JsonNode snapshot(T caseData) {
        return objectMapper.valueToTree(caseData);
    }

    /**
     * Saves the answers and, when {@code pageAccepted}, records {@code pageId} as saved.
     *
     * <p>Answers that were in {@code before} but a callback has since cleared are removed from the draft, because a
     * patch of non-null values cannot clear them. So are the keys the page owns that are now empty, which the user
     * cleared, and the answers of pages whose show condition is now false. A page that loses answers this way is
     * no longer recorded as saved.
     */
    public <T> void saveAnswers(long caseReference, EventId eventId, String pageId, boolean pageAccepted,
                                T caseData, JsonNode before) {
        if (securityContextService.isCitizen()) {
            draftCaseDataService.patchUnsubmittedEventData(caseReference, caseData, eventId);
            return;
        }

        EventPages pages = pagesFor(eventId);
        JsonNode after = snapshot(caseData);

        Set<String> clearedByCallback = new HashSet<>();
        collectRemovedPointers("", before, after, clearedByCallback);
        Set<String> removed = new HashSet<>(clearedByCallback);

        pages.ownedKeys(pageId).stream()
            .filter(key -> isEmpty(after.get(key)))
            .forEach(key -> removed.add("/" + escape(key)));

        Set<String> hiddenPages = pages.hiddenPages(withFeatureFlags(after), currentPageSet(pageId));
        Set<String> hiddenKeys = pages.answerKeysOf(hiddenPages);
        hiddenKeys.forEach(key -> removed.add("/" + escape(key)));

        Set<String> clearedKeys = new HashSet<>(hiddenKeys);
        clearedByCallback.forEach(pointer -> clearedKeys.add(topLevelKey(pointer)));
        Set<String> unsaved = pages.pagesOwning(clearedKeys, pageId);
        unsaved.addAll(hiddenPages);

        draftCaseDataService.patchUnsubmittedEventData(
            caseReference, caseData, eventId,
            new DraftChanges(pageAccepted && pageId != null ? Set.of(pageId) : Set.of(), removed, unsaved));
    }

    /**
     * Removes the keys from the draft without changing any other answer.
     */
    public void discardFromDraft(long caseReference, EventId eventId, Set<String> keys) {
        Set<String> pointers = new HashSet<>();
        keys.forEach(key -> pointers.add("/" + escape(key)));
        draftCaseDataService.patchUnsubmittedEventData(
            caseReference, Map.of(), eventId, new DraftChanges(Set.of(), pointers));
    }

    public Set<String> savedPageIds(long caseReference, EventId eventId) {
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId)
            .map(this::readSavedPageIds)
            .orElse(Set.of());
    }

    /**
     * The saved pages that are shown for {@code answers}: a hidden page counts for nothing.
     */
    public Set<String> savedVisiblePageIds(long caseReference, EventId eventId, PCSCase answers) {
        Set<String> saved = new HashSet<>(savedPageIds(caseReference, eventId));
        saved.removeAll(pagesFor(eventId).hiddenPages(withFeatureFlags(snapshot(answers)), Set.of()));
        return saved;
    }

    private EventPages pagesFor(EventId eventId) {
        return taskListRegistry.find(eventId)
            .map(TaskList::getEventPages)
            .orElseGet(() -> new EventPages(Map.of(), Map.of()));
    }

    /** Show conditions refer to the feature flags, which a payload may not carry. */
    private JsonNode withFeatureFlags(JsonNode data) {
        if (!(data instanceof ObjectNode answers) || answers.has("featureFlags")) {
            return data;
        }
        PCSCase flags = PCSCase.builder().build();
        featureFlagView.setCaseFields(flags);
        ObjectNode copy = answers.deepCopy();
        copy.set("featureFlags", objectMapper.valueToTree(flags.getFeatureFlags()));
        return copy;
    }

    private static Set<String> currentPageSet(String pageId) {
        return pageId == null ? Set.of() : Set.of(pageId);
    }

    private Set<String> readSavedPageIds(String draftJson) {
        try {
            Set<String> pageIds = new HashSet<>();
            JsonNode pages = Optional.ofNullable(objectMapper.readTree(draftJson))
                .map(draft -> draft.get(DraftChanges.SAVED_PAGE_IDS_KEY))
                .orElse(null);
            if (pages != null && pages.isArray()) {
                pages.forEach(page -> pageIds.add(page.asText()));
            }
            return pageIds;
        } catch (JsonProcessingException e) {
            throw new UnsubmittedDataException("Failed to read saved answers", e);
        }
    }

    private static boolean isEmpty(JsonNode value) {
        return value == null
            || value.isNull()
            || (value.isTextual() && value.asText().isEmpty())
            || ((value.isArray() || value.isObject()) && value.isEmpty());
    }

    private void collectRemovedPointers(String pointer, JsonNode before, JsonNode after, Set<String> removed) {
        if (before == null || !before.isObject()) {
            return;
        }
        before.properties().forEach(field -> {
            String fieldPointer = pointer + "/" + escape(field.getKey());
            JsonNode afterValue = after == null ? null : after.get(field.getKey());
            if (afterValue == null || afterValue.isNull()) {
                removed.add(fieldPointer);
            } else if (field.getValue().isObject() && afterValue.isObject()) {
                collectRemovedPointers(fieldPointer, field.getValue(), afterValue, removed);
            }
        });
    }

    private static String topLevelKey(String pointer) {
        String withoutSlash = pointer.substring(1);
        int next = withoutSlash.indexOf('/');
        String key = next < 0 ? withoutSlash : withoutSlash.substring(0, next);
        return key.replace("~1", "/").replace("~0", "~");
    }

    private static String escape(String key) {
        return key.replace("~", "~0").replace("/", "~1");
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
