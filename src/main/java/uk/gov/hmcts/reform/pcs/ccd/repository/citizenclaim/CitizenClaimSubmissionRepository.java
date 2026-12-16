package uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim;

import org.springframework.data.jpa.repository.JpaRepository;
import uk.gov.hmcts.reform.pcs.ccd.entity.citizenclaim.CitizenClaimSubmissionEntity;

import java.util.Optional;
import java.util.UUID;

public interface CitizenClaimSubmissionRepository extends JpaRepository<CitizenClaimSubmissionEntity, UUID> {

    Optional<CitizenClaimSubmissionEntity> findByClaimId(UUID claimId);

    void deleteByClaim_PcsCase_Id(UUID caseId);

}
