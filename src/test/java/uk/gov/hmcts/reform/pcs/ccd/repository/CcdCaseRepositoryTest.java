package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CcdCaseRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private NamedParameterJdbcTemplate namedParameterJdbcTemplate;

    @Test
    void shouldExcludePaidClaimIssueFeesFromExpiredDraftCandidates() {
        CcdCaseRepository underTest = new CcdCaseRepository(jdbcTemplate, namedParameterJdbcTemplate);
        when(namedParameterJdbcTemplate.query(
            anyString(),
            any(SqlParameterSource.class),
            ArgumentMatchers.<RowMapper<Long>>any()
        )).thenReturn(List.of(1L));

        underTest.findExpiredDraftCases(30, 200);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(namedParameterJdbcTemplate).query(
            sqlCaptor.capture(),
            any(SqlParameterSource.class),
            ArgumentMatchers.<RowMapper<Long>>any()
        );

        String sql = sqlCaptor.getValue();
        assertThat(sql).contains("payment_callback_handler_type = 'CLAIM'");
        assertThat(sql).contains("fp.status = 'PAID'");
        assertThat(sql).contains("NOT EXISTS");
    }

    @Test
    void shouldExcludeCasesWithAGeneralApplicationFromExpiredDraftCandidates() {
        CcdCaseRepository underTest = new CcdCaseRepository(jdbcTemplate, namedParameterJdbcTemplate);
        when(namedParameterJdbcTemplate.query(
            anyString(),
            any(SqlParameterSource.class),
            ArgumentMatchers.<RowMapper<Long>>any()
        )).thenReturn(List.of(1L));

        underTest.findExpiredDraftCases(30, 200);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(namedParameterJdbcTemplate).query(
            sqlCaptor.capture(),
            any(SqlParameterSource.class),
            ArgumentMatchers.<RowMapper<Long>>any()
        );

        assertThat(sqlCaptor.getValue())
            .contains("INNER JOIN public.general_application ga ON ga.case_id = pc.id");
    }
}
