package uk.gov.hmcts.reform.pcs.audit;

import java.util.List;

/**
 * An audited table whose history is wanted, with any audited child tables whose rows belong to its rows. A child
 * table has a foreign key to the table's primary key.
 */
public record AuditedTable(String schema, String name, List<String> children) {

    public static AuditedTable table(String name) {
        return new AuditedTable("public", name, List.of());
    }

    public AuditedTable withChildren(String... children) {
        return new AuditedTable(schema, name, List.of(children));
    }

    String qualified(String table) {
        return schema + "." + table;
    }
}
