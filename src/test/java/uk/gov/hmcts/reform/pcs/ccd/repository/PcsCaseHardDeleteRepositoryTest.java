package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PcsCaseHardDeleteRepositoryTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldHardDeleteDocumentsAndClearInboundDocumentForeignKeys() {
        UUID caseId = UUID.randomUUID();
        PcsCaseHardDeleteRepository underTest = new PcsCaseHardDeleteRepository(jdbcTemplate);

        underTest.deleteBlockingDependencies(caseId);

        verify(jdbcTemplate).update("DELETE FROM document WHERE case_id = ?", caseId);
        verify(jdbcTemplate).update(
            ArgumentMatchers.contains("DELETE FROM claim_document"),
            eq(caseId)
        );
    }

    @Test
    void shouldClearWhatRefersToTheGeneralApplications() {
        UUID caseId = UUID.randomUUID();
        PcsCaseHardDeleteRepository underTest = new PcsCaseHardDeleteRepository(jdbcTemplate);

        underTest.deleteBlockingDependencies(caseId);

        verify(jdbcTemplate).update(
            ArgumentMatchers.contains("DELETE FROM document\nWHERE general_application_id IN"), eq(caseId));
        verify(jdbcTemplate).update(ArgumentMatchers.contains("DELETE FROM order_gen_app"), eq(caseId));
        verify(jdbcTemplate).update(ArgumentMatchers.contains("UPDATE case_message"), eq(caseId));
    }
}
