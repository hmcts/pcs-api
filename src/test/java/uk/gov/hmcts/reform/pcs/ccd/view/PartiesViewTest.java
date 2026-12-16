package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.LegalRepresentative;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyId;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartiesViewTest {

    @Mock
    private SecurityContextService securityContextService;
    @Mock
    private ModelMapper modelMapper;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private ClaimEntity claimEntity;
    @Mock
    private UserInfo userInfo;
    @Mock
    private ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;

    private PCSCase pcsCase;
    private PartiesView underTest;

    @BeforeEach
    void setUp() {
        underTest = new PartiesView(securityContextService, modelMapper, claimPartyContactDetailsRepository);
        pcsCase = PCSCase.builder().build();
        lenient().when(pcsCaseEntity.getClaims()).thenReturn(List.of(claimEntity));
    }

    @Test
    void shouldNotSetPartyFieldsWhenNoClaimsExist() {
        when(pcsCaseEntity.getClaims()).thenReturn(List.of());

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllClaimants()).isNull();
        assertThat(pcsCase.getAllDefendants()).isNull();
        assertThat(pcsCase.getAllUnderlesseeOrMortgagees()).isNull();
        assertThat(pcsCase.getAllLitigationFriends()).isNull();
    }

    @Test
    void shouldMapPartyForCitizenOwnParty()  {
        String currentUserId = UUID.randomUUID().toString();
        stubCitizenUser(currentUserId);

        PartyEntity currentUserParty = buildParty(currentUserId, "Jane", "Doe", "Org A",
                                                  "jane@example.com", "07700000001");
        ClaimPartyEntity claimParty = buildClaimPartyEntity(currentUserParty, PartyRole.CLAIMANT);
        when(claimEntity.getClaimParties()).thenReturn(List.of(claimParty));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        List<ListValue<Party>> claimants = pcsCase.getAllClaimants();
        assertThat(claimants).hasSize(1);
        Party party = claimants.getFirst().getValue();
        assertThat(party.getId()).isEqualTo(currentUserParty.getId().toString());
        assertThat(party.getFirstName()).isEqualTo("Jane");
        assertThat(party.getLastName()).isEqualTo("Doe");
        assertThat(party.getOrgName()).isEqualTo("Org A");
        assertThat(party.getEmailAddress()).isEqualTo("jane@example.com");
        assertThat(party.getPhoneNumber()).isEqualTo("07700000001");
    }

    @Test
    void shouldMapPartialPartyOfOtherCitizenUsers() {
        String currentUserId = UUID.randomUUID().toString();
        stubCitizenUser(currentUserId);

        PartyEntity otherParty = buildParty(UUID.randomUUID().toString(), "John", "Smith", "Org B",
                                            "john@example.com", "07700000002");
        otherParty.setDateOfBirth(LocalDate.of(1985, 7, 20));
        AddressEntity addressEntity = AddressEntity.builder().addressLine1("1 Other Street").build();
        otherParty.setAddress(addressEntity);
        otherParty.setAddressKnown(VerticalYesNo.YES);
        when(modelMapper.map(addressEntity, AddressUK.class)).thenReturn(
            AddressUK.builder().addressLine1("1 Other Street").build()
        );

        ClaimPartyEntity claimParty = buildClaimPartyEntity(otherParty, PartyRole.DEFENDANT);
        when(claimEntity.getClaimParties()).thenReturn(List.of(claimParty));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        List<ListValue<Party>> defendants = pcsCase.getAllDefendants();
        assertThat(defendants).hasSize(1);
        Party party = defendants.getFirst().getValue();
        assertThat(party.getFirstName()).isEqualTo("John");
        assertThat(party.getLastName()).isEqualTo("Smith");
        assertThat(party.getOrgName()).isEqualTo("Org B");
        assertThat(party.getEmailAddress()).isNull();
        assertThat(party.getPhoneNumber()).isNull();
        assertThat(party.getLegalRepresentative()).isNull();
        assertThat(party.getDateOfBirth()).isEqualTo(LocalDate.of(1985, 7, 20));
        assertThat(party.getAddress()).isNotNull();
        assertThat(party.getAddress().getAddressLine1()).isEqualTo("1 Other Street");
    }

    @Test
    void shouldMapAClaimantsRegisteredAddress() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));
        PartyEntity claimant = buildParty(null, "Jo", "Smith", null, null, null);
        AddressEntity registered = AddressEntity.builder().addressLine1("2 Client Street").build();
        claimant.setRegisteredAddress(registered);
        AddressUK mapped = AddressUK.builder().addressLine1("2 Client Street").build();
        when(modelMapper.map(registered, AddressUK.class)).thenReturn(mapped);
        when(claimEntity.getClaimParties()).thenReturn(List.of(buildClaimPartyEntity(claimant, PartyRole.CLAIMANT)));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllClaimants().getFirst().getValue().getRegisteredAddress()).isEqualTo(mapped);
    }

    @Test
    void shouldMapAllParties() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        PartyEntity claimant = buildParty(UUID.randomUUID().toString(), "Alice", "A", null, null, null);
        PartyEntity defendant1 = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        PartyEntity defendant2 = buildParty(UUID.randomUUID().toString(), "Carol", "C", null, null, null);
        PartyEntity underlessee1 = buildParty(UUID.randomUUID().toString(), "Dave", "D", null, null, null);
        PartyEntity underlessee2 = buildParty(UUID.randomUUID().toString(), "Eve", "E", null, null, null);
        PartyEntity litigationFriend = buildParty(UUID.randomUUID().toString(), "Frank", "F", null, null, null);

        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(claimant, PartyRole.CLAIMANT),
            buildClaimPartyEntity(defendant1, PartyRole.DEFENDANT),
            buildClaimPartyEntity(defendant2, PartyRole.DEFENDANT),
            buildClaimPartyEntity(underlessee1, PartyRole.UNDERLESSEE_OR_MORTGAGEE),
            buildClaimPartyEntity(underlessee2, PartyRole.UNDERLESSEE_OR_MORTGAGEE),
            buildClaimPartyEntity(litigationFriend, PartyRole.LITIGATION_FRIEND, null, claimant)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllClaimants()).hasSize(1);
        assertThat(pcsCase.getAllClaimants().getFirst().getId()).isEqualTo(claimant.getId().toString());
        assertThat(pcsCase.getAllClaimants().getFirst().getValue().getId()).isEqualTo(claimant.getId().toString());
        assertThat(pcsCase.getAllClaimants().getFirst().getValue().getFirstName()).isEqualTo("Alice");

        assertThat(pcsCase.getAllDefendants()).hasSize(2);
        assertThat(pcsCase.getAllDefendants())
            .extracting(lv -> lv.getValue().getFirstName())
            .containsExactly("Bob", "Carol");
        assertThat(pcsCase.getAllDefendants())
            .extracting(lv -> lv.getValue().getId())
            .containsExactly(defendant1.getId().toString(), defendant2.getId().toString());

        assertThat(pcsCase.getAllDefendants())
            .extracting(lv -> lv.getValue().getLegalRepresentative())
            .containsExactly(null, null);

        assertThat(pcsCase.getAllUnderlesseeOrMortgagees()).hasSize(2);
        assertThat(pcsCase.getAllUnderlesseeOrMortgagees())
            .extracting(lv -> lv.getValue().getFirstName())
            .containsExactly("Dave", "Eve");
        assertThat(pcsCase.getAllUnderlesseeOrMortgagees())
            .extracting(lv -> lv.getValue().getId())
            .containsExactly(underlessee1.getId().toString(), underlessee2.getId().toString());

        assertThat(pcsCase.getAllLitigationFriends()).hasSize(1);
        assertThat(pcsCase.getAllLitigationFriends().getFirst().getValue().getFirstName()).isEqualTo("Frank");
        assertThat(pcsCase.getAllLitigationFriends().getFirst().getValue().getId())
            .isEqualTo(litigationFriend.getId().toString());
        assertThat(pcsCase.getAllLitigationFriends().getFirst().getValue().getActingForPartyId())
            .isEqualTo(claimant.getId().toString());
    }

    @Test
    void shouldMapRankForAllPartyRoles() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        PartyEntity claimant = buildParty(UUID.randomUUID().toString(), "Alice", "A", null, null, null);
        PartyEntity defendant1 = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        PartyEntity defendant2 = buildParty(UUID.randomUUID().toString(), "Carol", "C", null, null, null);
        PartyEntity underlessee = buildParty(UUID.randomUUID().toString(), "Dave", "D", null, null, null);

        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(claimant, PartyRole.CLAIMANT, 1, null),
            buildClaimPartyEntity(defendant1, PartyRole.DEFENDANT, 1, null),
            buildClaimPartyEntity(defendant2, PartyRole.DEFENDANT, 2, null),
            buildClaimPartyEntity(underlessee, PartyRole.UNDERLESSEE_OR_MORTGAGEE, 1, null)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllClaimants())
            .extracting(lv -> lv.getValue().getRank())
            .containsExactly(1);

        assertThat(pcsCase.getAllDefendants())
            .extracting(lv -> lv.getValue().getRank())
            .containsExactly(1, 2);

        assertThat(pcsCase.getAllUnderlesseeOrMortgagees())
            .extracting(lv -> lv.getValue().getRank())
            .containsExactly(1);
    }

    @Test
    void shouldMapLegalRepresentativeIfPresent() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        AddressEntity addressEntity = AddressEntity.builder().build();
        ClaimPartyContactDetailsEntity contactDetailsForThisCase = ClaimPartyContactDetailsEntity.builder()
            .phoneNumber("phone")
            .emailAddress("email@test.com")
            .address(addressEntity)
            .pcsCase(PcsCaseEntity.builder().caseReference(1L).build())
            .build();
        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationId("ORG1")
                .organisationName("org name")
                .build();
        when(claimPartyContactDetailsRepository
            .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc("ORG1", 1L))
            .thenReturn(Optional.of(contactDetailsForThisCase));
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.YES)
                .build();
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setClaimPartyOrganisationList(List.of(claimPartyOrganisationEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        AddressUK address = AddressUK.builder().build();
        when(modelMapper.map(addressEntity, AddressUK.class)).thenReturn(address);

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative.getTelephoneNumber()).isEqualTo("phone");
        assertThat(legalRepresentative.getEmailAddress()).isEqualTo("email@test.com");
        assertThat(legalRepresentative.getOrganisationName()).isEqualTo("org name");
        assertThat(legalRepresentative.getAddress()).isEqualTo(address);
    }

    @Test
    void shouldMapLegalRepresentative_NotPresent() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative).isNull();

        verify(modelMapper, never()).map(any(), any());
    }

    @Test
    void shouldMapLegalRepresentative_NoContactDetailsForThisCase() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationId("ORG1")
                .organisationName("org name")
                .build();
        when(claimPartyContactDetailsRepository
            .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc("ORG1", 1L))
            .thenReturn(Optional.empty());
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.YES)
                .build();
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setClaimPartyOrganisationList(List.of(claimPartyOrganisationEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative.getTelephoneNumber()).isNull();
        assertThat(legalRepresentative.getEmailAddress()).isNull();
        assertThat(legalRepresentative.getOrganisationName()).isEqualTo("org name");
        assertThat(legalRepresentative.getAddress()).isNull();

        verify(modelMapper, never()).map(any(), any());

    }

    @Test
    void shouldNotLookUpContactDetailsWhenCaseReferenceIsMissing() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationId("ORG1")
                .organisationName("org name")
                .build();
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.YES)
                .build();
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setPcsCase(PcsCaseEntity.builder().build());
        defendant.setClaimPartyOrganisationList(List.of(claimPartyOrganisationEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative.getOrganisationName()).isEqualTo("org name");
        assertThat(legalRepresentative.getTelephoneNumber()).isNull();
        assertThat(legalRepresentative.getEmailAddress()).isNull();
        verify(claimPartyContactDetailsRepository, never())
            .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc(any(), anyLong());
    }

    @Test
    void shouldMapLegalRepresentative_WithNoContactDetails() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationName("org name")
                .build();
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.YES)
                .build();
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setClaimPartyOrganisationList(List.of(claimPartyOrganisationEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        verify(modelMapper, never()).map(any(), any());

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative.getTelephoneNumber()).isNull();
        assertThat(legalRepresentative.getEmailAddress()).isNull();
        assertThat(legalRepresentative.getOrganisationName()).isEqualTo("org name");
        assertThat(legalRepresentative.getAddress()).isNull();
    }

    @Test
    void shouldNotMapLegalRepresentativeIfNotActive() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationId("ORG1")
                .organisationName("org name")
            .build();
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.NO)
                .build();
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setClaimPartyOrganisationList(List.of(claimPartyOrganisationEntity));
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative).isNull();
        verify(claimPartyContactDetailsRepository, never())
            .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc(any(), anyLong());
    }

    @Test
    void shouldMapReassignedLegalRepresentative() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        OrganisationEntity organisationEntity =
            OrganisationEntity.builder()
                .organisationId("ORG1")
                .organisationName("org name")
                .build();
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity)
                .active(YesOrNo.NO)
                .build();

        AddressEntity addressEntity2 = AddressEntity.builder().build();
        OrganisationEntity organisationEntity2 =
            OrganisationEntity.builder()
                .organisationId("ORG2")
                .organisationName("org name2")
                .build();
        when(claimPartyContactDetailsRepository
            .findFirstByOrganisationOrganisationIdAndPcsCaseCaseReferenceOrderByIdDesc("ORG2", 1L))
            .thenReturn(Optional.of(ClaimPartyContactDetailsEntity.builder()
                                        .phoneNumber("phone2")
                                        .emailAddress("email2@test.com")
                                        .address(addressEntity2)
                                        .pcsCase(PcsCaseEntity.builder().caseReference(1L).build())
                                        .build()));
        ClaimPartyOrganisationEntity claimPartyOrganisationEntity2 =
            ClaimPartyOrganisationEntity.builder()
                .organisation(organisationEntity2)
                .active(YesOrNo.YES)
                .build();

        PartyEntity defendant = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        defendant.setClaimPartyOrganisationList(
            List.of(claimPartyOrganisationEntity, claimPartyOrganisationEntity2)
        );
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        AddressUK address = AddressUK.builder().build();
        when(modelMapper.map(addressEntity2, AddressUK.class)).thenReturn(address);

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(1);
        LegalRepresentative legalRepresentative = pcsCase.getAllDefendants().getFirst()
            .getValue().getLegalRepresentative();
        assertThat(legalRepresentative.getTelephoneNumber()).isEqualTo("phone2");
        assertThat(legalRepresentative.getOrganisationName()).isEqualTo("org name2");
        assertThat(legalRepresentative.getEmailAddress()).isEqualTo("email2@test.com");
        assertThat(legalRepresentative.getAddress()).isEqualTo(address);
    }

    @Test
    void shouldMapFullPartyDetailsWhenNonCitizenUser() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        PartyEntity claimant = buildParty(UUID.randomUUID().toString(),
                                         "Alice", "A", null, "alice@example.com", "07700000001");
        PartyEntity defendant = buildParty(UUID.randomUUID().toString(),
                                         "Bob", "B", null, "bob@example.com", "07700000002");

        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(claimant, PartyRole.CLAIMANT),
            buildClaimPartyEntity(defendant, PartyRole.DEFENDANT)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        Party claimantParty = pcsCase.getAllClaimants().getFirst().getValue();
        assertThat(claimantParty.getEmailAddress()).isEqualTo("alice@example.com");
        assertThat(claimantParty.getPhoneNumber()).isEqualTo("07700000001");

        Party defendantParty = pcsCase.getAllDefendants().getFirst().getValue();
        assertThat(defendantParty.getEmailAddress()).isEqualTo("bob@example.com");
        assertThat(defendantParty.getPhoneNumber()).isEqualTo("07700000002");
    }

    @Test
    void shouldMapOrganisationPolicyRoleForDefendants() {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of("caseworker-pcs"));

        PartyEntity claimant = buildParty(UUID.randomUUID().toString(), "Alice", "A", null, null, null);
        PartyEntity defendant1 = buildParty(UUID.randomUUID().toString(), "Bob", "B", null, null, null);
        PartyEntity defendant2 = buildParty(UUID.randomUUID().toString(), "Carol", "C", null, null, null);
        PartyEntity underlessee1 = buildParty(UUID.randomUUID().toString(), "Dave", "D", null, null, null);
        PartyEntity underlessee2 = buildParty(UUID.randomUUID().toString(), "Eve", "E", null, null, null);

        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(claimant, PartyRole.CLAIMANT),
            buildClaimPartyEntity(defendant1, PartyRole.DEFENDANT),
            buildClaimPartyEntity(defendant2, PartyRole.DEFENDANT),
            buildClaimPartyEntity(underlessee1, PartyRole.UNDERLESSEE_OR_MORTGAGEE),
            buildClaimPartyEntity(underlessee2, PartyRole.UNDERLESSEE_OR_MORTGAGEE)
        ));

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getAllDefendants()).hasSize(2);
        assertThat(pcsCase.getAllDefendants())
            .extracting(lv -> lv.getValue().getOrganisationPolicy().getOrgPolicyCaseAssignedRole())
            .containsExactly(UserRole.DEFENDANT_SOLICITOR, UserRole.DEFENDANT_SOLICITOR);

        assertThat(pcsCase.getAllClaimants())
            .extracting(lv -> lv.getValue().getOrganisationPolicy())
            .containsOnlyNulls();
    }

    @Test
    void shouldSetFormattedNamesOnCaseLoad() {
        // Given
        String currentUserId = UUID.randomUUID().toString();
        stubCitizenUser(currentUserId);

        PartyEntity knownDefendant = buildParty(UUID.randomUUID().toString(), "John", "Doe",
                                                null, null, null);
        PartyEntity unknownDefendant = buildParty(UUID.randomUUID().toString(), null, null,
                                                  null, null, null);
        when(claimEntity.getClaimParties()).thenReturn(List.of(
            buildClaimPartyEntity(knownDefendant, PartyRole.DEFENDANT),
            buildClaimPartyEntity(unknownDefendant, PartyRole.DEFENDANT)
        ));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getFormattedDefendantNames())
            .isEqualTo("<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">John Doe</div>");
        assertThat(pcsCase.getHasUnknownDefendants()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldSetFormattedDefendantNames_SingleDefendant() {
        // Given
        PCSCase caseData = createCaseWithDefendants(createDefendant("John", "Doe"));

        // When
        underTest.setFormattedDefendantNames(caseData);

        // Then
        assertThat(caseData.getFormattedDefendantNames())
            .isEqualTo("<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">John Doe</div>");
        assertThat(caseData.getHasUnknownDefendants()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldSetFormattedDefendantNames_SingleDefendantNameUnknown() {
        // Given
        PCSCase caseData = createCaseWithDefendants(createDefendant(null, null));

        // When
        underTest.setFormattedDefendantNames(caseData);

        // Then
        assertThat(caseData.getFormattedDefendantNames()).isEmpty();
        assertThat(caseData.getHasUnknownDefendants()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldSetFormattedDefendantNames_MultipleDefendant() {
        // Given
        PCSCase caseData = createCaseWithDefendants(
            createDefendant("John", "Doe"),
            createDefendant("Test", "Testing"),
            createDefendant("Third", "Def")
        );

        // When
        underTest.setFormattedDefendantNames(caseData);

        // Then
        assertThat(caseData.getFormattedDefendantNames())
            .isEqualTo("<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">John Doe</div>"
                           + "<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">Test Testing</div>"
                           + "<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">Third Def</div>");
    }

    @Test
    void shouldSetFormattedDefendantNames_MultipleDefendantNameUnknown() {
        // Given
        PCSCase caseData = createCaseWithDefendants(
            createDefendant("John", "Doe"),
            createDefendant(null, null),
            createDefendant("Third", "Def"),
            createDefendant(null, null)
        );

        // When
        underTest.setFormattedDefendantNames(caseData);

        // Then
        assertThat(caseData.getFormattedDefendantNames())
            .isEqualTo("<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">John Doe</div>"
                           + "<div class=\"govuk-!-margin-bottom-2 govuk-!-font-size-19\">Third Def</div>");
        assertThat(caseData.getHasUnknownDefendants()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldSetFormattedDefendantNames_NoDefendants() {
        // Given
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.setFormattedDefendantNames(caseData);

        // Then
        assertThat(caseData.getFormattedDefendantNames()).isNull();
    }

    private PCSCase createCaseWithDefendants(Party... defendants) {
        List<ListValue<Party>> defendantList = new ArrayList<>();

        for (Party defendant : defendants) {
            defendantList.add(ListValue.<Party>builder().value(defendant).build());
        }

        PCSCase caseData = PCSCase.builder().build();
        caseData.setAllDefendants(defendantList);
        return caseData;
    }

    private Party createDefendant(String firstName, String lastName) {
        return Party.builder()
            .firstName(firstName)
            .lastName(lastName)
            .build();
    }

    private void stubCitizenUser(String userId) {
        when(securityContextService.getCurrentUserDetails()).thenReturn(userInfo);
        when(userInfo.getRoles()).thenReturn(List.of(UserRole.CITIZEN.getRole()));
        when(securityContextService.getCurrentUserId()).thenReturn(userId);
    }

    private PartyEntity buildParty(String idamId, String firstName, String lastName,
                                   String orgName, String email, String phone) {
        return PartyEntity.builder()
            .id(UUID.randomUUID())
            .idamId(idamId)
            .firstName(firstName)
            .lastName(lastName)
            .orgName(orgName)
            .emailAddress(email)
            .phoneNumber(phone)
            .pcsCase(PcsCaseEntity.builder().caseReference(1L)
                         .build())
            .build();
    }

    private ClaimPartyEntity buildClaimPartyEntity(PartyEntity partyEntity, PartyRole role) {
        return buildClaimPartyEntity(partyEntity, role, null, null);
    }

    private ClaimPartyEntity buildClaimPartyEntity(PartyEntity partyEntity, PartyRole role, Integer rank,
                                                    PartyEntity actingForParty) {
        ClaimPartyId id = new ClaimPartyId();
        id.setPartyId(partyEntity.getId());
        return ClaimPartyEntity.builder()
            .id(id)
            .party(partyEntity)
            .role(role)
            .rank(rank)
            .actingForParty(actingForParty)
            .build();
    }
}
