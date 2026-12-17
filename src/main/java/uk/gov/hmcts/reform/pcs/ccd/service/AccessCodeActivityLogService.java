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
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.LetterRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PostedEvidence;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SentLetter;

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
    private final DocumentRepository documentRepository;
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
     * and the send runs outside any caller transaction. The letter Send Letter accepted is recorded in the
     * same transaction, so the status sync can follow it, with the letter's evidence as posted when it was kept: it
     * becomes a document on the case, which attaches it in CDAM, and no user sees them in case file view.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPackSent(PcsCaseEntity pcsCase, PartyEntity recipient, PackDetails details,
                               SentLetter sent) {
        ClaimActivityLogEntity activity =
            save(pcsCase, recipient, ClaimActivityType.PACK_SENT, ClaimActivityStatus.SUCCESS, details);
        PostedEvidence evidence = sent.postedEvidence();
        // Send Letter answers an identical request with the earlier letter, whose evidence is already kept.
        boolean keepEvidence = evidence != null && !letterRepository.existsById(sent.letterId());
        letterRepository.createIfAbsent(sent.letterId(), activity.getId(), sent.recipientName(),
            sent.recipientAddress().toArray(String[]::new));
        if (!keepEvidence) {
            return;
        }
        DocumentEntity document = documentRepository.save(DocumentEntity.builder()
            .pcsCase(pcsCase)
            .party(recipient)
            .type(DocumentType.POSTED_EVIDENCE)
            // Case file view shows every folder to every user, so posted evidence goes in an existing one: a folder
            // of its own would show, empty, to users not granted the flag.
            .categoryId(CaseFileCategory.CORRESPONDENCE.getId())
            .documentId(evidence.documentId())
            .url(evidence.url())
            .binaryUrl(evidence.binaryUrl())
            .fileName(evidence.fileName())
            .contentType("application/pdf")
            .size(evidence.size())
            .build());
        letterRepository.keepPostedEvidence(sent.letterId(), document.getId());
    }

    /**
     * One pack dispatch to a recipient failed; {@link PackDetails} carries failureReason + terminal.
     * REQUIRES_NEW so the row survives the caller's rollback.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordPackFailed(PcsCaseEntity pcsCase, PartyEntity recipient, PackDetails details) {
        save(pcsCase, recipient, ClaimActivityType.PACK_FAILED, ClaimActivityStatus.FAILURE, details);
    }

    private ClaimActivityLogEntity save(PcsCaseEntity pcsCase,
                                        PartyEntity party,
                                        ClaimActivityType activityType,
                                        ClaimActivityStatus status,
                                        ActivityDetails details) {

        ClaimActivityLogEntity saved = claimActivityLogRepository.save(
            ClaimActivityLogEntity.builder()
                .pcsCase(pcsCase)
                .party(party)
                .activityType(activityType)
                .status(status)
                .details(toJson(details))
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
