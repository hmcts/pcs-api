package uk.gov.hmcts.reform.pcs.ccd.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.breathingspace.BreathingSpaceEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.breathingspace.BreathingSpaceRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Tests share one database: a context running scheduled tasks would take other tests' tasks.
@SpringBootTest(properties = {"db-scheduler.executor-enabled=false", "testing-support.enabled=false"})
@ActiveProfiles("integration")
@Transactional
class BreathingSpaceRepositoryIT extends AbstractPostgresContainerIT {

    private static final long CASE_REFERENCE = 1234567890123456L;

    @Autowired
    private BreathingSpaceRepository breathingSpaceRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private ClaimRepository claimRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldPopulateCreatedAtWhenSavingNewBreathingSpace() {

        PcsCaseEntity pcsCase = createPcsCase();
        UUID id = UUID.randomUUID();

        // When
        jdbcTemplate.update(
            """
                INSERT INTO breathing_space
                    (id, case_id, reference_number)
                VALUES (?, ?, ?)
                """,
            id,
            pcsCase.getId(),
            "BS-DEFAULT"
        );

        entityManager.clear();

        // Then
        BreathingSpaceEntity reloaded =
            breathingSpaceRepository.findById(id).orElseThrow();

        assertThat(reloaded.getCreatedAt()).isNotNull();
    }

    @Test
    void shouldFindOnlyUnliftedBreathingSpaceForCase() {
        PcsCaseEntity pcsCase = createPcsCase();
        UUID liftedId = UUID.randomUUID();
        UUID activeId = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO breathing_space (id, case_id, reference_number, lifted_at) VALUES (?, ?, ?, now())",
                            liftedId, pcsCase.getId(), "BS-LIFTED");
        jdbcTemplate.update("INSERT INTO breathing_space (id, case_id, reference_number) VALUES (?, ?, ?)",
                            activeId, pcsCase.getId(), "BS-ACTIVE");
        entityManager.clear();

        assertThat(breathingSpaceRepository.findFirstByPcsCaseCaseReferenceAndLiftedAtIsNull(CASE_REFERENCE))
            .get().extracting(BreathingSpaceEntity::getId).isEqualTo(activeId);
    }

    @Test
    void shouldReturnEmptyWhenAllBreathingSpacesLifted() {
        PcsCaseEntity pcsCase = createPcsCase();
        jdbcTemplate.update(
            "INSERT INTO breathing_space (id, case_id, reference_number, lifted_at) VALUES (?, ?, ?, now())",
                            UUID.randomUUID(), pcsCase.getId(), "BS-LIFTED");
        entityManager.clear();

        assertThat(breathingSpaceRepository.findFirstByPcsCaseCaseReferenceAndLiftedAtIsNull(CASE_REFERENCE)).isEmpty();
    }

    private PcsCaseEntity createPcsCase() {
        return pcsCaseRepository.saveAndFlush(
            PcsCaseEntity.builder()
                .caseReference(CASE_REFERENCE)
                .build()
        );
    }

}
