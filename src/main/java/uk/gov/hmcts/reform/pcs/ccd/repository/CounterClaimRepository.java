package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CounterClaimRepository extends JpaRepository<CounterClaimEntity, UUID> {

    Optional<CounterClaimEntity> findFirstByPcsCaseCaseReferenceAndPartyIdAndStatusOrderByClaimSubmittedDateDesc(
        long caseReference,
        UUID partyId,
        CounterClaimState status
    );

    int countByPcsCase_IdAndStatus(UUID caseId, CounterClaimState status);

    boolean existsByPcsCaseCaseReferenceAndPartyIdAndStatusIn(
        long caseReference,
        UUID partyId,
        Collection<CounterClaimState> statuses
    );

    /**
     * Counterclaims still awaiting payment whose defendant response was submitted before the cutoff.
     */
    @Query("""
        SELECT DISTINCT cc.id
        FROM CounterClaimEntity cc, DefendantResponseEntity dr
        WHERE dr.pcsCase = cc.pcsCase
          AND dr.party = cc.party
          AND cc.status = :status
          AND cc.claimIssuedDate IS NULL
          AND dr.responseSubmittedDate IS NOT NULL
          AND dr.responseSubmittedDate < :cutoff
        """)
    List<UUID> findIdsForDraftDiscard(@Param("status") CounterClaimState status,
                                      @Param("cutoff") LocalDateTime cutoff);
}
