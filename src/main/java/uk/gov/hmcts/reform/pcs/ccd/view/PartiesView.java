package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.OrganisationPolicy;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.LegalRepresentative;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@AllArgsConstructor
public class PartiesView {

    private final SecurityContextService securityContextService;
    private final ModelMapper modelMapper;
    private final ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        List<ClaimEntity> claims = pcsCaseEntity.getClaims();
        if (claims.isEmpty()) {
            return;
        }

        boolean isCitizen = securityContextService.getCurrentUserDetails().getRoles()
            .contains(UserRole.CITIZEN.getRole());
        String currentUserId = securityContextService.getCurrentUserId();
        List<ClaimPartyEntity> claimParties = claims.getFirst().getClaimParties();

        pcsCase.setAllClaimants(mapPartiesByRole(claimParties, PartyRole.CLAIMANT, isCitizen, currentUserId));
        pcsCase.setAllDefendants(mapPartiesByRole(claimParties, PartyRole.DEFENDANT, isCitizen, currentUserId));
        pcsCase.setAllUnderlesseeOrMortgagees(mapPartiesByRole(claimParties, PartyRole.UNDERLESSEE_OR_MORTGAGEE,
                                                               isCitizen, currentUserId));
        pcsCase.setAllLitigationFriends(mapPartiesByRole(claimParties, PartyRole.LITIGATION_FRIEND,
                                                          isCitizen, currentUserId));

        Optional.ofNullable(pcsCase.getAllDefendants())
            .ifPresent(defendants -> defendants
                .forEach(def -> initialiseOrgPolicy(def.getValue())));

        // workaround for https://hmcts.atlassian.net/browse/EXUI-5537
        setFormattedDefendantNames(pcsCase);
    }

    private void initialiseOrgPolicy(Party party) {
        party.setOrganisationPolicy(
            Optional.ofNullable(party.getOrganisationPolicy())
                .orElseGet(OrganisationPolicy::new)
        );

        setDefaultOrgPolicyFields(party.getOrganisationPolicy());
    }

    private void setDefaultOrgPolicyFields(OrganisationPolicy<UserRole> organisationPolicy) {
        organisationPolicy.setOrgPolicyCaseAssignedRole(
            Optional.ofNullable(organisationPolicy.getOrgPolicyCaseAssignedRole())
                .orElse(UserRole.DEFENDANT_SOLICITOR)
        );
    }

    private List<ListValue<Party>> mapPartiesByRole(List<ClaimPartyEntity> claimParties, PartyRole role,
                                                    boolean isCitizen, String currentUserId) {
        List<ListValue<Party>> result = claimParties.stream()
            .filter(cp -> cp.getRole() == role)
            .filter(cp -> isActive(cp.getParty()))
            .map(cp -> toListValue(cp, isCitizen, currentUserId))
            .toList();
        return result.isEmpty() ? null : result;
    }

    private boolean isActive(PartyEntity partyEntity) {
        return !partyEntity.isRemoved();
    }

    private ListValue<Party> toListValue(ClaimPartyEntity claimPartyEntity, boolean isCitizen, String currentUserId) {
        PartyEntity partyEntity = claimPartyEntity.getParty();
        boolean isCurrentUser = partyEntity.getIdamId() != null
            && partyEntity.getIdamId().equals(currentUserId);

        //Citizens only see full details for their own party, other party details are partial
        boolean shouldRedact = isCitizen && !isCurrentUser;
        Party party = shouldRedact
            ? toPartialParty(partyEntity)
            : toParty(partyEntity);
        party.setRank(claimPartyEntity.getRank());

        //Only populated for litigation friends
        PartyEntity actingForParty = claimPartyEntity.getActingForParty();
        party.setActingForPartyId(actingForParty != null ? actingForParty.getId().toString() : null);

        return ListValue.<Party>builder()
            .id(claimPartyEntity.getId().getPartyId().toString())
            .value(party)
            .build();
    }

    private Party toParty(PartyEntity entity) {
        return Party.builder()
            .id(entity.getId().toString())
            .firstName(entity.getFirstName())
            .lastName(entity.getLastName())
            .orgName(entity.getOrgName())
            .nameKnown(entity.getNameKnown())
            .emailAddress(entity.getEmailAddress())
            .address(convertAddress(entity.getAddress()))
            .registeredAddress(convertAddress(entity.getRegisteredAddress()))
            .addressKnown(entity.getAddressKnown())
            .addressSameAsProperty(entity.getAddressSameAsProperty())
            .phoneNumber(entity.getPhoneNumber())
            .phoneNumberProvided(entity.getPhoneNumberProvided())
            .dateOfBirth(entity.getDateOfBirth())
            .legalRepresentative(buildLegalRepresentative(entity))
            .build();
    }

    private Party toPartialParty(PartyEntity entity) {
        return Party.builder()
            .firstName(entity.getFirstName())
            .lastName(entity.getLastName())
            .orgName(entity.getOrgName())
            .nameKnown(entity.getNameKnown())
            .address(convertAddress(entity.getAddress()))
            .addressKnown(entity.getAddressKnown())
            .addressSameAsProperty(entity.getAddressSameAsProperty())
            .dateOfBirth(entity.getDateOfBirth())
            .build();
    }

    private LegalRepresentative buildLegalRepresentative(PartyEntity partyEntity) {
        if (partyEntity == null || partyEntity.getClaimPartyOrganisationList() == null) {
            return null;
        }

        Long caseReference = partyEntity.getPcsCase().getCaseReference();

        return partyEntity.getClaimPartyOrganisationList().stream()
            .filter(legalRep -> legalRep != null && legalRep.getActive() == YesOrNo.YES)
            .map(ClaimPartyOrganisationEntity::getOrganisation)
            .filter(Objects::nonNull)
            .map(lro -> toLegalRepresentative(lro, caseReference))
            .findFirst()
            .orElse(null);
    }

    private LegalRepresentative toLegalRepresentative(OrganisationEntity orgEntity, Long caseRef) {
        // Look the row up directly: walking orgEntity.getClaimPartyContactDetails() loads every case the
        // organisation has ever been party to (one query per row), which is O(cases per organisation).
        Optional<ClaimPartyContactDetailsEntity> contactDetails = caseRef == null
            ? Optional.empty()
            : claimPartyContactDetailsRepository
                .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc(
                    orgEntity.getOrganisationId(), caseRef);

        return LegalRepresentative.builder()
            .organisationName(orgEntity.getOrganisationName())
            .telephoneNumber(contactDetails.map(ClaimPartyContactDetailsEntity::getPhoneNumber)
                                 .orElse(null))
            .emailAddress(contactDetails.map(ClaimPartyContactDetailsEntity::getEmailAddress)
                              .orElse(null))
            .address(contactDetails.map(cd -> convertAddress(cd.getAddress()))
                         .orElse(null))
            .build();
    }

    private AddressUK convertAddress(AddressEntity address) {
        if (address == null) {
            return null;
        }
        return modelMapper.map(address, AddressUK.class);
    }

    public void setFormattedDefendantNames(PCSCase pcsCase) {
        List<ListValue<Party>> defendants = pcsCase.getAllDefendants();
        if (defendants != null && !defendants.isEmpty()) {
            List<String> knownNames = new ArrayList<>();
            boolean hasUnknownDefendants = false;

            for (ListValue<Party> defendant : defendants) {
                Party party = defendant.getValue();
                if (isNameUnknown(party)) {
                    hasUnknownDefendants = true;
                    continue;
                }
                knownNames.add("<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">"
                                   + party.getFirstName() + " " + party.getLastName()
                                   + "</div>");
            }

            pcsCase.setFormattedDefendantNames(StringUtils.join(knownNames, StringUtils.EMPTY));
            pcsCase.setHasUnknownDefendants(hasUnknownDefendants ? YesOrNo.YES : YesOrNo.NO);
        }
    }

    private static boolean isNameUnknown(Party party) {
        if (party.getNameKnown() != null) {
            return !party.getNameKnown().toBoolean();
        }
        // fallback
        return StringUtils.isBlank(party.getFirstName()) && StringUtils.isBlank(party.getLastName());
    }
}
