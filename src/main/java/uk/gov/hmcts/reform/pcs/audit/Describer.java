package uk.gov.hmcts.reform.pcs.audit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * The details of an audited row as people read them: each a label and how its value is shown. A detail can draw
 * on several columns. Comparing two states of a row gives the details that differ.
 */
public final class Describer<T> {

    /** A detail whose shown value differs between two states of a row. */
    public record Change(String label, String before, String after) {
    }

    private final Class<T> type;
    private final Map<String, Function<T, String>> details = new LinkedHashMap<>();

    private Describer(Class<T> type) {
        this.type = type;
    }

    /** Describes rows read as the given type, whose properties are the row's columns in camel case. */
    public static <T> Describer<T> describe(Class<T> type) {
        return new Describer<>(type);
    }

    public Describer<T> detail(String label, Function<T, String> value) {
        details.put(label, value);
        return this;
    }

    Class<T> type() {
        return type;
    }

    List<Change> changes(T before, T after) {
        List<Change> changes = new ArrayList<>();
        details.forEach((label, value) -> {
            String was = value.apply(before);
            String now = value.apply(after);
            if (!Objects.equals(was, now)) {
                changes.add(new Change(label, was, now));
            }
        });
        return changes;
    }
}
