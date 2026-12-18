package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.jpa.repository.JpaRepository;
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

    // AC08: a notice was issued for this listing of an HMC hearing request version when its audit row
    // (HearingNoticeIssuedDetails) is on the case. Times are compared as timestamps, not as JSON text.
    @Query(value = "SELECT EXISTS (SELECT 1 FROM claim_activity_log WHERE case_id = :caseId "
        + "AND activity_type = 'DOCUMENTS_CREATED' AND status = 'SUCCESS' "
        + "AND details ->> 'hmcHearingId' = :hmcHearingId "
        + "AND details ->> 'requestVersion' = CAST(:requestVersion AS varchar) "
        + "AND CAST(details ->> 'receivedDateTime' AS timestamp) "
        + "IS NOT DISTINCT FROM CAST(:receivedDateTime AS timestamp))", nativeQuery = true)
    boolean existsHearingNoticeIssued(@Param("caseId") UUID caseId, @Param("hmcHearingId") String hmcHearingId,
                                      @Param("requestVersion") int requestVersion,
                                      @Param("receivedDateTime") LocalDateTime receivedDateTime);

    // The latest notice number issued for a hearing listed through HMC, from its HearingNoticeIssuedDetails audit rows
    @Query(value = "SELECT MAX(CAST(details ->> 'noticeNumber' AS int)) FROM claim_activity_log "
        + "WHERE case_id = :caseId AND activity_type = 'DOCUMENTS_CREATED' AND status = 'SUCCESS' "
        + "AND details ->> 'hmcHearingId' IS NOT NULL", nativeQuery = true)
    Integer findLatestHearingNoticeNumber(@Param("caseId") UUID caseId);
}
