package uk.gov.hmcts.reform.pcs.ccd.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

/**
 * The state a case is in, as the CCD decentralised runtime stores it. An event's submit handler is
 * not given the case's state, so this reads it before the event's own change is written.
 */
@Repository
@RequiredArgsConstructor
public class CaseStateRepository {

    private final JdbcTemplate jdbc;

    public State currentState(long caseReference) {
        String state = jdbc.queryForObject(
            "SELECT state FROM ccd.case_data WHERE reference = ?", String.class, caseReference);
        return State.valueOf(state);
    }
}
