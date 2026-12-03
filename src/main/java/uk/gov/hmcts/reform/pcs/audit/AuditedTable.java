package uk.gov.hmcts.reform.pcs.audit;

import java.util.List;

/**
 * An audited table whose history is wanted, with any audited child tables whose rows belong to its rows. A child
 * table has a foreign key to the table's primary key. The history can be limited to the events of given types.
 */
public record AuditedTable(String schema, String name, List<String> children, List<String> events) {

    public static AuditedTable table(String name) {
        return new AuditedTable("public", name, List.of(), List.of());
    }

    public AuditedTable withChildren(String... children) {
        return new AuditedTable(schema, name, List.of(children), events);
    }

    public AuditedTable fromEvents(String... events) {
        return new AuditedTable(schema, name, children, List.of(events));
    }

    String qualified(String table) {
        return schema + "." + table;
    }
}
