package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface ClaimActivityLogRepository extends JpaRepository<ClaimActivityLogEntity, Integer> {

    List<ClaimActivityLogEntity> findAllByPcsCase_Id(UUID caseId);

    List<ClaimActivityLogEntity> findAllByPcsCase_IdInAndActivityType(Collection<UUID> caseIds,
                                                                      ClaimActivityType activityType);

    @Query("select distinct log.pcsCase.id from ClaimActivityLogEntity log "
        + "where log.activityType = :activityType and log.status = :status")
    List<UUID> findCaseIdsByActivityTypeAndStatus(@Param("activityType") ClaimActivityType activityType,
                                                  @Param("status") ClaimActivityStatus status);

    @Query("select distinct log.pcsCase.id from ClaimActivityLogEntity log "
        + "where log.activityType = :activityType and log.status = :status and log.createdAt >= :createdAfter")
    List<UUID> findCaseIdsByActivityTypeAndStatusCreatedAfter(@Param("activityType") ClaimActivityType activityType,
                                                              @Param("status") ClaimActivityStatus status,
                                                              @Param("createdAfter") LocalDateTime createdAfter);


    /**
     * Lists in {@code post_notification} every posted pack not yet there, including those posted before the table
     * existed. A PACK_SENT row without a pack type or a well-formed Send Letter id is left out. Gives up after a
     * minute rather than hold up the next sweep.
     */
    @Transactional(timeout = 60)
    @Modifying
    @Query(nativeQuery = true, value = """
        INSERT INTO post_notification (activity_log_id, case_id, party_id, letter_type, send_letter_id, sent_at)
        SELECT sent.id, sent.case_id, sent.party_id, sent.details ->> 'packType',
               (sent.details ->> 'letterId')::uuid, sent.created_at
        FROM claim_activity_log sent
        WHERE sent.activity_type = 'PACK_SENT'
          AND sent.status = 'SUCCESS'
          AND sent.details ->> 'packType' IS NOT NULL
          AND sent.details ->> 'letterId'
              ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
          AND NOT EXISTS (SELECT 1 FROM post_notification listed WHERE listed.activity_log_id = sent.id)
        ON CONFLICT (activity_log_id) DO NOTHING
        """)
    int listPostedPacks();
}
