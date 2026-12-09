package uk.gov.hmcts.reform.pcs.ccd.domain.refdata;

import lombok.Getter;

/**
 * The reference-data categories PCS consumes from Master Reference Data (MRD), each mapped to its
 * local cache table and whether that table carries a Welsh ({@code value_cy}) label column.
 *
 * <p>This mirrors the authoritative table/category map in ticket HDPI-9562's {@code ReferenceDataSource}
 * (PR #3163, not yet merged). The table names here are a fixed, code-owned whitelist and are the only
 * source of the table name interpolated into the native lookup query, so the lookup is not exposed to
 * SQL injection.
 *
 * <p>COORDINATION (HDPI-8826): confirm with the author of PR #3163 (Furqan) that ticket 02 is NOT also
 * adding a Java lookup/read layer over these cache tables, to avoid duplicating this. Ticket 02 provides
 * the data tables only.
 */
@Getter
public enum ReferenceDataCategory {

    TENANCY_TYPE("tenancy_type", true),
    ENTITY_ROLE_CODE("entity_role_code", true),
    CLAIMANT_TYPE("claimant_type", true),
    HEARING_TYPE("hearing_type", true);

    // Further categories (claim_type, ground_type, ground_subtype, hearing_case_type,
    // hearing_case_subtype, case_management_cancellation_reason, custody_status, ...) are added as each
    // entity's vertical slice lands. Note some cache tables (e.g. hearing_case_type, custody_status)
    // have no value_cy column: set welshSupported=false there.

    private final String tableName;
    private final boolean welshSupported;

    ReferenceDataCategory(String tableName, boolean welshSupported) {
        this.tableName = tableName;
        this.welshSupported = welshSupported;
    }

}
