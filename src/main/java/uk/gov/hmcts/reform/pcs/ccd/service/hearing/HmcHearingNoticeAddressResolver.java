package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import java.util.Objects;

import org.springframework.stereotype.Service;

import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.form.DefenceCorrespondenceAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.service.form.RecipientAddressResolver;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

@Service
public class HmcHearingNoticeAddressResolver {

    static final String THE_OCCUPIER = "The occupier";
    static final String WELSH_THE_OCCUPIER = "Y meddiannydd";

    private final ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    private final RecipientAddressResolver recipientAddressResolver;
    private final DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    private final AddressMapper addressMapper;

    public HmcHearingNoticeAddressResolver(ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository,
                                           RecipientAddressResolver recipientAddressResolver,
                                           DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver,
                                           AddressMapper addressMapper
    ) {
        this.claimPartyContactDetailsRepository = claimPartyContactDetailsRepository;
        this.recipientAddressResolver = recipientAddressResolver;
        this.defenceCorrespondenceAddressResolver = defenceCorrespondenceAddressResolver;
        this.addressMapper = addressMapper;
    }

    
    /**
     * Who the notice is written to. A party with a legal representative is named and addressed through them, and
     * the representative's own reference is shown. A party with a litigation friend keeps their own name, with a
     * "by way of litigation friend" line, and the notice is addressed to the litigation friend.
     */
    public HmcHearingNoticeAddressee resolveAddressee(PcsCaseEntity pcsCase, ClaimEntity claim, PartyEntity recipient,
                                boolean isClaimant, boolean welsh) {
        OrganisationEntity legalRep = activeLegalRep(recipient);
        ClaimPartyContactDetailsEntity legalRepContact = legalRep == null || legalRep.getOrganisationId() == null
            ? null
            : claimPartyContactDetailsRepository
                .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc(
                    legalRep.getOrganisationId(), pcsCase.getCaseReference())
                .orElse(null);
        PartyEntity litigationFriend = litigationFriendFor(claim, recipient);
        String litigationFriendName = litigationFriend == null
            ? null : recipientAddressResolver.resolveDisplayName(litigationFriend, welsh);

        if (legalRep != null) {
            AddressEntity legalRepAddress = legalRepContact == null ? null : legalRepContact.getAddress();
            AddressUK address = legalRepAddress != null
                ? addressMapper.toAddressUK(legalRepAddress)
                : partyAddress(pcsCase, recipient, isClaimant);
            return new HmcHearingNoticeAddressee(legalRep.getOrganisationName(), litigationFriendName, address,
                legalRep.getOrganisationName(), legalRepContact == null ? null : legalRepContact.getContactReference());
        }

        String partyName = recipientName(recipient, welsh);
        if (litigationFriend != null) {
            AddressUK address = litigationFriend.getAddress() != null
                ? addressMapper.toAddressUK(litigationFriend.getAddress())
                : partyAddress(pcsCase, recipient, isClaimant);
            return new HmcHearingNoticeAddressee(partyName, litigationFriendName, address,
                litigationFriendName, null);
        }
        return new HmcHearingNoticeAddressee(partyName, null,
            partyAddress(pcsCase, recipient, isClaimant), partyName, null);
    }

    // A recipient whose name is not known is written to as the occupier
    private String recipientName(PartyEntity recipient, boolean welsh) {
        if (recipientAddressResolver.isPersonsUnknown(recipient)) {
            return welsh ? WELSH_THE_OCCUPIER : THE_OCCUPIER;
        }
        return recipientAddressResolver.resolveDisplayName(recipient, welsh);
    }

    private static PartyEntity litigationFriendFor(ClaimEntity claim, PartyEntity party) {
        if (claim.getClaimParties() == null) {
            return null;
        }
        return claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.LITIGATION_FRIEND)
            .filter(claimParty -> claimParty.getActingForParty() != null
                && party.getId().equals(claimParty.getActingForParty().getId()))
            .map(ClaimPartyEntity::getParty)
            .filter(Objects::nonNull)
            .filter(litigationFriend -> !litigationFriend.isRemoved())
            .findFirst()
            .orElse(null);
    }

    private AddressUK partyAddress(PcsCaseEntity pcsCase, PartyEntity recipient, boolean isClaimant) {
        if (!isClaimant) {
            return defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(
                recipient, pcsCase.getPropertyAddress());
        }
        AddressEntity address = recipientAddressResolver.resolvePostalAddress(
            recipient, PartyRole.CLAIMANT, pcsCase.getPropertyAddress());
        return address == null ? null : addressMapper.toAddressUK(address);
    }

    private static OrganisationEntity activeLegalRep(PartyEntity party) {
        if (party.getClaimPartyOrganisationList() == null) {
            return null;
        }
        return party.getClaimPartyOrganisationList().stream()
            .filter(link -> YesOrNo.YES.equals(link.getActive()))
            .map(ClaimPartyOrganisationEntity::getOrganisation)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(null);
    }

}
