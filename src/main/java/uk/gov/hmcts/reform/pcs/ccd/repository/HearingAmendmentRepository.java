package uk.gov.hmcts.reform.pcs.ccd.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Reads hearing amendments from the case event audit. Each amendment is a Manage hearing event that wrote a
 * hearing row with a change reason and a new last modified date, so the audit holds the row before and after.
 */
@Repository
public class HearingAmendmentRepository {

    // One event can write a hearing more than once, so its rows are combined into one before and after.
    private static final String AMENDMENTS_SQL = """
        WITH changes AS (
            SELECT al.id, al.case_event_id, al.old_values, al.new_values, al.new_values ->> 'id' AS hearing_id
            FROM ccd.audit_log al
            JOIN ccd.case_event ce ON ce.id = al.case_event_id
            WHERE ce.case_data_id = (SELECT cd.id FROM ccd.case_data cd WHERE cd.reference = :caseReference)
              AND ce.event_id = 'manageHearing'
              AND al.table_schema = 'public'
              AND al.table_name = 'hearing'
              AND al.operation = 'UPDATE'
        ), amendments AS (
            SELECT case_event_id,
                   max(id) AS last_change_id,
                   (array_agg(old_values ORDER BY id))[1] AS old_values,
                   (array_agg(new_values ORDER BY id DESC))[1] AS new_values
            FROM changes
            GROUP BY case_event_id, hearing_id
            HAVING bool_or(new_values ->> 'change_reason_key' IS NOT NULL
                AND new_values ->> 'last_modified_date' IS DISTINCT FROM old_values ->> 'last_modified_date')
        )
        SELECT ce.created_date AT TIME ZONE current_setting('TimeZone') AS amended_at,
               ce.user_first_name,
               ce.user_last_name,
               reason.value_en AS reason,
               a.old_values::text AS old_values,
               a.new_values::text AS new_values
        FROM amendments a
        JOIN ccd.case_event ce ON ce.id = a.case_event_id
        LEFT JOIN public.change_reasons reason ON reason.key = a.new_values ->> 'change_reason_key'
        ORDER BY a.last_change_id DESC
        """;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public HearingAmendmentRepository(NamedParameterJdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /** Amendments to the case's hearings, most recent first. */
    public List<HearingAmendment> findAmendments(long caseReference) {
        return jdbcTemplate.query(AMENDMENTS_SQL, Map.of("caseReference", caseReference), this::mapRow);
    }

    private HearingAmendment mapRow(ResultSet rs, int rowNum) throws SQLException {
        String amendedBy = String.join(" ", rs.getString("user_first_name"), rs.getString("user_last_name"))
            .trim();
        return new HearingAmendment(
            rs.getObject("amended_at", OffsetDateTime.class),
            amendedBy,
            rs.getString("reason"),
            readJson(rs.getString("old_values")),
            readJson(rs.getString("new_values"))
        );
    }

    private JsonNode readJson(String json) throws SQLException {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new SQLException("Unreadable hearing audit values", e);
        }
    }

    public record HearingAmendment(OffsetDateTime amendedAt, String amendedBy, String reason,
                                   JsonNode before, JsonNode after) {
    }
}
