package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftChanges;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;

import java.beans.PropertyDescriptor;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Keeps a task list event's draft complete and records which pages have been saved.
 *
 * <p>Manage Case removes the answers of pages the user has not visited in the current session before it sends a
 * mid-event or submit payload, so a user who enters at a task list section sends none of the earlier sections'
 * answers. {@link #mergeSavedAnswers} puts the saved draft back underneath the payload.
 */
@Service
public class DraftProgressService {

    private final DraftCaseDataService draftCaseDataService;
    private final DraftCaseJsonMerger draftCaseJsonMerger;
    private final ObjectMapper objectMapper;

    public DraftProgressService(DraftCaseDataService draftCaseDataService,
                                DraftCaseJsonMerger draftCaseJsonMerger,
                                @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper) {
        this.draftCaseDataService = draftCaseDataService;
        this.draftCaseJsonMerger = draftCaseJsonMerger;
        this.objectMapper = objectMapper;
    }

    /**
     * Fills {@code caseData} in place from the saved draft, where the payload has no value of its own.
     * Values in the payload always win. Fields the draft does not persist, such as derived markdown, are left
     * as the payload has them.
     *
     * <p>The merged answers are read into a new object and copied across, because Jackson's update-in-place
     * ignores {@code @JsonUnwrapped} fields, which most of the claim is made of.
     */
    public <T> void mergeSavedAnswers(long caseReference, EventId eventId, T caseData) {
        mergeSavedAnswers(caseReference, eventId, caseData, Set.of());
    }

    /**
     * As above, but the draft's values for {@code excludedKeys} are not used. The page being continued owns those
     * keys, so what the payload has for them, including nothing, is what the user answered.
     */
    @SuppressWarnings("unchecked")
    public <T> void mergeSavedAnswers(long caseReference, EventId eventId, T caseData, Set<String> excludedKeys) {
        draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId).ifPresent(savedJson -> {
            try {
                String draftJson = withoutKeys(savedJson, excludedKeys);
                String merged = draftCaseJsonMerger.mergeJson(draftJson, objectMapper.writeValueAsString(caseData));
                copyNonNullProperties(objectMapper.readValue(merged, (Class<T>) caseData.getClass()), caseData);
            } catch (JsonProcessingException e) {
                throw new UnsubmittedDataException("Failed to read saved answers", e);
            }
        });
    }

    private String withoutKeys(String json, Set<String> keys) throws JsonProcessingException {
        if (keys.isEmpty()) {
            return json;
        }
        JsonNode draft = objectMapper.readTree(json);
        if (draft instanceof ObjectNode draftObject) {
            draftObject.remove(keys);
            return objectMapper.writeValueAsString(draftObject);
        }
        return json;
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

    public <T> JsonNode snapshot(T caseData) {
        return objectMapper.valueToTree(caseData);
    }

    /**
     * Saves the answers and records {@code pageId} as saved. Answers that were in {@code before} but a callback
     * has since cleared are removed from the draft too, because a patch of non-null values cannot clear them.
     *
     * <p>The keys the page owns are the user's answer: any that is empty after the callback is removed from the
     * draft too, so a value the user cleared is not brought back by a later merge.
     *
     * @param pageId the page to record as saved, or null to save the answers without recording a page
     * @param pageKeys the case data keys only this page asks for
     */
    public <T> void saveAnswers(long caseReference, EventId eventId, String pageId, T caseData, JsonNode before,
                                Set<String> pageKeys) {
        JsonNode after = snapshot(caseData);
        Set<String> removed = new HashSet<>();
        collectRemovedPointers("", before, after, removed);
        pageKeys.stream()
            .filter(key -> isEmpty(after.get(key)))
            .forEach(key -> removed.add("/" + escape(key)));

        DraftChanges changes = new DraftChanges(pageId == null ? Set.of() : Set.of(pageId), removed);
        draftCaseDataService.patchUnsubmittedEventData(caseReference, caseData, eventId, changes);
    }

    public Set<String> savedPageIds(long caseReference, EventId eventId) {
        return draftCaseDataService.getUnsubmittedCaseDataJson(caseReference, eventId)
            .map(this::readSavedPageIds)
            .orElse(Set.of());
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

    private static String escape(String key) {
        return key.replace("~", "~0").replace("/", "~1");
    }
}
