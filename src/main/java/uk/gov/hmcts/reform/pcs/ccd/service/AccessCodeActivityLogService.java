package uk.gov.hmcts.reform.pcs.ccd.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ActivityDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.LetterEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterStatus;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SentLetter;

import java.util.Optional;

/**
 * Records rows to {@code claim_activity_log}: generation outcomes ({@code DOCUMENTS_CREATED}, with
 * {@link GenerationDetails} on failure) and, for bulk print, one {@code PACK_SENT}/{@code PACK_FAILED}
 * row per (recipient, pack) carrying {@link PackDetails}. Document relationships are not stored here —
 * they live on the document table and its owning pointers.
 */
@Service
@AllArgsConstructor
@Slf4j
public class AccessCodeActivityLogService {

    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final LetterRepository letterRepository;
    private final ObjectMapper objectMapper;

    public void logSuccess(PcsCaseEntity pcsCase, PartyEntity party, ClaimActivityType activityType) {
        save(pcsCase, party, activityType, ClaimActivityStatus.SUCCESS, null);
    }

    /**
     * Uses REQUIRES_NEW so the failure row survives a rollback in the caller's transaction.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logFailure(PcsCaseEntity pcsCase, PartyEntity party, ClaimActivityType activityType) {
        save(pcsCase, party, activityType, ClaimActivityStatus.FAILURE, null);
    }

    /**
     * Generation failure with {@link GenerationDetails} (which document type, why, terminal); REQUIRES_NEW
     * so the row survives the caller's rollback.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logFailure(PcsCaseEntity pcsCase, PartyEntity party, ClaimActivityType activityType,
                           GenerationDetails details) {
        save(pcsCase, party, activityType, ClaimActivityStatus.FAILURE, details);
    }

    /**
     * One pack dispatch to a recipient succeeded; {@link PackDetails} records the pack type and contents
     * and is the bulk-print dedup source, so it commits in its own transaction: the post is irreversible,
     * and the send runs outside any caller transaction. The row is an attempt at the recipient's letter, which
     * now has Send Letter's id, so the status sync can follow it.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPackSent(PcsCaseEntity pcsCase, PartyEntity recipient, PackDetails details,
                               SentLetter sent) {
        Optional<LetterEntity> unsent = letterRepository.findUnsent(pcsCase, recipient, details.packType());
        LetterEntity letter = letterRepository.findBySendLetterId(sent.letterId())
            .map(accepted -> {
                // Send Letter answered with a letter it already accepted: earlier failed attempts were at that one.
                unsent.ifPresent(earlier -> {
                    claimActivityLogRepository.moveAttempts(earlier, accepted);
                    letterRepository.delete(earlier);
                });
                return accepted;
            })
            .orElseGet(() -> {
                LetterEntity accepted = unsent.orElseGet(() -> newLetter(pcsCase, recipient, details));
                accepted.setSendLetterId(sent.letterId());
                accepted.setStatus(LetterStatus.CREATED);
                accepted.setRecipientName(sent.recipientName());
                accepted.setRecipientAddress(sent.recipientAddress());
                return letterRepository.save(accepted);
            });
        save(pcsCase, recipient, ClaimActivityType.PACK_SENT, ClaimActivityStatus.SUCCESS, details, letter);
    }

    /**
     * One pack dispatch to a recipient failed; {@link PackDetails} carries failureReason + terminal. The row is
     * an attempt at the recipient's letter Send Letter has not accepted yet, which the sweep tries again.
     * REQUIRES_NEW so the row survives the caller's rollback.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPackFailed(PcsCaseEntity pcsCase, PartyEntity recipient, PackDetails details) {
        LetterEntity letter = letterRepository.findUnsent(pcsCase, recipient, details.packType())
            .orElseGet(() -> letterRepository.save(newLetter(pcsCase, recipient, details)));
        save(pcsCase, recipient, ClaimActivityType.PACK_FAILED, ClaimActivityStatus.FAILURE, details, letter);
    }

    private static LetterEntity newLetter(PcsCaseEntity pcsCase, PartyEntity recipient, PackDetails details) {
        return LetterEntity.builder()
            .pcsCase(pcsCase)
            .party(recipient)
            .letterType(details.packType())
            .status(LetterStatus.SEND_FAILED)
            .build();
    }

    private ClaimActivityLogEntity save(PcsCaseEntity pcsCase,
                                        PartyEntity party,
                                        ClaimActivityType activityType,
                                        ClaimActivityStatus status,
                                        ActivityDetails details) {
        return save(pcsCase, party, activityType, status, details, null);
    }

    private ClaimActivityLogEntity save(PcsCaseEntity pcsCase,
                                        PartyEntity party,
                                        ClaimActivityType activityType,
                                        ClaimActivityStatus status,
                                        ActivityDetails details,
                                        LetterEntity letter) {

        ClaimActivityLogEntity saved = claimActivityLogRepository.save(
            ClaimActivityLogEntity.builder()
                .pcsCase(pcsCase)
                .party(party)
                .activityType(activityType)
                .status(status)
                .details(toJson(details))
                .letter(letter)
                .build()
        );

        log.debug("Recorded claim activity {} with status {} for case {}{}",
                  activityType,
                  status,
                  pcsCase.getId(),
                  party != null ? " and party " + party.getId() : "");
        return saved;
    }

    private String toJson(ActivityDetails details) {
        if (details == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JsonProcessingException e) {
            // Never fail the activity write over its detail payload; the row itself is the important record.
            log.error("Failed to serialise activity details {}", details, e);
            return null;
        }
    }
}
