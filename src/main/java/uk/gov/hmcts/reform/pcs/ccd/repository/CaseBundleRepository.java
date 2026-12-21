package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import uk.gov.hmcts.reform.pcs.ccd.entity.bundle.CaseBundleEntity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CaseBundleRepository extends JpaRepository<CaseBundleEntity, UUID> {

    /** A case's bundles, latest first. */
    List<CaseBundleEntity> findByCaseIdOrderByCaseRevisionDescCreatedAtDesc(UUID caseId);

    /** A case's latest bundle. */
    Optional<CaseBundleEntity> findFirstByCaseIdOrderByCaseRevisionDescCreatedAtDesc(UUID caseId);

    /** Bundles that a newer one of the same case had replaced by the given time. */
    @Query("""
        select bundle from CaseBundleEntity bundle
        where exists (
            select 1 from CaseBundleEntity newer
            where newer.caseId = bundle.caseId
              and (newer.caseRevision > bundle.caseRevision
                or newer.caseRevision = bundle.caseRevision and newer.createdAt > bundle.createdAt)
              and newer.createdAt <= :time)
        """)
    List<CaseBundleEntity> findReplacedBefore(Instant time, Limit limit);
}
