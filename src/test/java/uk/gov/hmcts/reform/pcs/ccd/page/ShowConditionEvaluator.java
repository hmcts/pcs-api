package uk.gov.hmcts.reform.pcs.ccd.page;

import java.util.Collection;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates the subset of CCD show conditions the definition uses: {@code field="value"}, {@code field!="value"},
 * {@code fieldCONTAINS"value"}, AND, OR and brackets, with AND binding tighter than OR. A missing field is empty,
 * so it equals nothing and is unequal to everything, as in Manage Case.
 */
public final class ShowConditionEvaluator {

    private static final Pattern TOKEN = Pattern.compile(
        "\\s*+(\\(|\\)|AND\\b|OR\\b|(?:(?!CONTAINS)[\\w.\\[\\]])++(?:!=|=|CONTAINS)\"[^\"]*+\")");
    private static final Pattern COMPARISON = Pattern.compile(
        "((?:(?!CONTAINS)[\\w.\\[\\]])++)(!=|=|CONTAINS)\"([^\"]*+)\"");

    private final String condition;
    private final Map<String, ?> data;
    private int position;

    private ShowConditionEvaluator(String condition, Map<String, ?> data) {
        this.condition = condition;
        this.data = data;
    }

    public static boolean matches(String condition, Map<String, ?> data) {
        if (condition == null || condition.isBlank()) {
            return true;
        }
        ShowConditionEvaluator evaluator = new ShowConditionEvaluator(condition, data);
        boolean result = evaluator.or();
        if (evaluator.peek() != null) {
            throw new IllegalArgumentException("Unexpected " + evaluator.peek() + " in " + condition);
        }
        return result;
    }

    private boolean or() {
        boolean result = and();
        while ("OR".equals(peek())) {
            next();
            result = and() || result;
        }
        return result;
    }

    private boolean and() {
        boolean result = term();
        while ("AND".equals(peek())) {
            next();
            result = term() && result;
        }
        return result;
    }

    private boolean term() {
        String token = next();
        if ("(".equals(token)) {
            boolean result = or();
            if (!")".equals(next())) {
                throw new IllegalArgumentException("Unbalanced brackets in " + condition);
            }
            return result;
        }
        Matcher matcher = COMPARISON.matcher(token);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Cannot read " + token + " in " + condition);
        }
        Object value = data.get(matcher.group(1));
        String expected = matcher.group(3);
        return switch (matcher.group(2)) {
            case "=" -> expected.equals(value);
            case "!=" -> !expected.equals(value);
            default -> value instanceof Collection<?> values && values.contains(expected);
        };
    }

    private String peek() {
        Matcher matcher = TOKEN.matcher(condition);
        if (position < condition.length() && matcher.find(position) && matcher.start() == position) {
            return matcher.group(1);
        }
        return condition.substring(position).isBlank() ? null : condition.substring(position);
    }

    private String next() {
        Matcher matcher = TOKEN.matcher(condition);
        if (!matcher.find(position) || matcher.start() != position) {
            throw new IllegalArgumentException("Cannot read " + condition.substring(position));
        }
        position = matcher.end();
        return matcher.group(1);
    }

}
