package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;

/**
 * Who may use [CREATOR]'s grant on the events a citizen claimant shares with defendants: making an application and
 * uploading additional documents. [CREATOR] is meant for the citizen who made the claim, recognised as for the
 * citizen claim events by their IDAM id on the claim creator party, and only while the private landlord journey is
 * switched on. A legal representative who started a claim in Manage Case also held [CREATOR] until
 * CreatePossessionClaim's role assignment task revoked it; their claim creator party has their organisation and no
 * IDAM id, so a user of that organisation is refused. Anyone else, such as a defendant or their representative, is
 * left to the event's own grants.
 */
@Service
@RequiredArgsConstructor
public class CitizenClaimantEventAccess {

    private final CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    private final PcsCaseService pcsCaseService;
    private final OrganisationService organisationService;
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
        return refusal(pcsCaseService.loadCase(caseReference), organisationService.getOrganisationIdForCurrentUser());
    }

    /**
     * The error to refuse the event with, if any.
     *
     * @param organisationIdForCurrentUser the current user's organisation, or null for a citizen
     */
    public Optional<String> refusal(PcsCaseEntity pcsCaseEntity, String organisationIdForCurrentUser) {
        if (citizenPossessionClaimCaseService.isCurrentUserClaimCreator(pcsCaseEntity)) {
            return featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)
                ? Optional.empty()
                : Optional.of(SERVICE_NOT_AVAILABLE);
        }
        if (isClaimCreatorOrganisation(pcsCaseEntity, organisationIdForCurrentUser)) {
            return Optional.of(CASE_ACCESS_DENIED);
        }
        return Optional.empty();
    }

    private static boolean isClaimCreatorOrganisation(PcsCaseEntity pcsCaseEntity, String organisationId) {
        if (StringUtils.isBlank(organisationId) || pcsCaseEntity.getParties() == null) {
            return false;
        }
        return pcsCaseEntity.getParties().stream()
            .filter(PartyEntity::isClaimCreator)
            .map(PartyEntity::getOrganisationId)
            .anyMatch(organisationId::equals);
    }
}
