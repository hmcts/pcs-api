package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HmcHearingNoticeAddressResolverTest {

    private static final long CASE_REFERENCE = 1234567890123456L;

    @Mock
    private ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    @Mock
    private DefenceCorrespondenceAddressResolver defenceCorrespondenceAddressResolver;
    @Mock
    private AddressMapper addressMapper;

    private HmcHearingNoticeAddressResolver underTest;

    private final AddressEntity propertyAddress = AddressEntity.builder().addressLine1("2 Renters Way").build();
    private final AddressUK defendantAddress = AddressUK.builder().addressLine1("2 Renters Way").build();
    private final PartyEntity claimant = party("Tom", "Landlord");
    private final PartyEntity defendant = party("Ann", "Tenant");
    private final List<ClaimPartyEntity> claimParties = new ArrayList<>();
    private ClaimEntity claim;
    private PcsCaseEntity pcsCase;

    @BeforeEach
    void setUp() {
        underTest = new HmcHearingNoticeAddressResolver(claimPartyContactDetailsRepository,
            new RecipientAddressResolver(), defenceCorrespondenceAddressResolver, addressMapper);
        claimParties.add(ClaimPartyEntity.builder().party(claimant).role(PartyRole.CLAIMANT).rank(1).build());
        claimParties.add(ClaimPartyEntity.builder().party(defendant).role(PartyRole.DEFENDANT).rank(1).build());
        claim = ClaimEntity.builder().claimParties(claimParties).build();
        pcsCase = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).propertyAddress(propertyAddress)
            .claims(List.of(claim)).build();
    }

    @Test
    void shouldAddressADefendantByNameAtTheirCorrespondenceAddress() {
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee).isEqualTo(
            new HmcHearingNoticeAddressee("Ann Tenant", null, defendantAddress, "Ann Tenant", null));
    }

    @Test
    void shouldAddressAClaimantAtTheirOwnAddress() {
        AddressEntity claimantAddressEntity = AddressEntity.builder().addressLine1("1 Landlord Lane").build();
        AddressUK claimantAddress = AddressUK.builder().addressLine1("1 Landlord Lane").build();
        claimant.setAddress(claimantAddressEntity);
        when(addressMapper.toAddressUK(claimantAddressEntity)).thenReturn(claimantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, claimant, true, false);

        assertThat(addressee.name()).isEqualTo("Tom Landlord");
        assertThat(addressee.address()).isEqualTo(claimantAddress);
        verifyNoInteractions(defenceCorrespondenceAddressResolver);
    }

    @Test
    void shouldAddressAPartyWithALitigationFriendToTheLitigationFriend() {
        PartyEntity litigationFriend = party("Lisa", "Friend");
        AddressEntity friendAddressEntity = AddressEntity.builder().addressLine1("5 Friend Close").build();
        AddressUK friendAddress = AddressUK.builder().addressLine1("5 Friend Close").build();
        litigationFriend.setAddress(friendAddressEntity);
        when(addressMapper.toAddressUK(friendAddressEntity)).thenReturn(friendAddress);
        claimParties.add(ClaimPartyEntity.builder().party(litigationFriend).role(PartyRole.LITIGATION_FRIEND)
            .rank(1).actingForParty(defendant).build());

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee).isEqualTo(
            new HmcHearingNoticeAddressee("Ann Tenant", "Lisa Friend", friendAddress, "Lisa Friend", null));
    }

    @Test
    void shouldUseThePartysAddressWhenTheLitigationFriendHasNone() {
        claimParties.add(ClaimPartyEntity.builder().party(party("Lisa", "Friend")).role(PartyRole.LITIGATION_FRIEND)
            .rank(1).actingForParty(defendant).build());
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee.litigationFriendName()).isEqualTo("Lisa Friend");
        assertThat(addressee.address()).isEqualTo(defendantAddress);
    }

    @Test
    void shouldIgnoreARemovedLitigationFriendOrOneActingForSomeoneElse() {
        PartyEntity removedFriend = party("Old", "Friend");
        removedFriend.setRemoved(true);
        claimParties.add(ClaimPartyEntity.builder().party(removedFriend).role(PartyRole.LITIGATION_FRIEND)
            .rank(1).actingForParty(defendant).build());
        claimParties.add(ClaimPartyEntity.builder().party(party("Other", "Friend"))
            .role(PartyRole.LITIGATION_FRIEND).rank(2).actingForParty(claimant).build());
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee.litigationFriendName()).isNull();
        assertThat(addressee.name()).isEqualTo("Ann Tenant");
    }

    @Test
    void shouldAddressAPartyWithALegalRepresentativeThroughThemWithTheirReference() {
        defendant.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder().party(defendant)
            .organisation(OrganisationEntity.builder().organisationId("ORG1")
                .organisationName("Possession Solicitors LLP").build())
            .active(YesOrNo.YES).build());
        AddressEntity legalRepAddressEntity = AddressEntity.builder().addressLine1("10 Law Street").build();
        AddressUK legalRepAddress = AddressUK.builder().addressLine1("10 Law Street").build();
        when(addressMapper.toAddressUK(legalRepAddressEntity)).thenReturn(legalRepAddress);
        when(claimPartyContactDetailsRepository
                 .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc("ORG1", CASE_REFERENCE))
            .thenReturn(Optional.of(ClaimPartyContactDetailsEntity.builder().contactReference("LR-REF-42")
                .address(legalRepAddressEntity).build()));

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee).isEqualTo(new HmcHearingNoticeAddressee("Possession Solicitors LLP", null,
            legalRepAddress, "Possession Solicitors LLP", "LR-REF-42"));
    }

    @Test
    void shouldUseThePartysAddressWhenTheLegalRepresentativeHasNoContactDetails() {
        defendant.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder().party(defendant)
            .organisation(OrganisationEntity.builder().organisationName("New Firm").build())
            .active(YesOrNo.YES).build());
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);

        assertThat(addressee).isEqualTo(
            new HmcHearingNoticeAddressee("New Firm", null, defendantAddress, "New Firm", null));
        verifyNoInteractions(claimPartyContactDetailsRepository);
    }

    @Test
    void shouldIgnoreALegalRepresentativeWhoNoLongerActs() {
        defendant.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder().party(defendant)
            .organisation(OrganisationEntity.builder().organisationName("Old Firm").build())
            .active(YesOrNo.NO).build());
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        assertThat(underTest.resolveAddressee(pcsCase, claim, defendant, false, false).name())
            .isEqualTo("Ann Tenant");
    }

    @Test
    void shouldAddressAPartyWhoseNameIsNotKnownAsTheOccupier() {
        defendant.setFirstName(null);
        defendant.setLastName(null);
        defendant.setNameKnown(VerticalYesNo.NO);
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee english = underTest.resolveAddressee(pcsCase, claim, defendant, false, false);
        HmcHearingNoticeAddressee welsh = underTest.resolveAddressee(pcsCase, claim, defendant, false, true);

        assertThat(english.name()).isEqualTo(HmcHearingNoticeAddressResolver.THE_OCCUPIER);
        assertThat(welsh.name()).isEqualTo("Y meddiannydd");
    }

    @Test
    void shouldGiveNoAddressForAClaimantWithoutOne() {
        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, claim, claimant, true, false);

        assertThat(addressee.address()).isNull();
        verifyNoInteractions(addressMapper);
    }

    @Test
    void shouldAddressThePartyWhenTheClaimHasNoPartiesOrRepresentativesRecorded() {
        PartyEntity unlinked = PartyEntity.builder().id(UUID.randomUUID()).firstName("Ann").lastName("Tenant")
            .claimPartyOrganisationList(null).build();
        ClaimEntity noParties = ClaimEntity.builder().claimParties(null).build();
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(unlinked, propertyAddress))
            .thenReturn(defendantAddress);

        HmcHearingNoticeAddressee addressee = underTest.resolveAddressee(pcsCase, noParties, unlinked, false, false);

        assertThat(addressee).isEqualTo(
            new HmcHearingNoticeAddressee("Ann Tenant", null, defendantAddress, "Ann Tenant", null));
    }

    @Test
    void shouldIgnoreALitigationFriendNotActingForAnyone() {
        claimParties.add(ClaimPartyEntity.builder().party(party("Lisa", "Friend")).role(PartyRole.LITIGATION_FRIEND)
            .rank(1).build());
        when(defenceCorrespondenceAddressResolver.resolveCorrespondenceAddress(defendant, propertyAddress))
            .thenReturn(defendantAddress);

        assertThat(underTest.resolveAddressee(pcsCase, claim, defendant, false, false).litigationFriendName())
            .isNull();
    }

    private static PartyEntity party(String firstName, String lastName) {
        return PartyEntity.builder().id(UUID.randomUUID()).firstName(firstName).lastName(lastName)
            .claimPartyOrganisationList(new ArrayList<>()).defendantFlags(new ArrayList<>()).build();
    }
}
