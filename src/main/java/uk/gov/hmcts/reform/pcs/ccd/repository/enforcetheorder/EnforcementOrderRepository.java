package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;

import java.util.Optional;
import java.util.UUID;

public interface EnforcementOrderRepository extends JpaRepository<EnforcementApplicationEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EnforcementApplicationEntity e where e.id = :id and e.pcsCase.caseReference = :caseReference")
    Optional<EnforcementApplicationEntity> findForAssignment(@Param("id") UUID id,
                                                            @Param("caseReference") long caseReference);
}
