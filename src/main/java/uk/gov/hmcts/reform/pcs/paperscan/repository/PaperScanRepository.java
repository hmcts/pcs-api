package uk.gov.hmcts.reform.pcs.paperscan.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaperScanRepository extends JpaRepository<PaperScanEntity, UUID> {

    Optional<PaperScanEntity> findByPcsCaseCaseReference(Long caseReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PaperScanEntity> findWithLockById(UUID id);

    /** Deletes the scans that never became a case, and their fields, which the database cascades. */
    @Modifying
    @Query("""
        delete from PaperScanEntity scan
        where scan.status <> uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus.CASE_CREATED
        and scan.createdAt < :cutoff
        """)
    int deleteUnusedCreatedBefore(@Param("cutoff") Instant cutoff);
}
