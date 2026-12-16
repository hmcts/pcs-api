package uk.gov.hmcts.reform.pcs.ccd.repository;

import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.util.List;
import java.util.Optional;

@Repository
@AllArgsConstructor
public class CcdCaseRepository {

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    public List<Long> findExpiredDraftCases(int discardAfterDays, int limit) {
        SqlParameterSource namedParameters = new MapSqlParameterSource()
            .addValue("discardDaysAfter", discardAfterDays)
            .addValue("limit", limit);
        return namedParameterJdbcTemplate.query(
            """
                SELECT cd.reference
                FROM ccd.case_data cd
                WHERE cd.last_state_modified_date < now()::date - :discardDaysAfter
                AND cd.state in ('AWAITING_SUBMISSION_TO_HMCTS', 'PENDING_CASE_ISSUED')
                AND NOT EXISTS (
                    SELECT 1
                    FROM public.pcs_case pc
                    INNER JOIN public.claim c ON c.case_id = pc.id
                    INNER JOIN public.fee_payment fp ON fp.possession_claim_id = c.id
                    WHERE pc.case_reference = cd.reference
                      AND fp.payment_callback_handler_type = 'CLAIM'
                      AND fp.status = 'PAID'
                )
                ORDER BY cd.created_date ASC
                LIMIT :limit
            """,
            namedParameters,
            (rs, rowNum) -> rs.getLong("reference")
        );
    }

    public Optional<State> findState(long caseReference) {
        return jdbcTemplate.queryForList(
                "SELECT state FROM ccd.case_data WHERE reference = ?", String.class, caseReference)
            .stream()
            .findFirst()
            .map(State::valueOf);
    }

    public void deleteCcdCaseData(long caseReference) {
        String sql = """
            WITH target_case AS (
                SELECT id FROM ccd.case_data WHERE reference = ?
            ),
            deleted_case_event AS (
                DELETE FROM ccd.case_event
                WHERE case_data_id IN (SELECT id FROM target_case)
                RETURNING id
            ),
            deleted_case_event_audit AS (
                DELETE FROM ccd.case_event_audit
                WHERE case_event_id IN (SELECT id FROM deleted_case_event)
            ),
            deleted_significant_items AS (
                DELETE FROM ccd.case_event_significant_items
                WHERE case_event_id IN (SELECT id FROM deleted_case_event)
            )
            DELETE FROM ccd.case_data
            WHERE id IN (SELECT id FROM target_case);
            """;
        jdbcTemplate.update(sql, caseReference);
    }
}
