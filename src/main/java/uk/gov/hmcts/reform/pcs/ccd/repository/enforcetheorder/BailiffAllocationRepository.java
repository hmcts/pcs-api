package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.BailiffAllocationEntity;

import java.util.Optional;

public interface BailiffAllocationRepository extends JpaRepository<BailiffAllocationEntity, Integer> {

    Optional<BailiffAllocationEntity> findByEnfWarrantIdAndEndDateIsNull(Integer warrantId);
}
