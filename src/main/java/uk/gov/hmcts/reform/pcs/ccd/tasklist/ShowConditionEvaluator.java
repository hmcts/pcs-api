package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Evaluates CCD show conditions against case data JSON the way Manage Case does, mirroring ccd-case-ui-toolkit's
 * {@code ConditionParser} (condition.peggy and condition-parser.service.ts).
 *
 * <p>Joins have no precedence: terms fold strictly left to right, so {@code A OR B AND C} is
 * {@code (A OR B) AND C}, and bracketed groups are evaluated first. The comparison rules are Manage Case's:
 * <ul>
 *   <li>a dynamic list field compares its {@code value.code};</li>
 *   <li>an expected value containing a comma is a comparison of sorted lists;</li>
 *   <li>a trailing {@code *} means "starts with" for {@code =} and "any value" for {@code !=};</li>
 *   <li>{@code !=} compares trimmed strings;</li>
 *   <li>{@code =} is JavaScript's loose equality, and an empty expected value matches a field with no value;</li>
 *   <li>{@code CONTAINS} searches a list field's comma-joined values with the expected value as a regex.</li>
 * </ul>
 *
 * <p>The one deliberate difference is that the draft writes {@code YesOrNo} as {@code YES} and {@code NO}, where
 * Manage Case holds {@code Yes} and {@code No}. A field value of exactly {@code YES} or {@code NO} is therefore
 * compared as {@code Yes} or {@code No} when the expected value is exactly {@code Yes} or {@code No}. Nothing else
 * is compared ignoring case.
 */
@Slf4j
public final class ShowConditionEvaluator {

    private static final String EQUALS = "=";
    private static final String NOT_EQUALS = "!=";
    private static final String CONTAINS = "CONTAINS";
    private static final String AND = "AND";
    private static final String OR = "OR";
    private static final String OBJECT_AS_TEXT = "[object Object]";

    private ShowConditionEvaluator() {
    }

    /**
     * Whether a page with this condition is shown. A page with no condition is shown, and so is one whose
     * condition cannot be understood, which is logged.
     */
    public static boolean isVisible(String condition, JsonNode data) {
        if (condition == null || condition.isBlank()) {
            return true;
        }
        try {
            return evaluate(condition, data);
        } catch (IllegalArgumentException e) {
            log.warn("Treating page as visible, as its show condition could not be evaluated: {} ({})",
                     condition, e.getMessage());
            return true;
        }
    }

    /**
     * Whether the condition holds for the data.
     *
     * @throws IllegalArgumentException if the condition is not in the supported syntax, or cannot be compared
     */
    public static boolean evaluate(String condition, JsonNode data) {
        return evaluateGroup(parse(condition), data);
    }

    /**
     * The fields a condition refers to.
     *
     * @throws IllegalArgumentException if the condition is not in the supported syntax
     */
    public static Set<String> fieldReferences(String condition) {
        Set<String> references = new LinkedHashSet<>();
        collectReferences(parse(condition), references);
        return references;
    }

    private static List<Object> parse(String condition) {
        Parser parser = new Parser(condition.replace(CONTAINS, " " + CONTAINS).trim());
        List<Object> items = parser.formula();
        parser.expectEnd();
        return items;
    }

    private static void collectReferences(List<Object> items, Set<String> references) {
        for (Object item : items) {
            if (item instanceof Comparison comparison) {
                references.add(comparison.field());
            } else if (item instanceof Group group) {
                collectReferences(group.items(), references);
            }
        }
    }

    private static boolean evaluateGroup(List<Object> items, JsonNode data) {
        boolean accumulator = true;
        for (int index = 0; index < items.size(); index++) {
            Object item = items.get(index);
            if (item instanceof String) {
                continue;
            }
            boolean current = item instanceof Group group
                ? evaluateGroup(group.items(), data)
                : evaluateComparison((Comparison) item, data);
            Object previous = index > 0 ? items.get(index - 1) : null;
            if (AND.equals(previous)) {
                accumulator = accumulator && current;
            } else if (OR.equals(previous)) {
                accumulator = accumulator || current;
            } else {
                accumulator = current;
            }
        }
        return accumulator;
    }

    private static boolean evaluateComparison(Comparison comparison, JsonNode data) {
        List<String> path = Arrays.asList(comparison.field().split("\\."));
        JsonNode current = find(data, path.getFirst(), path.subList(1, path.size()));
        if (CONTAINS.equals(comparison.operator())) {
            return contains(comparison.value(), current);
        }
        return equalsValue(comparison.value(), bridgeYesOrNo(current, comparison.value()), comparison.operator());
    }

    /** Mirrors findValueForComplexCondition, which skips a missing or empty parent rather than failing. */
    private static JsonNode find(JsonNode fields, String head, List<String> tail) {
        if (fields == null || fields.isMissingNode() || fields.isNull()) {
            return null;
        }
        if (tail.isEmpty()) {
            return valueOf(fields, head);
        }
        JsonNode headNode = fields.get(head);
        if (headNode != null && headNode.isArray()) {
            return null;
        }
        if (!isTruthy(headNode)) {
            return find(fields, tail.getFirst(), tail.subList(1, tail.size()));
        }
        return find(headNode, tail.getFirst(), tail.subList(1, tail.size()));
    }

    private static JsonNode valueOf(JsonNode fields, String head) {
        JsonNode node = fields.get(head);
        if (node == null || node.isNull()) {
            return null;
        }
        boolean dynamicList = node.isObject() && !node.isEmpty() && node.has("value")
            && (node.has("list_items") || node.has("listItems"));
        if (dynamicList) {
            JsonNode value = node.get("value");
            JsonNode code = value == null ? null : value.get("code");
            return code == null || code.isNull() ? null : code;
        }
        return node;
    }

    private static JsonNode bridgeYesOrNo(JsonNode current, String expected) {
        if (current != null && current.isTextual()
            && (("YES".equals(current.asText()) && "Yes".equals(expected))
                || ("NO".equals(current.asText()) && "No".equals(expected)))) {
            return TextNode.valueOf(expected);
        }
        return current;
    }

    private static boolean equalsValue(String expected, JsonNode current, String operator) {
        if (expected.contains(",")) {
            return multiSelectEquals(expected, current, operator);
        }
        if (expected.endsWith("*") && isTruthy(current) && !NOT_EQUALS.equals(operator)) {
            if (current.isTextual()) {
                return current.asText().startsWith(expected.substring(0, expected.indexOf('*')));
            }
            return "*".equals(expected);
        }
        if (NOT_EQUALS.equals(operator)) {
            return notEquals(expected, current);
        }
        return looselyEquals(current, expected) || (current == null && expected.isEmpty());
    }

    private static boolean notEquals(String expected, JsonNode current) {
        String formattedCurrent = isTruthy(current) ? asText(current).trim() : "";
        if ("*".equals(expected) && !formattedCurrent.isEmpty()) {
            return false;
        }
        return !formattedCurrent.equals(expected.trim());
    }

    private static boolean multiSelectEquals(String expected, JsonNode current, String operator) {
        String expectedValues = String.join(",", sorted(expected.split(",", -1)));
        String values = isTruthy(current) ? sortedListText(current) : "";
        return NOT_EQUALS.equals(operator) ? !expectedValues.equals(values) : expectedValues.equals(values);
    }

    private static boolean contains(String expected, JsonNode current) {
        if (expected.contains(",")) {
            String values = isTruthy(current) ? sortedListText(current) : "";
            return sorted(expected.split(",", -1)).stream().allMatch(item -> search(values, item));
        }
        String values = isTruthy(current) && current.isArray() ? asText(current) : "";
        return search(values, expected);
    }

    private static boolean search(String text, String regex) {
        try {
            return Pattern.compile(regex).matcher(text).find();
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("not a usable pattern: " + regex, e);
        }
    }

    private static List<String> sorted(String[] values) {
        return Arrays.stream(values).sorted().toList();
    }

    private static String sortedListText(JsonNode list) {
        if (!list.isArray()) {
            throw new IllegalArgumentException("a list comparison needs a list field");
        }
        List<String> elements = new ArrayList<>();
        list.forEach(element -> elements.add(asText(element)));
        return String.join(",", elements.stream().sorted().toList());
    }

    private static boolean looselyEquals(JsonNode current, String expected) {
        if (current == null || current.isNull()) {
            return false;
        }
        if (current.isTextual()) {
            return current.asText().equals(expected);
        }
        if (current.isNumber()) {
            return current.asDouble() == toNumber(expected);
        }
        if (current.isBoolean()) {
            return (current.asBoolean() ? 1 : 0) == toNumber(expected);
        }
        return asText(current).equals(expected);
    }

    private static double toNumber(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        try {
            return Double.parseDouble(trimmed);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** JavaScript truthiness: missing, null, "", 0 and false are false; lists and objects are always true. */
    private static boolean isTruthy(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return false;
        }
        if (node.isTextual()) {
            return !node.asText().isEmpty();
        }
        if (node.isNumber()) {
            return node.asDouble() != 0;
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        return true;
    }

    /** JavaScript's toString: a list is its elements joined by commas, an object is "[object Object]". */
    private static String asText(JsonNode node) {
        if (node == null || node.isNull()) {
            return "";
        }
        if (node.isArray()) {
            List<String> elements = new ArrayList<>();
            node.forEach(element -> elements.add(asText(element)));
            return String.join(",", elements);
        }
        return node.isObject() ? OBJECT_AS_TEXT : node.asText();
    }

    private record Comparison(String field, String operator, String value) {
    }

    private record Group(List<Object> items) {
    }

    /** Recursive descent over condition.peggy: Formula = term (("AND" / "OR") term)*. */
    private static final class Parser {

        private static final String VALUE_SYMBOLS = ".,* _&()/-";

        private final String text;
        private int position;

        Parser(String text) {
            this.text = text;
        }

        List<Object> formula() {
            List<Object> items = new ArrayList<>();
            items.add(term());
            while (true) {
                int start = position;
                skipWhitespace();
                String join = text.startsWith(AND, position) ? AND : text.startsWith(OR, position) ? OR : null;
                if (join == null) {
                    position = start;
                    return items;
                }
                position += join.length();
                skipWhitespace();
                items.add(join);
                items.add(term());
            }
        }

        void expectEnd() {
            if (position != text.length()) {
                throw error("unexpected text");
            }
        }

        private Object term() {
            skipWhitespace();
            if (peek() == '(') {
                position++;
                skipWhitespace();
                List<Object> items = formula();
                closeBracket();
                return items.size() == 1 ? items.getFirst() : new Group(items);
            }
            return comparison();
        }

        private void closeBracket() {
            skipWhitespace();
            if (peek() != ')') {
                throw error("expected ')'");
            }
            position++;
            skipWhitespace();
        }

        private Comparison comparison() {
            String field = fieldReference();
            skipWhitespace();
            String operator = operator();
            skipWhitespace();
            return new Comparison(field, operator, value());
        }

        private String fieldReference() {
            if (peek() == '[') {
                position++;
                String inner = referenceCharacters();
                if (peek() != ']') {
                    throw error("expected ']'");
                }
                position++;
                return "[" + inner + "]";
            }
            return referenceCharacters();
        }

        private String referenceCharacters() {
            int start = position;
            while (position < text.length() && isReferenceCharacter(text.charAt(position))) {
                position++;
            }
            if (start == position) {
                throw error("expected a field");
            }
            return text.substring(start, position);
        }

        private String operator() {
            for (String operator : new String[] {EQUALS, NOT_EQUALS, CONTAINS}) {
                if (text.startsWith(operator, position)) {
                    position += operator.length();
                    return operator;
                }
            }
            throw error("expected an operator");
        }

        private String value() {
            if (peek() == '"') {
                int start = ++position;
                while (position < text.length() && isValueCharacter(text.charAt(position))) {
                    position++;
                }
                if (peek() != '"') {
                    throw error("unsupported character in value");
                }
                return text.substring(start, position++);
            }
            int start = position;
            boolean letters = Character.isLetter(peek());
            while (position < text.length()
                && (letters ? isAsciiLetter(text.charAt(position)) : isDigit(text.charAt(position)))) {
                position++;
            }
            if (start == position) {
                throw error("expected a value");
            }
            return text.substring(start, position);
        }

        private static boolean isReferenceCharacter(char character) {
            return isAsciiLetter(character) || isDigit(character) || character == '.' || character == '_'
                || character == '-';
        }

        private static boolean isValueCharacter(char character) {
            return isAsciiLetter(character) || isDigit(character) || VALUE_SYMBOLS.indexOf(character) >= 0;
        }

        private static boolean isAsciiLetter(char character) {
            return (character >= 'a' && character <= 'z') || (character >= 'A' && character <= 'Z');
        }

        private static boolean isDigit(char character) {
            return character >= '0' && character <= '9';
        }

        private void skipWhitespace() {
            while (position < text.length() && (text.charAt(position) == ' ' || text.charAt(position) == '\t')) {
                position++;
            }
        }

        private char peek() {
            return position < text.length() ? text.charAt(position) : '\0';
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException("%s at position %d".formatted(message, position));
        }
    }
}
