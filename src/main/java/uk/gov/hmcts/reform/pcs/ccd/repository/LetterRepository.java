package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface LetterRepository extends JpaRepository<LetterEntity, UUID> {

    /**
     * Letters to ask Send Letter about: those in one of {@code statuses} sent after {@code sentAfter}, and
     * those with no recipient yet sent after {@code recipientSentAfter}. Those in {@code awaitingOutcome} come
     * first, then least recently checked first, so each run carries on from where the last one stopped.
     */
    @Query("select letter from LetterEntity letter "
        + "where letter.claimActivity.createdAt >= :recipientSentAfter "
        + "and ((letter.status in :statuses and letter.claimActivity.createdAt >= :sentAfter) "
        + "or letter.recipientName is null) "
        + "order by case when letter.status in :awaitingOutcome then 0 else 1 end, "
        + "letter.lastCheckedAt nulls first")
    List<LetterEntity> findToSync(@Param("statuses") Collection<LetterStatus> statuses,
                                  @Param("awaitingOutcome") Collection<LetterStatus> awaitingOutcome,
                                  @Param("sentAfter") LocalDateTime sentAfter,
                                  @Param("recipientSentAfter") LocalDateTime recipientSentAfter,
                                  Pageable pageable);

    /**
     * Records a letter Send Letter accepted against the activity that sent it, unless it is already here:
     * Send Letter answers an identical request with an earlier letter's id, and that is still one letter.
     */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT INTO letter "
        + "(letter_id, claim_activity_log_id, status, recipient_name, recipient_address, contents_document_id, "
        + "letter_sha256, contents_sha256) "
        + "VALUES (:letterId, :claimActivityLogId, 'CREATED', :recipientName, :recipientAddress, "
        + ":contentsDocumentId, :letterSha256, :contentsSha256) "
        + "ON CONFLICT (letter_id) DO NOTHING")
    void createIfAbsent(@Param("letterId") UUID letterId,
                        @Param("claimActivityLogId") Integer claimActivityLogId,
                        @Param("recipientName") String recipientName,
                        @Param("recipientAddress") String[] recipientAddress,
                        @Param("contentsDocumentId") UUID contentsDocumentId,
                        @Param("letterSha256") String letterSha256,
                        @Param("contentsSha256") String contentsSha256);

    List<LetterEntity> findAllByClaimActivity_PcsCase_Id(UUID caseId);

    @Query("select letter.claimActivity.pcsCase.caseReference from LetterEntity letter "
        + "where letter.letterId = :letterId")
    Long findCaseReference(@Param("letterId") UUID letterId);
}
