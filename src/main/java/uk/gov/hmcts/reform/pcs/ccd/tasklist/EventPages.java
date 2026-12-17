package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.StreamSupport;

/**
 * What an event's pages ask for and when they are shown, read from the SDK's field collection. Only a page's
 * editable fields, those the user can answer, count as the page's own; a read-only or never-shown field is routing
 * state that Manage Case leaves out of a payload.
 *
 * <p>The field IDs there are the JSON keys of the case data: fields of {@code @JsonUnwrapped} objects appear flat
 * with their prefix, and a complex field appears under its own name.
 */
public final class EventPages {

    /** The options of a list field, which are on offer, and the same for every user, rather than chosen. */
    static final Set<String> LIST_OPTION_KEYS = Set.of("listItems", "list_items");

    private final Map<String, Set<String>> ownedKeys;
    private final Map<String, String> showConditions;
    private final Map<String, Set<String>> editableMembers;
    private final Set<String> keysUsedInConditions;
    private final Map<String, List<AnswerField>> pageFields;
    private final Map<String, String> pageLabels;

    /**
     * A question the user answers on a page.
     *
     * @param id the key of the answer in the case data
     * @param label the question as the page asks it, blank when the field is labelled by its members
     * @param showCondition when the question is shown, or null when always
     * @param members for a complex answer, the members the user can answer
     * @param mandatory whether the user must answer the question when it is shown
     */
    public record AnswerField(String id, String label, String showCondition, List<AnswerField> members,
                              boolean mandatory) {

        public AnswerField(String id, String label, String showCondition, List<AnswerField> members) {
            this(id, label, showCondition, members, false);
        }
    }

    public EventPages(Map<String, Set<String>> ownedKeys, Map<String, String> showConditions) {
        this(ownedKeys, showConditions, Map.of());
    }

    /**
     * The pages of an event, with the members of its complex keys that the user can answer.
     *
     * @param editableMembers for a complex key, the members of it the user can answer; the others are read-only or
     *     never shown, and are worked out by the service
     */
    public EventPages(Map<String, Set<String>> ownedKeys, Map<String, String> showConditions,
                      Map<String, Set<String>> editableMembers) {
        this(ownedKeys, showConditions, editableMembers, Map.of(), Map.of());
    }

    public EventPages(Map<String, Set<String>> ownedKeys, Map<String, String> showConditions,
                      Map<String, Set<String>> editableMembers, Map<String, List<AnswerField>> pageFields,
                      Map<String, String> pageLabels) {
        this.ownedKeys = ownedKeys;
        this.showConditions = showConditions;
        this.editableMembers = editableMembers;
        this.pageFields = pageFields;
        this.pageLabels = pageLabels;
        this.keysUsedInConditions = keysUsedIn(showConditions);
    }

    /**
     * An editable key that appears on exactly one page belongs to that page. A key shown on several pages is left
     * out, because the answer on any one of them is not the whole story.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static EventPages from(FieldCollection fieldCollection) {
        Map<String, Set<String>> pagesByKey = new HashMap<>();
        Set<String> editableKeys = new HashSet<>();
        Map<String, String> conditions = new HashMap<>();
        Map<String, List<AnswerField>> answerFields = new HashMap<>();
        Map<String, List<AnswerField>> membersByRoot = membersByRoot(fieldCollection);
        if (fieldCollection != null) {
            if (fieldCollection.getFields() != null) {
                for (Field.FieldBuilder builder : fieldCollection.getFields()) {
                    Field field = builder.build();
                    if (field.getPage() != null && field.getId() != null) {
                        pagesByKey.computeIfAbsent(field.getId(), id -> new HashSet<>()).add(field.getPage());
                        if (isEditable(field)) {
                            editableKeys.add(field.getId());
                            answerFields.computeIfAbsent(field.getPage(), page -> new ArrayList<>())
                                .add(answerField(field, membersByRoot));
                        }
                    }
                }
            }
            if (fieldCollection.getPageShowConditions() != null) {
                conditions.putAll(fieldCollection.getPageShowConditions());
            }
        }

        Map<String, Set<String>> owned = new HashMap<>();
        pagesByKey.forEach((key, pages) -> {
            if (pages.size() == 1 && editableKeys.contains(key)) {
                owned.computeIfAbsent(pages.iterator().next(), page -> new HashSet<>()).add(key);
            }
        });
        Map<String, String> labels = fieldCollection != null && fieldCollection.getPageLabels() != null
            ? Map.copyOf(fieldCollection.getPageLabels())
            : Map.of();
        return new EventPages(owned, conditions, editableMembersOf(fieldCollection), answerFields, labels);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static AnswerField answerField(Field field, Map<String, List<AnswerField>> membersByRoot) {
        return new AnswerField(field.getId(), labelOf(field), field.getShowCondition(),
                               membersByRoot.getOrDefault(field.getId(), List.of()),
                               field.getContext() == DisplayContext.Mandatory);
    }

    @SuppressWarnings("rawtypes")
    private static String labelOf(Field field) {
        if (field.getCaseEventFieldLabel() != null && !field.getCaseEventFieldLabel().isBlank()) {
            return field.getCaseEventFieldLabel().strip();
        }
        return field.getLabel() == null ? "" : field.getLabel().strip();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map<String, List<AnswerField>> membersByRoot(FieldCollection fieldCollection) {
        Map<String, List<AnswerField>> members = new HashMap<>();
        if (fieldCollection != null && fieldCollection.getComplexFields() != null) {
            for (FieldCollection.FieldCollectionBuilder complex : fieldCollection.getComplexFields()) {
                FieldCollection built = complex.build();
                members.putIfAbsent(built.getRootFieldname(), membersOf(built));
            }
        }
        return members;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static List<AnswerField> membersOf(FieldCollection complex) {
        Map<String, List<AnswerField>> nested = membersByRoot(complex);
        List<AnswerField> members = new ArrayList<>();
        if (complex.getFields() != null) {
            for (Field.FieldBuilder builder : complex.getFields()) {
                Field field = builder.build();
                if (isEditable(field)) {
                    members.add(answerField(field, nested));
                }
            }
        }
        // a complex member of a complex is not registered as a field, only as a scope of its own
        nested.forEach((root, nestedMembers) -> {
            if (members.stream().noneMatch(member -> member.id().equals(root))) {
                members.add(new AnswerField(root, "", null, nestedMembers));
            }
        });
        return members;
    }

    /**
     * The questions a page asks the user, in the order the page shows them.
     */
    public List<AnswerField> fieldsOf(String pageId) {
        return pageFields.getOrDefault(pageId, List.of());
    }

    public String pageLabel(String pageId) {
        return pageLabels.getOrDefault(pageId, "");
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Map<String, Set<String>> editableMembersOf(FieldCollection fieldCollection) {
        Map<String, Set<String>> members = new HashMap<>();
        if (fieldCollection != null && fieldCollection.getComplexFields() != null) {
            for (FieldCollection.FieldCollectionBuilder complex : fieldCollection.getComplexFields()) {
                FieldCollection built = complex.build();
                Set<String> editable = members.computeIfAbsent(built.getRootFieldname(), root -> new HashSet<>());
                for (Field.FieldBuilder member : built.getFields()) {
                    Field field = member.build();
                    if (isEditable(field)) {
                        editable.add(field.getId());
                    }
                }
                if (built.getComplexFields() != null) {
                    for (FieldCollection.FieldCollectionBuilder nested : built.getComplexFields()) {
                        editable.add(nested.build().getRootFieldname());
                    }
                }
            }
        }
        return members;
    }

    /**
     * The members of a complex key that the user can answer, or empty when nothing is known about its members, in
     * which case the whole key is the user's.
     */
    public Optional<Set<String>> editableMembers(String key) {
        return Optional.ofNullable(editableMembers.get(key));
    }

    /**
     * Removes the answers held under {@code keys}: the whole key, except that a complex key with known members loses
     * only the members the user can answer, so what is worked out for the others stays. A list is one answer, so it
     * goes whole.
     */
    public void removeAnswers(ObjectNode data, Set<String> keys) {
        for (String key : keys) {
            Optional<Set<String>> members = editableMembers(key);
            if (members.isPresent() && data.get(key) instanceof ObjectNode complex) {
                complex.remove(members.get());
            } else if (members.isEmpty() || data.get(key) != null && !data.get(key).isObject()) {
                data.remove(key);
            }
        }
    }

    @SuppressWarnings("rawtypes")
    private static boolean isEditable(Field field) {
        DisplayContext context = field.getContext();
        return context != DisplayContext.ReadOnly && !ShowConditions.NEVER_SHOW.equals(field.getShowCondition());
    }

    /**
     * Whether the page asks the user a question: it owns at least one editable key.
     */
    public boolean isQuestionPage(String pageId) {
        return !ownedKeys(pageId).isEmpty();
    }

    /**
     * Whether the page's questions are answered in {@code data}. A page with mandatory questions that are shown is
     * answered when each has a value. A page with none, whose questions are all optional, is answered when any has a
     * value, or when {@code visited}, since leaving every optional question blank is an answer.
     */
    public boolean isAnswered(String pageId, JsonNode data, boolean visited) {
        Set<String> owned = ownedKeys(pageId);
        Tally tally = new Tally();
        fieldsOf(pageId).stream()
            .filter(field -> owned.contains(field.id()))
            .forEach(field -> tally.add(field, data, data));
        if (tally.mandatory > 0) {
            return tally.missing == 0;
        }
        return tally.valued > 0 || visited;
    }

    private static final class Tally {
        private int mandatory;
        private int missing;
        private int valued;

        void add(AnswerField field, JsonNode container, JsonNode data) {
            if (!ShowConditionEvaluator.isVisible(field.showCondition(), data)) {
                return;
            }
            JsonNode value = container == null ? null : container.get(field.id());
            if (!field.members().isEmpty() && (value == null || value.isObject())) {
                field.members().forEach(member -> add(member, value, data));
                return;
            }
            boolean filled = hasValue(value);
            if (field.mandatory()) {
                mandatory++;
                if (!filled) {
                    missing++;
                }
            }
            if (filled) {
                valued++;
            }
        }
    }

    /**
     * Whether the answer holds anything the user chose. The options of a list are offered, not chosen.
     */
    static boolean hasValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return false;
        }
        if (value.isTextual()) {
            return !AnswerValues.isEmpty(value);
        }
        if (value.isArray()) {
            return StreamSupport.stream(value.spliterator(), false).anyMatch(EventPages::hasValue);
        }
        if (value.isObject()) {
            return value.properties().stream()
                .filter(entry -> !LIST_OPTION_KEYS.contains(entry.getKey()))
                .anyMatch(entry -> hasValue(entry.getValue()));
        }
        return true;
    }

    public Set<String> ownedKeys(String pageId) {
        return pageId == null ? Set.of() : ownedKeys.getOrDefault(pageId, Set.of());
    }

    /**
     * Pages whose show condition is false for {@code data}. A page whose condition cannot be understood counts as
     * shown.
     *
     * @param exceptPages pages never reported as hidden, such as the one the user is on
     */
    public Set<String> hiddenPages(JsonNode data, Set<String> exceptPages) {
        Set<String> hidden = new TreeSet<>();
        showConditions.forEach((pageId, condition) -> {
            if (!exceptPages.contains(pageId) && !ShowConditionEvaluator.isVisible(condition, data)) {
                hidden.add(pageId);
            }
        });
        return hidden;
    }

    /**
     * The keys of {@code hiddenPages} that hold answers. A key that other pages' conditions are decided by is
     * state, such as a flag a callback works out, so it stays.
     */
    public Set<String> answerKeysOf(Set<String> hiddenPages) {
        Set<String> keys = new HashSet<>();
        hiddenPages.forEach(page -> keys.addAll(ownedKeys(page)));
        keys.removeAll(keysUsedInConditions);
        return keys;
    }

    /**
     * Every key the given pages own, whatever other conditions refer to it.
     */
    public Set<String> ownedKeysOf(Set<String> pages) {
        Set<String> keys = new HashSet<>();
        pages.forEach(page -> keys.addAll(ownedKeys(page)));
        return keys;
    }

    /**
     * Pages that own at least one of {@code keys}, other than {@code exceptPage}.
     */
    public Set<String> pagesOwning(Set<String> keys, String exceptPage) {
        Set<String> pages = new HashSet<>();
        ownedKeys.forEach((page, pageKeys) -> {
            if (!page.equals(exceptPage) && pageKeys.stream().anyMatch(keys::contains)) {
                pages.add(page);
            }
        });
        return pages;
    }

    private static Set<String> keysUsedIn(Map<String, String> conditions) {
        Set<String> keys = new HashSet<>();
        conditions.values().forEach(condition -> {
            try {
                ShowConditionEvaluator.fieldReferences(condition)
                    .forEach(reference -> keys.add(reference.split("\\.")[0]));
            } catch (IllegalArgumentException e) {
                // an unreadable condition is treated as always true, so it decides nothing
            }
        });
        return keys;
    }
}
