package uk.gov.hmcts.reform.pcs.paperscan.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanEntity;

import java.util.Optional;
import java.util.UUID;

public interface PaperScanRepository extends JpaRepository<PaperScanEntity, UUID> {

    Optional<PaperScanEntity> findByPcsCaseCaseReference(Long caseReference);
}
