package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PartyRepository extends JpaRepository<PartyEntity, UUID> {

    @Query("SELECT p FROM PartyEntity p WHERE p.id = :id AND p.pcsCase.caseReference = :caseReference")
    Optional<PartyEntity> queryPartyById(@Param("id") UUID id, @Param("caseReference") long caseReference);

    @Query("""
        SELECT p FROM PartyEntity p
        WHERE p.idamId = :idamId
        AND p.pcsCase.caseReference = :caseReference
        AND p.removed = false
        """)
    Optional<PartyEntity> queryPartyByIdamId(@Param("idamId") String idamId,
                                             @Param("caseReference") long caseReference);

    @Query("""
        SELECT cp.claim FROM ClaimPartyEntity cp
        WHERE cp.party.idamId = :idamId
        AND (cp.party.entityRoleCodeKey = :roleKey
             OR (cp.party.entityRoleCodeKey IS NULL AND cp.role = :role))
        AND cp.party.removed = false
        """)
    List<ClaimEntity> findClaimsByIdamIdAndRole(@Param("idamId") String idamId, @Param("role") PartyRole role,
                                                @Param("roleKey") String roleKey);

    /**
     * Claims where the user has the given role. The role is matched on the party's MRD entity role code key, falling
     * back to the legacy {@code claim_party.role} column for parties with no key.
     */
    default List<ClaimEntity> findClaimsByIdamIdAndRole(String idamId, PartyRole role) {
        return findClaimsByIdamIdAndRole(idamId, role, role.getMrdKey());
    }

    Optional<PartyEntity> findByIdAndPcsCaseCaseReference(UUID id, long caseReference);

    @Query("""
        SELECT p FROM PartyEntity p
        JOIN p.claimPartyOrganisationList cpo
        JOIN cpo.organisation o
        WHERE p.pcsCase.caseReference = :caseReference and cpo.active = 'YES'
        AND o.organisationId = :organisationId
        """
        )
    List<PartyEntity> findAllPartiesByOrganisationIdAndCaseReference(@Param("organisationId") String organisationId,
                                                                         @Param("caseReference") long caseReference);

}
