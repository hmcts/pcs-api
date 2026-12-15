package uk.gov.hmcts.reform.pcs.ccd.service.party;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnderlesseeMortgageeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;


import static java.util.Objects.requireNonNull;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

@Service
@AllArgsConstructor
@Slf4j
public class PartyService {

    private static final String PERSON_UNKNOWN_NAME = "Person unknown";

    private final PartyRepository partyRepository;
    private final AddressMapper addressMapper;
    private final OrganisationService organisationService;
    private final FeatureToggleService featureToggleService;
    private final PostcodeValidator postcodeValidator;

    public void createAllParties(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity, ClaimEntity claimEntity) {
        if (pcsCaseEntity.isCitizenClaim()) {
            createCitizenClaimants(pcsCase.getCitizenPossessionClaim(), pcsCaseEntity, claimEntity);
        } else {
            createLegalRepClaimants(pcsCase, pcsCaseEntity, claimEntity);
        }

        List<PartyEntity> defendants = createDefendants(pcsCase);
        defendants.forEach(
            defendant -> {
                pcsCaseEntity.addParty(defendant);
                claimEntity.addParty(defendant, PartyRole.DEFENDANT);
            }
        );

        List<PartyEntity> underlesseeOrMortgagees = createUnderlesseeOrMortgagees(pcsCase);
        underlesseeOrMortgagees.forEach(
            underlesseeOrMortgagee -> {
                pcsCaseEntity.addParty(underlesseeOrMortgagee);
                claimEntity.addParty(underlesseeOrMortgagee, PartyRole.UNDERLESSEE_OR_MORTGAGEE);
            }
        );
    }

    private void createLegalRepClaimants(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity, ClaimEntity claimEntity) {
        var orgDetails = organisationService.getOrganisationDetailsForCurrentUser();
        claimEntity.setLegalRepOrganisationName(legalRepOrganisationName(orgDetails, pcsCase));
        PartyEntity claimant = findClaimantStub(pcsCaseEntity).orElseGet(PartyEntity::new);
        populateClaimant(claimant, pcsCase, orgDetails.getOrganisationIdentifier(), orgDetails.getOrgProfileId());
        pcsCaseEntity.addParty(claimant);
        claimEntity.addParty(claimant, PartyRole.CLAIMANT);

        createAdditionalClaimants(pcsCase, claimant).forEach(
            additionalClaimant -> {
                pcsCaseEntity.addParty(additionalClaimant);
                claimEntity.addParty(additionalClaimant, PartyRole.CLAIMANT);
            }
        );
    }

    /**
     * The claimant who made the claim in the citizen service, on the party created for them with the case, and the
     * claimants they named alongside them. Manage Case has no fields for a claimant who signs in, so their details are
     * read from the citizen claim.
     */
    private void createCitizenClaimants(CitizenPossessionClaim claim, PcsCaseEntity pcsCaseEntity,
                                        ClaimEntity claimEntity) {
        PartyEntity claimant = findClaimantStub(pcsCaseEntity)
            .orElseThrow(() -> new IllegalStateException(
                "No claimant party on case " + pcsCaseEntity.getCaseReference()));
        claimant.setRemoved(false);
        applyCitizenClaimantDetails(claimant, claim.getClaimant());
        CitizenClaimOtherInformation otherInformation = claim.getOtherInformation();
        if (otherInformation != null && isNotBlank(otherInformation.getPcqId())) {
            claimant.setPcqId(otherInformation.getPcqId());
        }
        claimEntity.addParty(partyRepository.save(claimant), PartyRole.CLAIMANT);

        List<PartyEntity> additionalClaimants = Optional.ofNullable(claim.getAdditionalClaimants())
            .orElse(List.of()).stream()
            .filter(Objects::nonNull)
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .map(details -> {
                PartyEntity party = new PartyEntity();
                party.setRemoved(false);
                applyCitizenClaimantDetails(party, details);
                return party;
            })
            .toList();
        partyRepository.saveAll(additionalClaimants).forEach(additionalClaimant -> {
            pcsCaseEntity.addParty(additionalClaimant);
            claimEntity.addParty(additionalClaimant, PartyRole.CLAIMANT);
        });
    }

    private void applyCitizenClaimantDetails(PartyEntity party, CitizenClaimantDetails details) {
        party.setNameKnown(VerticalYesNo.YES);
        party.setNameOverridden(YesOrNo.NO);
        // Claimant name readers (case list, claimant tab, the defendant's journey) use orgName, as ExUI sets it
        party.setOrgName(citizenClaimantName(details));
        if (details.getIndividualOrOrganisation() != CitizenClaimantKind.ORGANISATION) {
            party.setFirstName(details.getFirstName());
            party.setLastName(details.getLastName());
        }
        party.setAddressKnown(VerticalYesNo.YES);
        party.setAddress(mapAddress(details.getAddress()));
        party.setEmailAddress(StringUtils.isBlank(details.getEmailAddress()) ? null : details.getEmailAddress());

        boolean phoneProvided = details.getContactByPhone() == VerticalYesNo.YES
            && isNotBlank(details.getPhoneNumber());
        party.setPhoneNumberProvided(VerticalYesNo.from(phoneProvided));
        party.setPhoneNumber(phoneProvided ? details.getPhoneNumber() : null);
        if (details.getContactByText() == VerticalYesNo.YES) {
            party.setTextMessageNumber(details.effectiveTextNumber());
        }

        ContactPreferencesEntity preferences = Optional.ofNullable(party.getContactPreferences())
            .orElseGet(ContactPreferencesEntity::new);
        preferences.setContactByEmail(VerticalYesNo.from(isNotBlank(details.getEmailAddress())));
        preferences.setContactByPhone(details.getContactByPhone());
        preferences.setContactByText(details.getContactByText());
        preferences.setContactByPost(VerticalYesNo.YES);
        party.setContactPreferences(preferences);
    }

    private static String citizenClaimantName(CitizenClaimantDetails claimant) {
        if (claimant.getIndividualOrOrganisation() == CitizenClaimantKind.ORGANISATION) {
            return claimant.getOrganisationName();
        }
        return Stream.of(claimant.getFirstName(), claimant.getLastName())
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(" "));
    }

    public PartyEntity getPartyEntityByEntityId(UUID entityId, long caseReference) {
        return partyRepository.queryPartyById(entityId, caseReference)
            .orElseThrow(() -> new PartyNotFoundException(
                "No party found for entity ID: " + entityId + " and case reference: " + caseReference));
    }

    public PartyEntity getPartyEntityByIdamId(String idamId, long caseReference) {
        return partyRepository.queryPartyByIdamId(idamId, caseReference)
            .orElseThrow(() -> new PartyNotFoundException(
                "No party found for IDAM ID: " + idamId + " and case reference: " + caseReference));
    }

    public String getPartyName(PartyEntity partyEntity) {
        if (partyEntity.getNameKnown() == VerticalYesNo.NO) {
            return PERSON_UNKNOWN_NAME;
        }
        String partyName = PartyDisplayMapper.displayName(
            partyEntity.getOrgName(), partyEntity.getFirstName(), partyEntity.getLastName());
        return partyName.isBlank() ? PERSON_UNKNOWN_NAME : partyName;
    }

    public boolean isActive(PartyEntity partyEntity) {
        return !partyEntity.isRemoved();
    }

    public String getPartyLabel(ClaimEntity mainClaim, UUID partyId) {
        ClaimPartyEntity applicantClaimParty = getClaimParty(mainClaim, partyId);

        if (applicantClaimParty.getRole() == PartyRole.CLAIMANT) {
            return "Claimant %d".formatted(applicantClaimParty.getRank());
        } else if (applicantClaimParty.getRole() == PartyRole.DEFENDANT) {
            return "Defendant %d".formatted(applicantClaimParty.getRank());
        } else {
            return null;
        }
    }

    public PartyEntity getPrimaryClaimantPartyEntity(PcsCaseEntity pcsCaseEntity) {
        return getPrimaryPartyEntityOfRole(pcsCaseEntity, PartyRole.CLAIMANT);
    }

    public PartyEntity getPrimaryDefendantPartyEntity(PcsCaseEntity pcsCaseEntity) {
        return getPrimaryPartyEntityOfRole(pcsCaseEntity, PartyRole.DEFENDANT);
    }

    private static PartyEntity getPrimaryPartyEntityOfRole(PcsCaseEntity pcsCaseEntity, PartyRole role) {
        ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();

        return mainClaim.getClaimParties().stream()
            .filter(claimPartyEntity -> claimPartyEntity.getRole() == role)
            .findFirst()
            .map(ClaimPartyEntity::getParty)
            .orElseThrow(() -> new PartyNotFoundException("No party of type %s found on case".formatted(role)));
    }

    public boolean canSendEmailNotification(PartyEntity party, PartyRole role) {
        if (party.getEmailAddress() == null) {
            return false;
        }

        if (role == PartyRole.CLAIMANT) {
            return true;
        }

        ContactPreferencesEntity preferences = party.getContactPreferences();
        return preferences != null
            && preferences.getContactByEmail() != null
            && preferences.getContactByEmail().toBoolean();
    }

    public PartyRole getPartyRole(PartyEntity partyEntity) {
        ClaimEntity mainClaim = partyEntity.getPcsCase().getClaims().getFirst();
        return mainClaim.getClaimParties().stream()
                .filter(claimPartyEntity -> claimPartyEntity.getParty().getId().equals(partyEntity.getId()))
                .findFirst()
                .map(ClaimPartyEntity::getRole)
                .orElseThrow(() -> new PartyNotFoundException("Party not found on main claim"));
    }

    public PartyEntity getPartyEntityById(UUID partyId, long caseReference) {
        return partyRepository.findByIdAndPcsCaseCaseReference(partyId, caseReference)
            .orElseThrow(() -> new IllegalStateException(
                "No party found for party ID: " + partyId + " and case reference: " + caseReference
            ));
    }

    /**
     * The claimant party a shell case is created with, marked as the claim creator so CaseAccessGroups
     * derive during the draft phase, before there is a claim role to read. Both organisation values are
     * required: without them the case derives no group, and group access is the only way in, so nobody
     * could open it.
     */
    public void createClaimantStub(PcsCaseEntity pcsCaseEntity) {
        var orgDetails = organisationService.getOrganisationDetailsForCurrentUser();

        requireNonNull(orgDetails, "Organisation must be provided to create a case");

        String organisationId = orgDetails.getOrganisationIdentifier();
        String organisationProfileId = orgDetails.getOrgProfileId();

        if (StringUtils.isBlank(organisationProfileId)) {
            throw new IllegalArgumentException(
                "Organisation profile ID must be provided to create a case for organisation " + organisationId);
        }
        PartyEntity claimantParty = new PartyEntity();
        claimantParty.setRemoved(false);
        claimantParty.setOrganisationId(organisationId);
        claimantParty.setOrganisationProfileId(organisationProfileId);
        claimantParty.setClaimCreator(true);
        pcsCaseEntity.addParty(claimantParty);
    }

    /**
     * The firm's name, stored on the claim because later emails are not sent as a user of the firm. It is the name
     * My HMCTS holds for the current user's organisation, or failing that the one the claim was started with.
     */
    private static String legalRepOrganisationName(OrganisationDetailsResponse orgDetails, PCSCase pcsCase) {
        if (isNotBlank(orgDetails.getName())) {
            return orgDetails.getName();
        }
        ClaimantInformation claimantInformation = pcsCase.getClaimantInformation();
        return claimantInformation != null && isNotBlank(claimantInformation.getClaimantName())
            ? claimantInformation.getClaimantName()
            : null;
    }

    private Optional<PartyEntity> findClaimantStub(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getParties().stream()
            .filter(PartyEntity::isClaimCreator)
            .findFirst();
    }

    private void populateClaimant(PartyEntity claimantParty, PCSCase pcsCase,
                                  String organisationIdForCurrentUser, String orgProfileId) {

        if (ClaimMadeFor.isForClient(pcsCase.getClaimMadeFor())) {
            ClientClaimantDetails client = ClientClaimantDetails.forClient(pcsCase)
                .orElseThrow(() -> new IllegalArgumentException("Client claimant details must be provided"));
            setClientClaimant(client, claimantParty);
        } else {
            ClaimantInformation claimantInformation = pcsCase.getClaimantInformation();
            requireNonNull(claimantInformation, "Claimant must be provided");
            setClaimantOrgName(claimantInformation, claimantParty);
        }
        claimantParty.setRemoved(false);
        setClaimantOrganisation(claimantParty, organisationIdForCurrentUser, orgProfileId);

        ClaimantContactPreferences claimantContactPreferences = pcsCase.getClaimantContactPreferences();
        AddressUK contactAddress = resolveContactAddress(claimantContactPreferences);

        claimantParty.setAddress(mapAddress(contactAddress));

        String contactEmail = isNotBlank(claimantContactPreferences.getOverriddenClaimantContactEmail())
            ? claimantContactPreferences.getOverriddenClaimantContactEmail()
            : claimantContactPreferences.getClaimantContactEmail();

        claimantParty.setEmailAddress(contactEmail);
        claimantParty.setNameKnown(VerticalYesNo.YES);

        VerticalYesNo phoneNumberProvided = claimantContactPreferences.getClaimantProvidePhoneNumber();

        claimantParty.setPhoneNumberProvided(phoneNumberProvided);
        if (phoneNumberProvided == VerticalYesNo.YES) {
            claimantParty.setPhoneNumber(claimantContactPreferences.getClaimantContactPhoneNumber());
        }

        partyRepository.save(claimantParty);
    }

    /**
     * Keeps creation-time values: rd-professional returns null on blips, and an unconditional
     * assign would wipe the org - leaving nobody able to open the case.
     */
    private void setClaimantOrganisation(PartyEntity claimantParty, String organisationId,
                                         String orgProfileId) {
        if (organisationId != null) {
            claimantParty.setOrganisationId(organisationId);
        } else {
            log.warn("No organisation ID returned for the current user, keeping the one stored at case "
                         + "creation for party {}", claimantParty.getId());
        }
        if (StringUtils.isNotBlank(orgProfileId)) {
            claimantParty.setOrganisationProfileId(orgProfileId);
        } else {
            log.warn("No organisation profile ID returned for the current user, keeping the one stored "
                         + "at case creation for party {}", claimantParty.getId());
        }
    }

    private void setClientClaimant(ClientClaimantDetails client, PartyEntity claimantParty) {
        if (client.getClientClaimantType() == ClientClaimantType.ORGANISATION) {
            claimantParty.setOrgName(StringUtils.trimToNull(client.getOrganisationName()));
            claimantParty.setFirstName(null);
            claimantParty.setLastName(null);
        } else {
            claimantParty.setOrgName(null);
            claimantParty.setFirstName(client.getFirstName());
            claimantParty.setLastName(client.getLastName());
        }
        claimantParty.setNameOverridden(null);
        claimantParty.setRegisteredAddress(mapAddress(client.getRegisteredAddress()));
    }

    private static void setClaimantOrgName(ClaimantInformation claimantInformation, PartyEntity claimantParty) {
        claimantParty.setFirstName(null);
        claimantParty.setLastName(null);
        claimantParty.setRegisteredAddress(null);
        if (claimantInformation.getOrgNameFound() == YesOrNo.NO) {
            claimantParty.setNameOverridden(YesOrNo.YES);
            claimantParty.setOrgName(claimantInformation.getFallbackClaimantName());
        } else if (claimantInformation.getIsClaimantNameCorrect() == VerticalYesNo.NO) {
            claimantParty.setNameOverridden(YesOrNo.YES);
            claimantParty.setOrgName(claimantInformation.getOverriddenClaimantName());
        } else {
            claimantParty.setNameOverridden(YesOrNo.NO);
            claimantParty.setOrgName(claimantInformation.getClaimantName());
        }
    }

    /**
     * The other claimants a legal representative names for a private landlord client, each mapped as the client
     * claimant is: the name, the registered address, and the firm's service address and organisation, as the firm
     * represents every claimant.
     */
    private List<PartyEntity> createAdditionalClaimants(PCSCase pcsCase, PartyEntity claimant) {
        PrivateLandlordClaim privateLandlordClaim = pcsCase.getPrivateLandlordClaim();
        if (!pcsCase.isPrivateLandlordCase()
            || !ClaimMadeFor.isForClient(pcsCase.getClaimMadeFor())
            || privateLandlordClaim == null
            || privateLandlordClaim.getHasAdditionalClaimants() != VerticalYesNo.YES
            || privateLandlordClaim.getAdditionalClaimants() == null) {
            return List.of();
        }

        List<PartyEntity> additionalClaimants = privateLandlordClaim.getAdditionalClaimants().stream()
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .map(details -> createAdditionalClaimant(details, claimant))
            .toList();
        return partyRepository.saveAll(additionalClaimants);
    }

    private PartyEntity createAdditionalClaimant(AdditionalClaimantDetails details, PartyEntity claimant) {
        PartyEntity party = new PartyEntity();
        party.setRemoved(false);
        party.setNameKnown(VerticalYesNo.YES);
        if (details.getClaimantType() == AdditionalClaimantType.ORGANISATION) {
            party.setOrgName(StringUtils.trimToNull(details.getOrganisationName()));
        } else {
            party.setFirstName(details.getFirstName());
            party.setLastName(details.getLastName());
        }
        party.setRegisteredAddress(mapAddress(details.getAddress()));
        party.setAddress(copyOf(claimant.getAddress()));
        party.setOrganisationId(claimant.getOrganisationId());
        party.setOrganisationProfileId(claimant.getOrganisationProfileId());
        return party;
    }

    private static AddressEntity copyOf(AddressEntity address) {
        if (address == null) {
            return null;
        }
        return AddressEntity.builder()
            .addressLine1(address.getAddressLine1())
            .addressLine2(address.getAddressLine2())
            .addressLine3(address.getAddressLine3())
            .postTown(address.getPostTown())
            .county(address.getCounty())
            .postcode(address.getPostcode())
            .country(address.getCountry())
            .build();
    }

    private List<PartyEntity> createDefendants(PCSCase pcsCase) {
        requireNonNull(pcsCase.getDefendant1(), "Defendant 1 must be provided");

        List<PartyEntity> allDefendants = new ArrayList<>();
        allDefendants.add(createDefendant(pcsCase.getDefendant1()));

        if (pcsCase.getAddAnotherDefendant() == VerticalYesNo.YES) {
            pcsCase.getAdditionalDefendants().stream()
                .map(ListValue::getValue)
                .map(this::createDefendant)
                .forEach(allDefendants::add);
        }

        partyRepository.saveAll(allDefendants);

        return allDefendants;
    }

    public PartyEntity createDefendant(DefendantDetails defendantDetails) {
        PartyEntity defendantEntity = new PartyEntity();
        defendantEntity.setRemoved(false);

        VerticalYesNo nameKnown = defendantDetails.getNameKnown();
        defendantEntity.setNameKnown(nameKnown);
        if (nameKnown == VerticalYesNo.YES) {
            defendantEntity.setFirstName(defendantDetails.getFirstName());
            defendantEntity.setLastName(defendantDetails.getLastName());
        }

        VerticalYesNo addressKnown = defendantDetails.getAddressKnown();
        defendantEntity.setAddressKnown(addressKnown);
        if (addressKnown == VerticalYesNo.YES) {
            VerticalYesNo addressSameAsPossession = defendantDetails.getAddressSameAsPossession();
            defendantEntity.setAddressSameAsProperty(addressSameAsPossession);
            if (addressSameAsPossession == VerticalYesNo.NO) {
                defendantEntity.setAddress(mapAddress(defendantDetails.getCorrespondenceAddress()));
            }
        }

        return defendantEntity;
    }

    private List<PartyEntity> createUnderlesseeOrMortgagees(PCSCase pcsCase) {
        if (pcsCase.getHasUnderlesseeOrMortgagee() != VerticalYesNo.YES) {
            return List.of();
        }

        requireNonNull(pcsCase.getUnderlesseeOrMortgagee1(), "Underlessee or mortgagee 1 must be provided");

        List<PartyEntity> allUnderlesseeOrMortgagees = new ArrayList<>();
        allUnderlesseeOrMortgagees.add(createUnderlesseeOrMortgagee(pcsCase.getUnderlesseeOrMortgagee1()));

        if (pcsCase.getAddAdditionalUnderlesseeOrMortgagee() == VerticalYesNo.YES) {
            pcsCase.getAdditionalUnderlesseeOrMortgagee().stream()
                .map(ListValue::getValue)
                .map(this::createUnderlesseeOrMortgagee)
                .forEach(allUnderlesseeOrMortgagees::add);
        }

        partyRepository.saveAll(allUnderlesseeOrMortgagees);

        return allUnderlesseeOrMortgagees;
    }

    private PartyEntity createUnderlesseeOrMortgagee(UnderlesseeMortgageeDetails underlesseeMortgageeDetails) {

        PartyEntity underlesseeMortgageeEntity = new PartyEntity();
        underlesseeMortgageeEntity.setRemoved(false);

        VerticalYesNo nameKnown = underlesseeMortgageeDetails.getNameKnown();
        underlesseeMortgageeEntity.setNameKnown(nameKnown);
        if (nameKnown == VerticalYesNo.YES) {
            underlesseeMortgageeEntity.setOrgName(underlesseeMortgageeDetails.getName());
        }

        VerticalYesNo addressKnown = underlesseeMortgageeDetails.getAddressKnown();
        underlesseeMortgageeEntity.setAddressKnown(addressKnown);
        if (addressKnown == VerticalYesNo.YES) {
            underlesseeMortgageeEntity
                .setAddress(mapAddress(underlesseeMortgageeDetails.getAddress()));
        }

        return underlesseeMortgageeEntity;
    }

    public AddressEntity mapAddress(AddressUK address) {
        if (address == null) {
            return null;
        }

        if (featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            if (postcodeValidator.isValidPostcode(address.getPostCode())) {
                return addressMapper.toAddressEntityAndNormalise(address);
            }
            return addressMapper.toCorrespondenceAddressEntity(address);
        }

        return addressMapper.toAddressEntityAndNormalise(address);
    }

    private AddressUK resolveContactAddress(ClaimantContactPreferences contactPreferences) {
        if (contactPreferences.getOverriddenClaimantContactAddress() != null) {
            return contactPreferences.getOverriddenClaimantContactAddress();
        }
        return contactPreferences.getOrganisationAddress();
    }

    private static ClaimPartyEntity getClaimParty(ClaimEntity claim, UUID partyId) {
        return claim.getClaimParties().stream()
            .filter(claimPartyEntity -> partyId.equals(claimPartyEntity.getParty().getId()))
            .findFirst()
            .orElseThrow(() -> new PartyNotFoundException("Party not found"));
    }

}
