package uk.gov.hmcts.reform.pcs.audit;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What one case event did to one row of an audited table and to the rows of its child tables.
 *
 * @param rowKey the row's primary key values, in key column order
 * @param operation what the event did to the row itself, or null when it only changed the row's children
 * @param children rows the event added to or removed from each child table, by table name
 */
public record Revision(long eventId, String eventType, Instant at, String userId, String userName,
                       List<String> rowKey, Operation operation, JsonNode before, JsonNode after,
                       Map<String, ChildChanges> children) {

    public enum Operation { INSERT, UPDATE, DELETE }

    /** Rows of a child table that an event added to or removed from their parent row. */
    public record ChildChanges(List<JsonNode> added, List<JsonNode> removed) {

        static final ChildChanges NONE = new ChildChanges(List.of(), List.of());
    }

    /** The column's value before the event, as text, or null when it had none or the row did not exist. */
    public String before(String column) {
        return text(before, column);
    }

    /** The column's value after the event, as text, or null when it has none or the row no longer exists. */
    public String after(String column) {
        return text(after, column);
    }

    public boolean changed(String column) {
        return !Objects.equals(before(column), after(column));
    }

    public ChildChanges children(String table) {
        return children.getOrDefault(table, ChildChanges.NONE);
    }

    private static String text(JsonNode row, String column) {
        JsonNode value = row == null ? null : row.get(column);
        return value == null || value.isNull() ? null : value.asText();
    }
}
