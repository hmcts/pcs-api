package uk.gov.hmcts.reform.pcs.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * What one case event did to one row of an audited table and to the rows of its child tables.
 *
 * @param summary the event's summary, which its submit handler can set to say why the change was made
 * @param rowKey the row's primary key values, in key column order
 * @param operation what the event did to the row itself, or null when it only changed the row's children
 * @param children rows the event added to or removed from each child table, by table name
 */
public record Revision(long eventId, String eventType, Instant at, String userId, String userName,
                       String summary, String description,
                       List<String> rowKey, Operation operation, JsonNode before, JsonNode after,
                       Map<String, ChildChanges> children) {

    // Reads a row's columns into a type's camel case properties, ignoring columns the type does not have
    private static final ObjectMapper ROWS = JsonMapper.builder()
        .addModule(new JavaTimeModule())
        .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
        .build();

    public enum Operation { INSERT, UPDATE, DELETE }

    /** Rows of a child table that an event added to or removed from their parent row. */
    public record ChildChanges(List<JsonNode> added, List<JsonNode> removed) {

        static final ChildChanges NONE = new ChildChanges(List.of(), List.of());
    }

    /** The row before the event, or null when the event inserted it or only changed its children. */
    public <T> T before(Class<T> type) {
        return read(before, type);
    }

    /** The row after the event, or null when the event deleted it or only changed its children. */
    public <T> T after(Class<T> type) {
        return read(after, type);
    }

    /** The row's details that the event changed. None unless the event updated the row. */
    public <T> List<Describer.Change> changes(Describer<T> describer) {
        if (before == null || after == null) {
            return List.of();
        }
        return describer.changes(before(describer.type()), after(describer.type()));
    }

    public ChildChanges children(String table) {
        return children.getOrDefault(table, ChildChanges.NONE);
    }

    private static <T> T read(JsonNode row, Class<T> type) {
        try {
            return row == null ? null : ROWS.treeToValue(row, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Audited row cannot be read as " + type.getSimpleName(), e);
        }
    }
}
