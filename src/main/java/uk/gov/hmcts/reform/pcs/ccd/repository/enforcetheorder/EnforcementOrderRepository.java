package uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface EnforcementOrderRepository extends JpaRepository<EnforcementApplicationEntity, UUID> {

    /**
     * Whether the case has an application in one of the given states that is a warrant. An application is a warrant
     * when it has an enf_warrant row, so applications submitted before enf_application.type existed are included.
     */
    @Query("""
        select case when count(e) > 0 then true else false end
        from EnforcementApplicationEntity e
          join e.warrantDetails
        where e.pcsCase.id = :pcsCaseId
          and e.state in :states
        """)
    boolean existsWarrantForCase(@Param("pcsCaseId") UUID pcsCaseId,
                                 @Param("states") Collection<EnforcementState> states);

    /**
     * The case's warrant applications in the given states, newest first, with their warrant, risk profile and risk
     * categories loaded.
     */
    @Query("""
        select e
        from EnforcementApplicationEntity e
          join fetch e.warrantDetails
          left join fetch e.riskProfileDetails r
          left join fetch r.riskCategories
        where e.pcsCase.id = :pcsCaseId
          and e.state in :states
        order by e.createdAt desc
        """)
    List<EnforcementApplicationEntity> findWarrantsForCaseNewestFirst(@Param("pcsCaseId") UUID pcsCaseId,
                                                                @Param("states") Collection<EnforcementState> states);
}
