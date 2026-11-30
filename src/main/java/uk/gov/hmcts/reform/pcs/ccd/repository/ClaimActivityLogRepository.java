package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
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
     * Lists a PACK_SENT row in {@code post_notification}, as the V062 backfill does for earlier rows. Does nothing
     * if the row is already listed.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
        INSERT INTO post_notification (activity_log_id, case_id, party_id, letter_type, send_letter_id, sent_at)
        SELECT id, case_id, party_id, details ->> 'packType', (details ->> 'letterId')::uuid, created_at
        FROM claim_activity_log
        WHERE id = :packSentId
          AND activity_type = 'PACK_SENT'
          AND status = 'SUCCESS'
          AND details ->> 'packType' IS NOT NULL
          AND details ->> 'letterId' IS NOT NULL
        ON CONFLICT (activity_log_id) DO NOTHING
        """)
    void listInPostNotification(@Param("packSentId") Integer packSentId);
}
