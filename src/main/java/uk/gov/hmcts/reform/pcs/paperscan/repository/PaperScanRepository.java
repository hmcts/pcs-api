package uk.gov.hmcts.reform.pcs.paperscan.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;

import java.util.Optional;
import java.util.UUID;

public interface PaperScanRepository extends JpaRepository<PaperScanEntity, UUID> {

    Optional<PaperScanEntity> findByPcsCaseCaseReference(Long caseReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PaperScanEntity> findWithLockByPcsCaseCaseReference(Long caseReference);
}
