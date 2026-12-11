package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ActivityDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.GenerationDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;

import java.util.UUID;

/**
 * Records claim-form generation outcomes in the claim_activity_log table. Failure rows carry
 * {@link GenerationDetails} in the {@code details} column; which document a success created is
 * derivable from the document table's owning pointers, not stored on the log, except a new hearing notice's
 * success, which carries {@link uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.HearingNoticeIssuedDetails}
 * as its audit record.
 *
 * <p>Success is written in the caller's transaction, so it commits atomically with the document
 * attach. Failure is written in its own transaction ({@code REQUIRES_NEW}) so the row survives the
 * rollback of the generation transaction. Both methods live on this separate bean so the proxy
 * applies the propagation; a method self-invoked within the generation service would bypass it.</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ClaimActivityLogService {

    private final PcsCaseService pcsCaseService;
    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final PartyRepository partyRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void logGenerationSuccess(long caseReference) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        record(pcsCase, claimantParty(pcsCase), ClaimActivityStatus.SUCCESS, null);
    }

    @Transactional
    public void logGenerationSuccess(PcsCaseEntity pcsCase, PartyEntity party) {
        record(pcsCase, party, ClaimActivityStatus.SUCCESS, null);
    }

    @Transactional
    public void logGenerationSuccess(PcsCaseEntity pcsCase, PartyEntity party, ActivityDetails details) {
        record(pcsCase, party, ClaimActivityStatus.SUCCESS, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logGenerationFailure(long caseReference, GenerationDetails details) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        record(pcsCase, claimantParty(pcsCase), ClaimActivityStatus.FAILURE, details);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logGenerationFailure(long caseReference, UUID partyId, GenerationDetails details) {
        PartyEntity party = partyId == null ? null : partyRepository.getReferenceById(partyId);
        record(pcsCaseService.loadCase(caseReference), party, ClaimActivityStatus.FAILURE, details);
    }

    private void record(PcsCaseEntity pcsCase, PartyEntity party,
                        ClaimActivityStatus status, ActivityDetails details) {
        claimActivityLogRepository.save(
            ClaimActivityLogEntity.builder()
                .pcsCase(pcsCase)
                .party(party)
                .activityType(ClaimActivityType.DOCUMENTS_CREATED)
                .status(status)
                .details(toJson(details))
                .build());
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

    private static PartyEntity claimantParty(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return null;
        }
        return pcsCase.getClaims().getFirst().getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .findFirst()
            .orElse(null);
    }
}
