package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PcsCcdEventTest
@DisplayName("Organisation repository")
class OrganisationRepositoryIT extends AbstractPostgresContainerIT {

    @Autowired
    private OrganisationRepository organisationRepository;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("concurrent first links for one organisation share one row")
    void concurrentInsertsShareOneRow() throws Exception {
        String organisationId = "ORG-CONCURRENT-IT";
        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = pool.submit(() -> transaction.executeWithoutResult(status -> {
                insertIfAbsent(organisationId);
                firstInserted.countDown();
                awaitQuietly(commitFirst);
            }));
            assertThat(firstInserted.await(10, SECONDS)).isTrue();

            // The second insert waits on the first's uncommitted row, then finds it.
            Future<Optional<OrganisationEntity>> second = pool.submit(() -> transaction.execute(status -> {
                insertIfAbsent(organisationId);
                return organisationRepository.findByOrganisationId(organisationId);
            }));
            commitFirst.countDown();

            first.get(10, SECONDS);
            assertThat(second.get(10, SECONDS)).isPresent();
        } finally {
            pool.shutdownNow();
        }

        assertThat(rowsFor(organisationId)).isEqualTo(1);
    }

    @Test
    @DisplayName("keeps the existing row's details when the organisation is already held")
    void insertKeepsExistingRow() {
        String organisationId = "ORG-EXISTING-IT";
        transaction.executeWithoutResult(status -> insertIfAbsent(organisationId));
        transaction.executeWithoutResult(status -> organisationRepository.insertIfAbsent(
            organisationId, "Renamed firm", "OTHER_PROFILE", LocalDateTime.now()));

        OrganisationEntity organisation = organisationRepository.findByOrganisationId(organisationId).orElseThrow();
        assertThat(organisation.getOrganisationName()).isEqualTo("Firm");
        assertThat(rowsFor(organisationId)).isEqualTo(1);
    }

    @Test
    @DisplayName("rejects a second row for the same organisation")
    void rejectsDuplicateRow() {
        String organisationId = "ORG-DUPLICATE-IT";
        transaction.executeWithoutResult(status -> insertIfAbsent(organisationId));

        assertThatThrownBy(() -> organisationRepository.saveAndFlush(OrganisationEntity.builder()
                                                                         .organisationId(organisationId)
                                                                         .organisationProfileId("SOLICITOR_PROFILE")
                                                                         .createdDate(LocalDateTime.now())
                                                                         .build()))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("uq_organisation_organisation_id");
    }

    private void insertIfAbsent(String organisationId) {
        organisationRepository.insertIfAbsent(organisationId, "Firm", "SOLICITOR_PROFILE", LocalDateTime.now());
    }

    private Integer rowsFor(String organisationId) {
        return jdbcTemplate.queryForObject(
            "SELECT count(*) FROM organisation WHERE organisation_id = ?", Integer.class, organisationId);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
