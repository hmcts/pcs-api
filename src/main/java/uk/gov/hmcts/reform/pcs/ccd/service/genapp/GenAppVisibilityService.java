package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.OrganisationRepository;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

@Service
@AllArgsConstructor
public class GenAppVisibilityService {

    private final OrganisationRepository organisationRepository;

    private static final Set<String> INTERNAL_ROLES = Stream.concat(
        Arrays.stream(CASEWORKER_ROLES),
        Arrays.stream(JUDICIAL_HISTORY_ROLES)
    ).map(UserRole::getRole).collect(Collectors.toUnmodifiableSet());

    public boolean isGenAppVisibleToUser(GenAppEntity genAppEntity,
                                         String userId,
                                         String organisationId,
                                         Collection<String> currentUserRoles) {
        if (genAppEntity == null) {
            return false;
        }

        if (!GenAppState.isIssued(genAppEntity.getState())) {
            return false;
        }

        if (genAppEntity.getWithoutNotice() != VerticalYesNo.YES) {
            return true;
        }

        return isWithoutNoticeVisibleToUser(genAppEntity.getParty(), userId, organisationId, currentUserRoles);
    }

    public boolean isWithoutNoticeVisibleToUser(PartyEntity party,
                                                String userId,
                                                String organisationId,
                                                Collection<String> currentUserRoles) {

        if (isInternalUser(currentUserRoles)) {
            return true;
        }

        if (party == null || userId == null) {
            return false;
        }

        if (userId.equals(party.getIdamId())) {
            return true;
        }

        if (organisationId == null) {
            return false;
        }

        return isPartyRepresentedByOrganisation(organisationId, party);
    }

    /**
     * Whether a legal representative's organisation represents a party: a claimant carries their solicitor's
     * organisation, and a defendant's solicitor is linked to them by notice of change.
     */
    public boolean isPartyRepresentedByOrganisation(String organisationId, PartyEntity party) {
        return organisationId.equals(party.getOrganisationId())
            || organisationRepository.isOrganisationLinkedToPartyAndActive(organisationId, party.getId());
    }

    public boolean isGenAppDocumentVisibleToUser(GenAppEntity genAppEntity,
                                                 String userId,
                                                 String organisationId,
                                                 Collection<String> currentUserRoles) {
        if (genAppEntity == null) {
            return false;
        }

        if (isInternalUser(currentUserRoles)) {
            return isGenAppDocumentVisibleToInternalUsers(genAppEntity);
        }

        if (genAppEntity.getWithoutNotice() == VerticalYesNo.YES) {
            return isWithoutNoticeVisibleToUser(genAppEntity.getParty(), userId, organisationId, currentUserRoles);
        }

        return isGenAppVisibleToUser(genAppEntity, userId, organisationId, currentUserRoles);
    }

    /** Case file view, the case bundle and the system user's documents all follow this rule. */
    public static boolean isGenAppDocumentVisibleToInternalUsers(GenAppEntity genAppEntity) {
        return genAppEntity.getWithoutNotice() == VerticalYesNo.YES
            || GenAppState.isIssued(genAppEntity.getState());
    }

    public List<GenAppEntity> getVisibleGenAppsToUser(Collection<GenAppEntity> genApps,
                                                      String userId,
                                                      String organisationId) {
        return getVisibleGenAppsToUser(genApps, userId, organisationId, List.of());
    }

    public List<GenAppEntity> getVisibleGenAppsToUser(Collection<GenAppEntity> genApps,
                                                      String userId,
                                                      String organisationId,
                                                      Collection<String> currentUserRoles) {
        if (genApps == null || genApps.isEmpty()) {
            return List.of();
        }

        return genApps.stream()
            .filter(Objects::nonNull)
            .sorted(Comparator.comparing(
                GenAppEntity::getApplicationSubmittedDate,
                Comparator.nullsLast(Comparator.reverseOrder())
            ))
            .filter(genAppEntity -> isGenAppVisibleToUser(genAppEntity, userId, organisationId, currentUserRoles))
            .toList();
    }

    public static boolean isInternalUser(Collection<String> currentUserRoles) {
        if (currentUserRoles == null || currentUserRoles.isEmpty()) {
            return false;
        }

        return currentUserRoles.stream().anyMatch(INTERNAL_ROLES::contains);
    }
}
