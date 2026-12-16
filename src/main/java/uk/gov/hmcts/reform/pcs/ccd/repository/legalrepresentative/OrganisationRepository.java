package uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface OrganisationRepository extends JpaRepository<OrganisationEntity, UUID> {

    @Query("""
        SELECT oe
        FROM OrganisationEntity oe
        JOIN oe.claimPartyOrganisationList cpo
        JOIN cpo.party p
        JOIN p.pcsCase pcsCase
        WHERE p.id = :partyId
        AND pcsCase.caseReference = :caseReference
        AND cpo.active = 'YES'
        """)
    Optional<OrganisationEntity> findByPartyLinkedToOrganisationAndCaseAndActive(
        @Param("partyId") UUID partyId,
        @Param("caseReference") long caseReference);

    @Query("""
        SELECT COUNT(o) > 0
        FROM OrganisationEntity o
        JOIN o.claimPartyOrganisationList cpo
        JOIN cpo.party p
        WHERE o.organisationId = :organisationId
        AND p.id = :partyId
        AND cpo.active = 'YES'
        """)
    boolean isOrganisationLinkedToPartyAndActive(@Param("organisationId") String organisationId,
                                                 @Param("partyId") UUID partyId);

    @Query("""
        SELECT o
        FROM OrganisationEntity o
        JOIN o.claimPartyContactDetails contact
        JOIN contact.pcsCase pcsCase
        WHERE pcsCase.caseReference = :caseReference
        AND o.organisationId = :organisationId
        """)
    Optional<OrganisationEntity> findByOrganisationIdAndCaseReference(
        @Param("organisationId") String organisationId,
        @Param("caseReference") long caseReference
    );

    Optional<OrganisationEntity> findByOrganisationId(
        @Param("organisationId") String organisationId);

    /**
     * Creates the organisation unless it exists. Concurrent callers wait for each other rather than each
     * inserting a row, so follow this with {@link #findByOrganisationId}.
     */
    @Modifying
    @Query(value = """
        INSERT INTO organisation (organisation_id, organisation_name, organisation_profile_id, created_date)
        VALUES (:organisationId, :organisationName, :organisationProfileId, :createdDate)
        ON CONFLICT (organisation_id) DO NOTHING
        """, nativeQuery = true)
    void insertIfAbsent(@Param("organisationId") String organisationId,
                        @Param("organisationName") String organisationName,
                        @Param("organisationProfileId") String organisationProfileId,
                        @Param("createdDate") LocalDateTime createdDate);
}
