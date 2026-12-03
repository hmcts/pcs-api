package uk.gov.hmcts.reform.pcs.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.audit.Revision.ChildChanges;
import uk.gov.hmcts.reform.pcs.audit.Revision.Operation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Reads what a case's events changed in tables audited with {@code ccd.attach_case_event_auditing_v1}, from
 * {@code ccd.audit_log}, in one query for the whole case.
 */
@Component
public class AuditHistory {

    private static final String CHANGES = """
        SELECT e.id AS event_id, e.event_id AS event_type, e.created_date, e.user_id,
               e.user_first_name, e.user_last_name, e.summary, e.description,
               a.table_name, a.operation::text AS operation,
               a.old_values::text AS old_values, a.new_values::text AS new_values
        FROM ccd.case_event e
        JOIN ccd.audit_log a ON a.case_event_id = e.id
        WHERE e.case_data_id = (SELECT id FROM ccd.case_data WHERE reference = :reference)
          AND a.table_schema = :schema
          AND a.table_name IN (:tables)
          AND (:anyEvent OR e.event_id IN (:events))
        ORDER BY a.id
        """;

    private static final String PRIMARY_KEY = """
        SELECT a.attname
        FROM pg_index i
        CROSS JOIN LATERAL unnest(i.indkey) WITH ORDINALITY AS k(attnum, position)
        JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = k.attnum
        WHERE i.indisprimary AND i.indrelid = to_regclass(CAST(:table AS text))
        ORDER BY k.position
        """;

    private static final String FOREIGN_KEY = """
        SELECT pa.attname AS parent_column, ca.attname AS child_column
        FROM pg_constraint c
        CROSS JOIN LATERAL unnest(c.conkey, c.confkey) AS k(child_attnum, parent_attnum)
        JOIN pg_attribute ca ON ca.attrelid = c.conrelid AND ca.attnum = k.child_attnum
        JOIN pg_attribute pa ON pa.attrelid = c.confrelid AND pa.attnum = k.parent_attnum
        WHERE c.contype = 'f'
          AND c.conrelid = to_regclass(CAST(:child AS text))
          AND c.confrelid = to_regclass(CAST(:parent AS text))
        """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json = new ObjectMapper();
    private final Map<AuditedTable, Keys> keys = new ConcurrentHashMap<>();

    public AuditHistory(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Each event's changes to each row of the table, oldest first. Changes to a child table's rows are reported
     * with the row they belong to.
     */
    public List<Revision> history(long caseReference, AuditedTable table) {
        Keys tableKeys = keys.computeIfAbsent(table, this::readKeys);
        Map<List<Object>, Change> changes = new LinkedHashMap<>();
        jdbc.query(CHANGES, new MapSqlParameterSource()
            .addValue("reference", caseReference)
            .addValue("schema", table.schema())
            .addValue("tables", Stream.concat(Stream.of(table.name()), table.children().stream()).toList())
            .addValue("anyEvent", table.events().isEmpty())
            .addValue("events", table.events().isEmpty() ? List.of("") : table.events()),
            row -> {
                String tableName = row.getString("table_name");
                Operation operation = Operation.valueOf(row.getString("operation"));
                JsonNode before = read(row.getString("old_values"));
                JsonNode after = read(row.getString("new_values"));
                JsonNode values = after == null ? before : after;
                boolean child = !tableName.equals(table.name());
                List<String> rowKey = (child ? tableKeys.children().get(tableName) : tableKeys.primary()).stream()
                    .map(column -> values.get(column).asText())
                    .toList();
                List<Object> eventRow = List.of(row.getLong("event_id"), rowKey);
                Change change = changes.get(eventRow);
                if (change == null) {
                    change = new Change(event(row), rowKey);
                    changes.put(eventRow, change);
                }
                if (child) {
                    change.child(tableName, operation, values);
                } else {
                    change.row(operation, before, after);
                }
            });
        return changes.values().stream().map(Change::revision).toList();
    }

    private Keys readKeys(AuditedTable table) {
        String parent = table.qualified(table.name());
        List<String> primary = jdbc.queryForList(PRIMARY_KEY, Map.of("table", parent), String.class);
        if (primary.isEmpty()) {
            throw new IllegalStateException("No primary key on audited table " + parent);
        }
        Map<String, List<String>> children = new LinkedHashMap<>();
        for (String child : table.children()) {
            Map<String, String> childColumns = new LinkedHashMap<>();
            jdbc.query(FOREIGN_KEY, Map.of("child", table.qualified(child), "parent", parent),
                row -> {
                    childColumns.putIfAbsent(row.getString("parent_column"), row.getString("child_column"));
                });
            if (!childColumns.keySet().containsAll(primary)) {
                throw new IllegalStateException("No foreign key from " + child + " to the primary key of " + parent);
            }
            children.put(child, primary.stream().map(childColumns::get).toList());
        }
        return new Keys(primary, children);
    }

    private static Event event(ResultSet row) throws SQLException {
        String name = Stream.of(row.getString("user_first_name"), row.getString("user_last_name"))
            .filter(part -> part != null && !part.isBlank())
            .reduce((first, last) -> first + " " + last)
            .orElse(null);
        return new Event(row.getLong("event_id"), row.getString("event_type"),
            row.getTimestamp("created_date").toLocalDateTime().toInstant(ZoneOffset.UTC),
            row.getString("user_id"), name, row.getString("summary"), row.getString("description"));
    }

    private JsonNode read(String values) {
        try {
            return values == null ? null : json.readTree(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unreadable audit entry", e);
        }
    }

    /** The table's primary key columns and, for each child table, its columns that hold that key. */
    private record Keys(List<String> primary, Map<String, List<String>> children) {
    }

    private record Event(long id, String type, Instant at, String userId, String userName, String summary,
                         String description) {
    }

    /** One event's audit entries for a row and its children, which become a revision. */
    private static final class Change {

        private final Event event;
        private final List<String> rowKey;
        private final Map<String, ChildChanges> children = new LinkedHashMap<>();
        private Operation operation;
        private JsonNode before;
        private JsonNode after;

        private Change(Event event, List<String> rowKey) {
            this.event = event;
            this.rowKey = rowKey;
        }

        // An event can write a row more than once: the revision runs from the first entry to the last.
        private void row(Operation entry, JsonNode old, JsonNode updated) {
            if (operation == null) {
                operation = entry;
                before = old;
            } else if (entry == Operation.DELETE) {
                operation = entry;
            }
            after = updated;
        }

        private void child(String table, Operation entry, JsonNode values) {
            ChildChanges changes = children.computeIfAbsent(table,
                name -> new ChildChanges(new ArrayList<>(), new ArrayList<>()));
            if (entry == Operation.INSERT) {
                changes.added().add(values);
            } else if (entry == Operation.DELETE) {
                changes.removed().add(values);
            }
        }

        private Revision revision() {
            return new Revision(event.id(), event.type(), event.at(), event.userId(), event.userName(),
                event.summary(), event.description(), rowKey, operation, before, after, children);
        }
    }
}
