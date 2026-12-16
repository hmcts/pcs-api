package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;

/**
 * Who may use the events a citizen claimant shares with defendants: making an application and uploading
 * additional documents. The citizen who made the claim, recognised as for the citizen claim events by their IDAM id
 * on the claim creator party, may use them only while the private landlord journey is switched on. Anyone else on
 * the claimant side, such as the legal representative who made a claim, is refused. Defendants and their
 * representatives are left to the event's own grants.
 */
@Service
@RequiredArgsConstructor
public class CitizenClaimantEventAccess {

    private final CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    private final PcsCaseService pcsCaseService;
    private final FeatureToggleService featureToggleService;
    private final SecurityContextService securityContextService;
    private final OrganisationService organisationService;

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
        if (pcsCaseEntity.isCitizenClaim()
            && citizenPossessionClaimCaseService.isCurrentUserClaimCreator(pcsCaseEntity)) {
            return featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)
                ? Optional.empty()
                : Optional.of(SERVICE_NOT_AVAILABLE);
        }
        if (isOnClaimantSide(pcsCaseEntity)) {
            return Optional.of(CASE_ACCESS_DENIED);
        }
        return Optional.empty();
    }

    private boolean isOnClaimantSide(PcsCaseEntity pcsCaseEntity) {
        String currentUserId = securityContextService.getCurrentUserId();
        if (currentUserId == null || isDefendant(pcsCaseEntity, currentUserId)) {
            return false;
        }
        if (claimantParties(pcsCaseEntity).anyMatch(party -> currentUserId.equals(party.getIdamId()))) {
            return true;
        }
        if (isCitizen() || claimantParties(pcsCaseEntity).noneMatch(party -> party.getOrganisationId() != null)) {
            return false;
        }
        String organisationId = organisationService.getOrganisationIdForCurrentUser();
        return organisationId != null
            && claimantParties(pcsCaseEntity).anyMatch(party -> organisationId.equals(party.getOrganisationId()));
    }

    private boolean isCitizen() {
        UserInfo userInfo = securityContextService.getCurrentUserDetails();
        return userInfo != null && userInfo.getRoles() != null
            && userInfo.getRoles().contains(UserRole.CITIZEN.getRole());
    }

    private static boolean isDefendant(PcsCaseEntity pcsCaseEntity, String currentUserId) {
        ClaimEntity mainClaim = pcsCaseEntity.getMainClaim();
        return mainClaim != null && mainClaim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.DEFENDANT)
            .map(ClaimPartyEntity::getParty)
            .anyMatch(party -> !party.isRemoved() && currentUserId.equals(party.getIdamId()));
    }

    private static Stream<PartyEntity> claimantParties(PcsCaseEntity pcsCaseEntity) {
        ClaimEntity mainClaim = pcsCaseEntity.getMainClaim();
        Stream<PartyEntity> claimants = mainClaim == null
            ? Stream.empty()
            : mainClaim.getClaimParties().stream()
                .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
                .map(ClaimPartyEntity::getParty);
        return Stream.concat(pcsCaseEntity.getParties().stream().filter(PartyEntity::isClaimCreator), claimants)
            .filter(party -> !party.isRemoved());
    }
}
