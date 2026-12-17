package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.introspect.AnnotatedMember;
import com.fasterxml.jackson.databind.introspect.BeanPropertyDefinition;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;
import uk.gov.hmcts.ccd.sdk.tasklist.AnswerValues;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages;
import uk.gov.hmcts.ccd.sdk.tasklist.EventPages.AnswerField;
import uk.gov.hmcts.ccd.sdk.tasklist.ShowConditionEvaluator;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders the answers of a task list event as GOV.UK summary lists, one group for each task list section.
 *
 * <p>A question is listed when its page is shown, the question itself is shown, and the answers hold a value for
 * it. Its label is the one the page asks it with. Answers that cannot be written as plain text, such as a complex
 * answer the page does not list the members of, are left out.
 *
 * <p>Lines carry no indentation and the output has no blank lines, so Manage Case's markdown handling leaves the
 * HTML alone.
 */
@Component
public class TaskListSummaryRenderer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", Locale.UK);
    private static final String LINE_BREAK = "<br>";

    private final ObjectMapper objectMapper;
    private final AddressFormatter addressFormatter;
    private final MoneyFormatter moneyFormatter;
    private final Map<JavaType, Map<String, Slot>> slotsByType = new ConcurrentHashMap<>();

    public TaskListSummaryRenderer(@Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                   AddressFormatter addressFormatter,
                                   MoneyFormatter moneyFormatter) {
        this.objectMapper = objectMapper;
        this.addressFormatter = addressFormatter;
        this.moneyFormatter = moneyFormatter;
    }

    /**
     * Where an answer is held in the case data and how its value is read.
     */
    private record Slot(JavaType type, boolean money, String declaredLabel) {
    }

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    /** A row whose label is already HTML. */
    private record Row(String labelHtml, String valueHtml) {
    }

    /**
     * Renders the answers of the sections that apply to {@code data}.
     *
     * @param pageLabels the label of each page, which names a question that has none of its own
     * @param data the case data, which decides which sections apply
     * @param answers {@code data} as JSON, which decides which pages and questions are shown
     * @return the summary, or an empty string when nothing has been answered
     */
    public <T> String render(TaskList<T> taskList, Map<String, String> pageLabels, T data, JsonNode answers) {
        EventPages pages = taskList.getEventPages();
        Set<String> hiddenPages = pages.hiddenPages(answers, Set.of());
        Map<String, Slot> slots = slotsOf(objectMapper.constructType(data.getClass()));
        Set<String> listed = new HashSet<>();

        StringBuilder html = new StringBuilder();
        for (TaskListSection<T> section : taskList.getSections()) {
            if (!section.appliesTo(data)) {
                continue;
            }
            List<Row> rows = new ArrayList<>();
            for (String pageId : section.getPageIds()) {
                if (hiddenPages.contains(pageId)) {
                    continue;
                }
                for (AnswerField field : pages.fieldsOf(pageId)) {
                    if (listed.contains(field.id()) || !isShown(field, answers)) {
                        continue;
                    }
                    List<Row> fieldRows = rowsOf(field, slots.get(field.id()), answers,
                                                 pageLabels.getOrDefault(pageId, ""));
                    if (!fieldRows.isEmpty()) {
                        listed.add(field.id());
                        rows.addAll(fieldRows);
                    }
                }
            }
            if (!rows.isEmpty()) {
                html.append("<h2 class=\"govuk-heading-m\">")
                    .append(escape(section.getTitle())).append("</h2>\n");
                html.append(listHtml(rows, "govuk-summary-list"));
            }
        }
        return html.toString();
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }

    private static boolean isShown(AnswerField field, JsonNode answers) {
        return field.showCondition() == null || ShowConditionEvaluator.isVisible(field.showCondition(), answers);
    }

    private List<Row> rowsOf(AnswerField field, Slot slot, JsonNode answers, String fallbackLabel) {
        JsonNode value = answers.get(field.id());
        if (slot == null || AnswerValues.isEmpty(value)) {
            return List.of();
        }
        if (field.label().isBlank() && value.isObject() && !isKnownObject(value) && !field.members().isEmpty()) {
            return memberRows(slot.type(), value, field.members(), answers);
        }
        String valueHtml = valueHtml(slot, value, field.members(), answers);
        if (valueHtml == null || valueHtml.isBlank()) {
            return List.of();
        }
        String label = labelHtml(field.label(), answers);
        return List.of(new Row(label == null ? escape(fallbackLabel) : label, valueHtml));
    }

    /**
     * The label as HTML with its ${field} placeholders replaced by the answers, or null when it is blank or a
     * placeholder has no answer.
     */
    private static String labelHtml(String label, JsonNode answers) {
        if (label.isBlank()) {
            return null;
        }
        StringBuilder html = new StringBuilder();
        Matcher matcher = PLACEHOLDER.matcher(label);
        int end = 0;
        while (matcher.find()) {
            JsonNode value = answers.get(matcher.group(1));
            if (AnswerValues.isEmpty(value) || !value.isValueNode()) {
                return null;
            }
            html.append(escape(label.substring(end, matcher.start())))
                .append(escape(value.asText()));
            end = matcher.end();
        }
        return html.append(escape(label.substring(end))).toString();
    }

    private List<Row> memberRows(JavaType type, JsonNode complex, List<AnswerField> members, JsonNode answers) {
        Map<String, Slot> memberSlots = slotsOf(type);
        List<Row> rows = new ArrayList<>();
        for (AnswerField member : members) {
            Slot slot = memberSlots.get(member.id());
            JsonNode value = complex.get(member.id());
            if (slot == null || !isShown(member, answers) || AnswerValues.isEmpty(value)) {
                continue;
            }
            String label = labelHtml(member.label(), answers);
            if (label == null) {
                label = labelHtml(slot.declaredLabel(), answers);
            }
            if (label == null && value.isObject() && !isKnownObject(value) && !member.members().isEmpty()) {
                rows.addAll(memberRows(slot.type(), value, member.members(), answers));
                continue;
            }
            if (label == null) {
                continue;
            }
            String valueHtml = valueHtml(slot, value, member.members(), answers);
            if (valueHtml != null && !valueHtml.isBlank()) {
                rows.add(new Row(label, valueHtml));
            }
        }
        return rows;
    }

    /**
     * The value as HTML, or null when it cannot be written cleanly.
     */
    private String valueHtml(Slot slot, JsonNode value, List<AnswerField> members, JsonNode answers) {
        if (value.isArray()) {
            return itemsHtml(slot, value, members, answers);
        }
        if (value.isObject()) {
            String known = knownObjectText(value);
            if (known != null) {
                return known;
            }
            if (members.isEmpty()) {
                return null;
            }
            List<Row> rows = memberRows(slot.type(), value, members, answers);
            return rows.isEmpty() ? null : listHtml(rows, "govuk-summary-list govuk-summary-list--no-border");
        }
        return leafText(slot, value);
    }

    private String itemsHtml(Slot slot, JsonNode items, List<AnswerField> members, JsonNode answers) {
        JavaType itemType = slot.type().getContentType();
        if (itemType == null) {
            return null;
        }
        boolean wrapped = itemType.hasRawClass(ListValue.class);
        Slot itemSlot = new Slot(wrapped ? itemType.containedType(0) : itemType, false, "");
        List<String> parts = new ArrayList<>();
        for (JsonNode item : items) {
            JsonNode element = wrapped ? item.get("value") : item;
            if (AnswerValues.isEmpty(element) || itemSlot.type() == null) {
                continue;
            }
            String part = valueHtml(itemSlot, element, members, answers);
            if (part != null && !part.isBlank()) {
                parts.add(part);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        boolean nested = parts.stream().anyMatch(part -> part.startsWith("<dl"));
        return String.join(nested ? "" : LINE_BREAK, parts);
    }

    private static boolean isKnownObject(JsonNode value) {
        return value.has("document_filename") || value.has("AddressLine1") || value.has("PostCode")
            || value.has("value") && (value.has("list_items") || value.has("listItems"));
    }

    private String knownObjectText(JsonNode value) {
        if (value.has("document_filename")) {
            return escape(value.get("document_filename").asText());
        }
        if (value.has("AddressLine1") || value.has("PostCode")) {
            AddressUK address = objectMapper.convertValue(value, AddressUK.class);
            return escape(addressFormatter.formatMediumAddress(address, ", "));
        }
        if (value.has("value") && (value.has("list_items") || value.has("listItems"))) {
            return chosenLabels(value.get("value"));
        }
        return null;
    }

    private String chosenLabels(JsonNode chosen) {
        List<String> labels = new ArrayList<>();
        if (chosen.isArray()) {
            chosen.forEach(element -> labels.add(labelOf(element)));
        } else {
            labels.add(labelOf(chosen));
        }
        labels.removeIf(String::isBlank);
        return labels.isEmpty() ? null : String.join(LINE_BREAK, labels);
    }

    private static String labelOf(JsonNode element) {
        JsonNode label = element.isObject() ? element.get("label") : element;
        return label == null || label.isNull() ? "" : escape(label.asText());
    }

    private String leafText(Slot slot, JsonNode value) {
        Class<?> raw = slot.type().getRawClass();
        String text = value.asText();
        try {
            if (slot.money()) {
                return escape(moneyFormatter.formatFee(new BigDecimal(text).movePointLeft(2)));
            }
            if (raw == YesOrNo.class || raw == Boolean.class || raw == boolean.class) {
                return "yes".equalsIgnoreCase(text) || "true".equalsIgnoreCase(text) ? "Yes" : "No";
            }
            if (raw.isEnum()) {
                return escape(enumLabel(objectMapper.convertValue(value, raw)));
            }
            if (raw == LocalDate.class) {
                return LocalDate.parse(text).format(DATE);
            }
            if (raw == LocalDateTime.class) {
                return LocalDateTime.parse(text).format(DATE_TIME);
            }
        } catch (DateTimeParseException | IllegalArgumentException e) {
            return escape(text);
        }
        return escape(text).replace("\r\n", "\n").replace("\n", LINE_BREAK);
    }

    private static String enumLabel(Object constant) {
        if (constant instanceof HasLabel hasLabel && hasLabel.getLabel() != null) {
            return hasLabel.getLabel();
        }
        String name = ((Enum<?>) constant).name().replace('_', ' ').toLowerCase(Locale.UK);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static String listHtml(List<Row> rows, String classes) {
        StringBuilder html = new StringBuilder("<dl class=\"" + classes + "\">\n");
        rows.forEach(row -> html
            .append("<div class=\"govuk-summary-list__row\">\n")
            .append("<dt class=\"govuk-summary-list__key\">").append(row.labelHtml())
            .append("</dt>\n")
            .append("<dd class=\"govuk-summary-list__value\">").append(row.valueHtml()).append("</dd>\n")
            .append("</div>\n"));
        return html.append("</dl>\n").toString();
    }

    private Map<String, Slot> slotsOf(JavaType type) {
        return slotsByType.computeIfAbsent(type, key -> {
            Map<String, Slot> slots = new HashMap<>();
            collectSlots(key, "", slots);
            return slots;
        });
    }

    /**
     * The keys a type's properties have in JSON, where the properties of an unwrapped object appear flat with
     * their prefix.
     */
    private void collectSlots(JavaType type, String prefix, Map<String, Slot> slots) {
        BeanDescription description = objectMapper.getSerializationConfig().introspect(type);
        for (BeanPropertyDefinition property : description.findProperties()) {
            AnnotatedMember accessor = property.getAccessor();
            if (accessor == null) {
                continue;
            }
            JsonUnwrapped unwrapped = accessor.getAnnotation(JsonUnwrapped.class);
            if (unwrapped != null && unwrapped.enabled()) {
                collectSlots(property.getPrimaryType(), prefix + unwrapped.prefix(), slots);
            } else {
                slots.put(prefix + property.getName(),
                          new Slot(property.getPrimaryType(), isMoney(accessor), declaredLabel(accessor)));
            }
        }
    }

    private static String declaredLabel(AnnotatedMember accessor) {
        CCD ccd = accessor.getAnnotation(CCD.class);
        return ccd == null ? "" : ccd.label();
    }

    private static boolean isMoney(AnnotatedMember accessor) {
        CCD ccd = accessor.getAnnotation(CCD.class);
        return accessor.hasAnnotation(JacksonMoneyGBP.class) || ccd != null && ccd.typeOverride() == FieldType.MoneyGBP;
    }
}
