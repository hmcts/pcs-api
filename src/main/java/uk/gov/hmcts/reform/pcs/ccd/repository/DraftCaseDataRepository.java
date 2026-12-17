package uk.gov.hmcts.reform.pcs.ccd.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DraftCaseDataRepository extends JpaRepository<DraftCaseDataEntity, Integer> {

    /** The stored JSON of every draft on the case that the user, or their organisation, owns. */
    @Query("select d.caseData from DraftCaseDataEntity d where d.caseReference = :caseReference "
        + "and (d.idamUserId = :userId or d.organisationId = :organisationId)")
    List<String> findCaseDataOwnedBy(@Param("caseReference") long caseReference,
                                     @Param("userId") String userId,
                                     @Param("organisationId") String organisationId);

    // PartyIdIsNull is load-bearing: LR drafts share case/event/org but carry a party;
    // without it a firm's defendant draft matches here (and two defendants -> non-unique).
    Optional<DraftCaseDataEntity> findByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String organisationId);

    /** As the organisation lookup above, locking the row until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DraftCaseDataEntity d where d.caseReference = :caseReference "
        + "and d.eventId = :eventId and d.organisationId = :organisationId and d.partyId is null")
    Optional<DraftCaseDataEntity> lockByOrganisation(@Param("caseReference") long caseReference,
                                                     @Param("eventId") EventId eventId,
                                                     @Param("organisationId") String organisationId);

    /** As the user lookup below, for a row no organisation owns, locking it until the transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DraftCaseDataEntity d where d.caseReference = :caseReference "
        + "and d.eventId = :eventId and d.idamUserId = :userId and d.partyId is null "
        + "and d.organisationId is null")
    Optional<DraftCaseDataEntity> lockByUser(@Param("caseReference") long caseReference,
                                             @Param("eventId") EventId eventId,
                                             @Param("userId") String userId);

    /**
     * Takes a lock that lasts until the transaction ends, on the key given, so that work for one key is done one
     * transaction after another.
     */
    @Query(value = "select cast(pg_advisory_xact_lock(:key) as text)", nativeQuery = true)
    String lockUntilTransactionEnds(@Param("key") long key);

    List<DraftCaseDataEntity> findByCaseReferenceAndEventId(
            long caseReference, EventId eventId);

    boolean existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String organisationId);

    void deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String organisationId);

    void deleteByCaseReferenceAndEventIdAndIdamUserId(
        long caseReference, EventId eventId, String idamUserId);

    void deleteByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
        long caseReference, EventId eventId, String legalRepresentativeOrganisationId, UUID partyId);

    boolean existsByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
        long caseReference, EventId eventId, String legalRepresentativeOrganisationId, UUID partId);

    Optional<DraftCaseDataEntity> findByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String idamUserId);

    boolean existsByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String idamUserId);

    void deleteByCaseReferenceAndEventIdAndIdamUserIdAndPartyIdIsNull(
        long caseReference, EventId eventId, String idamUserId);

    Optional<DraftCaseDataEntity> findByCaseReferenceAndEventIdAndOrganisationIdAndPartyId(
        long caseReference, EventId eventId, String legalRepresentativeOrganisationId, UUID partId);

    @Modifying
    @Query("""
        DELETE FROM DraftCaseDataEntity d
        WHERE d.eventId = :eventId
          AND d.createdAt < :cutoff
        """)
    int deleteByEventIdAndCutoff(@Param("eventId") EventId eventId, @Param("cutoff") Instant cutoff);

    @Modifying
    @Query("""
        DELETE FROM DraftCaseDataEntity d
        WHERE d.eventId = :eventId
          AND d.lastModifiedAt < :cutoff
        """)
    int deleteByEventIdAndLastModifiedBefore(@Param("eventId") EventId eventId, @Param("cutoff") Instant cutoff);

    @Modifying
    @Query("""
        DELETE FROM DraftCaseDataEntity d
        WHERE d.caseReference = :caseReference
        AND d.eventId = :eventId
        """)
    int deleteByCaseReferenceAndEventId(@Param("caseReference") long caseReference,
                                        @Param("eventId") EventId eventId);
}
