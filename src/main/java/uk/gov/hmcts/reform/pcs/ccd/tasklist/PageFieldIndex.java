package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which case data keys each page of an event owns, read from the SDK's field collection. The field IDs there are
 * the JSON keys of the case data: fields of {@code @JsonUnwrapped} objects appear flat with their prefix, and a
 * complex field appears under its own name.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageFieldIndex {

    /**
     * Keys that appear on exactly one page, by page. A key shown on several pages is left out, because the answer
     * on any one of them is not the whole story.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static Map<String, Set<String>> ownedByPage(FieldCollection fieldCollection) {
        Map<String, Set<String>> pagesByField = new HashMap<>();
        if (fieldCollection != null && fieldCollection.getFields() != null) {
            for (Field.FieldBuilder builder : fieldCollection.getFields()) {
                Field field = builder.build();
                if (field.getPage() != null && field.getId() != null) {
                    pagesByField.computeIfAbsent(field.getId(), id -> new HashSet<>()).add(field.getPage());
                }
            }
        }

        Map<String, Set<String>> ownedByPage = new HashMap<>();
        pagesByField.forEach((fieldId, pages) -> {
            if (pages.size() == 1) {
                ownedByPage.computeIfAbsent(pages.iterator().next(), page -> new HashSet<>()).add(fieldId);
            }
        });
        return ownedByPage;
    }
}
