package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Component
public class DraftCaseJsonMerger {

    private static final Set<String> REPLACE_FIELDS = Set.of("address");


    private final ObjectMapper objectMapper;

    public DraftCaseJsonMerger(@Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Peforms a merge of case data from `patchJson` onto `baseJson`.
     * @param baseJson The JSON string to merge onto
     * @param patchJson The updated JSON data to apply
     * @return A string containing the merged JSON
     * @throws JsonProcessingException If the JSON strings could not be parsed or written back
     *     to a string value after being combined
     */
    public String mergeJson(String baseJson, String patchJson) throws JsonProcessingException {
        JsonNode base = objectMapper.readValue(baseJson, JsonNode.class);
        JsonNode patch = objectMapper.readValue(patchJson, JsonNode.class);

        applyReplaceRulesRecursively(base, patch);

        JsonNode merged = objectMapper.readerForUpdating(base)
            .readValue(patchJson);

        return objectMapper.writeValueAsString(merged);
    }

    /**
     * Applies {@code changes} to a draft's JSON: deletes the removed values and adds the saved pages to the
     * pages already recorded.
     */
    public String applyChanges(String draftJson, DraftChanges changes) throws JsonProcessingException {
        if (changes.isEmpty()) {
            return draftJson;
        }
        JsonNode draft = objectMapper.readTree(draftJson);
        if (!(draft instanceof ObjectNode draftObject)) {
            return draftJson;
        }

        changes.removedPointers().forEach(pointer -> remove(draftObject, JsonPointer.compile(pointer)));
        recordSavedPages(draftObject, changes);

        return objectMapper.writeValueAsString(draftObject);
    }

    /**
     * Deletes the top-level keys from a draft's JSON, so a patch can replace them wholesale.
     */
    public String removeKeys(String draftJson, Set<String> keys) throws JsonProcessingException {
        JsonNode draft = objectMapper.readTree(draftJson);
        if (draft instanceof ObjectNode draftObject) {
            draftObject.remove(keys);
            return objectMapper.writeValueAsString(draftObject);
        }
        return draftJson;
    }

    private void remove(ObjectNode draft, JsonPointer pointer) {
        JsonNode parent = draft.at(pointer.head());
        if (parent instanceof ObjectNode parentObject) {
            parentObject.remove(pointer.last().getMatchingProperty());
        }
    }

    private void recordSavedPages(ObjectNode draft, DraftChanges changes) {
        if (changes.savedPageIds().isEmpty() && changes.unsavedPageIds().isEmpty()) {
            return;
        }
        Set<String> pages = pageIdsAt(draft, DraftChanges.SAVED_PAGE_IDS_KEY);
        pages.removeAll(changes.unsavedPageIds());
        pages.addAll(changes.savedPageIds());
        writePageIds(draft, DraftChanges.SAVED_PAGE_IDS_KEY, pages);

        if (!changes.savedPageIds().isEmpty()) {
            Set<String> everSaved = pageIdsAt(draft, DraftChanges.EVER_SAVED_PAGE_IDS_KEY);
            everSaved.addAll(changes.savedPageIds());
            writePageIds(draft, DraftChanges.EVER_SAVED_PAGE_IDS_KEY, everSaved);
        }
    }

    private Set<String> pageIdsAt(ObjectNode draft, String key) {
        Set<String> pages = new TreeSet<>();
        if (draft.get(key) instanceof ArrayNode existingPages) {
            existingPages.forEach(page -> pages.add(page.asText()));
        }
        return pages;
    }

    private void writePageIds(ObjectNode draft, String key, Set<String> pages) {
        ArrayNode written = draft.putArray(key);
        pages.forEach(written::add);
    }

    /**
     * Clears fields in the base JSON where the patch contains an address object.
     * Fully replaces the old fields rather than merging individual fields.
     */
    private void applyReplaceRulesRecursively(JsonNode base, JsonNode patch) {
        if (!patch.isObject() || !base.isObject()) {
            return;
        }

        Iterator<Map.Entry<String, JsonNode>> fields = patch.properties().iterator();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String fieldName = field.getKey();
            JsonNode patchChild = field.getValue();

            if (base.has(fieldName)) {
                JsonNode baseChild = base.get(fieldName);

                if (REPLACE_FIELDS.contains(fieldName.toLowerCase())
                    && patchChild.isObject()
                    && base instanceof ObjectNode) {

                    ((ObjectNode) base).set(fieldName, objectMapper.createObjectNode());

                } else {
                    applyReplaceRulesRecursively(baseChild, patchChild);
                }
            }
        }
    }

}
