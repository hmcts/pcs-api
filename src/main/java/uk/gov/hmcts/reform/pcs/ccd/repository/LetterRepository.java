package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatus;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LetterRepository extends JpaRepository<LetterEntity, Long> {

    /**
     * Letters to ask Send Letter about: those in one of {@code statuses} sent after {@code sentAfter}, and
     * those with no recipient yet sent after {@code recipientSentAfter}. Those in {@code awaitingOutcome} come
     * first, then least recently checked first, so each run carries on from where the last one stopped.
     */
    @Query("select letter from LetterEntity letter "
        + "where letter.sendLetterId is not null and letter.createdAt >= :recipientSentAfter "
        + "and ((letter.status in :statuses and letter.createdAt >= :sentAfter) "
        + "or letter.recipientName is null) "
        + "order by case when letter.status in :awaitingOutcome then 0 else 1 end, "
        + "letter.lastCheckedAt nulls first")
    List<LetterEntity> findToSync(@Param("statuses") Collection<LetterStatus> statuses,
                                  @Param("awaitingOutcome") Collection<LetterStatus> awaitingOutcome,
                                  @Param("sentAfter") LocalDateTime sentAfter,
                                  @Param("recipientSentAfter") LocalDateTime recipientSentAfter,
                                  Pageable pageable);

    Optional<LetterEntity> findBySendLetterId(UUID sendLetterId);

    /**
     * The letter to this recipient Send Letter has not accepted yet, which the next attempt is another try at.
     */
    @Query("select letter from LetterEntity letter where letter.sendLetterId is null "
        + "and letter.pcsCase = :pcsCase and letter.party = :party and letter.letterType = :letterType")
    Optional<LetterEntity> findUnsent(@Param("pcsCase") PcsCaseEntity pcsCase,
                                      @Param("party") PartyEntity party,
                                      @Param("letterType") LetterType letterType);

    @Query("select letter.pcsCase.caseReference from LetterEntity letter where letter.sendLetterId = :sendLetterId")
    Long findCaseReference(@Param("sendLetterId") UUID sendLetterId);
}
