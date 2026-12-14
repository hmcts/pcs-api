package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;

/**
 * Who may use [CREATOR]'s grant on the events a citizen claimant shares with defendants: making an application and
 * uploading additional documents. The citizen who made the claim, recognised as for the citizen claim events by their
 * IDAM id on the claim creator party, may use them only while the private landlord journey is switched on. Anyone
 * else, such as a defendant or their representative, is left to the event's own grants.
 */
@Service
@RequiredArgsConstructor
public class CitizenClaimantEventAccess {

    private final CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    private final PcsCaseService pcsCaseService;
    private final FeatureToggleService featureToggleService;

    /**
     * Refuses the event to the current user if they may not use it on this case.
     *
     * @throws CaseAccessException naming the error, which the event's start returns as forbidden
     */
    public void requireAllowed(long caseReference) {
        refusal(caseReference).ifPresent(error -> {
            throw new CaseAccessException(error);
        });
    }

    /** The error to refuse the event with, if any. */
    public Optional<String> refusal(long caseReference) {
        return refusal(pcsCaseService.loadCase(caseReference));
    }

    /** The error to refuse the event with, if any. */
    public Optional<String> refusal(PcsCaseEntity pcsCaseEntity) {
        if (citizenPossessionClaimCaseService.isCurrentUserClaimCreator(pcsCaseEntity)
            && !featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)) {
            return Optional.of(SERVICE_NOT_AVAILABLE);
        }
        return Optional.empty();
    }
}
