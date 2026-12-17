package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.PostcodeValidator;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PartyServiceAdditionalClaimantsTest {

    private static final AddressUK FIRM_ADDRESS = address("1 Firm Street");

    @Mock
    private PartyRepository partyRepository;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private PostcodeValidator postcodeValidator;

    private PartyService underTest;

    @BeforeEach
    void setUp() {
        when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(
            OrganisationDetailsResponse.builder()
                .organisationIdentifier("ORG1")
                .organisationProfileIds(List.of("SOLICITOR_PROFILE"))
                .name("Firm LLP")
                .build());
        when(addressMapper.toAddressEntityAndNormalise(any())).thenAnswer(invocation -> {
            AddressUK address = invocation.getArgument(0);
            return AddressEntity.builder().addressLine1(address.getAddressLine1()).build();
        });
        lenient().when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(partyRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        underTest = new PartyService(partyRepository, addressMapper, organisationService, featureToggleService,
                                     postcodeValidator);
    }

    @Test
    void shouldAddEachOtherClaimantAfterTheClientWithTheirRegisteredAddressAndTheFirmsServiceAddress() {
        PCSCase pcsCase = clientClaim(YesOrNo.YES, VerticalYesNo.YES,
                                      additional(AdditionalClaimantType.INDIVIDUAL, "Pat", "Jones", null,
                                                 "3 Co-owner Road"),
                                      additional(AdditionalClaimantType.ORGANISATION, null, null,
                                                 " Acme Lettings Ltd ", "4 Company Road"));
        ClaimEntity claim = new ClaimEntity();
        PcsCaseEntity caseEntity = new PcsCaseEntity();

        underTest.createAllParties(pcsCase, caseEntity, claim);

        List<PartyEntity> claimants = claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .toList();
        assertThat(claimants).hasSize(3);
        assertThat(claimants.get(0).getFirstName()).isEqualTo("Jo");
        PartyEntity individual = claimants.get(1);
        assertThat(individual.getFirstName()).isEqualTo("Pat");
        assertThat(individual.getLastName()).isEqualTo("Jones");
        assertThat(individual.getOrgName()).isNull();
        assertThat(individual.getRegisteredAddress().getAddressLine1()).isEqualTo("3 Co-owner Road");
        assertThat(individual.getAddress().getAddressLine1()).isEqualTo("1 Firm Street");
        assertThat(individual.getAddress()).isNotSameAs(claimants.get(0).getAddress());
        assertThat(individual.getEmailAddress()).isNull();
        assertThat(individual.getOrganisationId()).isEqualTo("ORG1");
        assertThat(individual.isClaimCreator()).isFalse();
        PartyEntity company = claimants.get(2);
        assertThat(company.getOrgName()).isEqualTo("Acme Lettings Ltd");
        assertThat(company.getFirstName()).isNull();
        assertThat(company.getRegisteredAddress().getAddressLine1()).isEqualTo("4 Company Road");
    }

    @Test
    void shouldAddNoOtherClaimantWhenTheAnswerIsNo() {
        PCSCase pcsCase = clientClaim(YesOrNo.YES, VerticalYesNo.NO,
                                      additional(AdditionalClaimantType.INDIVIDUAL, "Pat", "Jones", null, "3 Road"));
        ClaimEntity claim = new ClaimEntity();

        underTest.createAllParties(pcsCase, new PcsCaseEntity(), claim);

        assertThat(claim.getClaimParties()).filteredOn(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .hasSize(1);
    }

    @Test
    void shouldAddNoOtherClaimantForASocialLandlord() {
        PCSCase pcsCase = clientClaim(YesOrNo.NO, VerticalYesNo.YES,
                                      additional(AdditionalClaimantType.INDIVIDUAL, "Pat", "Jones", null, "3 Road"));
        ClaimEntity claim = new ClaimEntity();

        underTest.createAllParties(pcsCase, new PcsCaseEntity(), claim);

        assertThat(claim.getClaimParties()).filteredOn(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .hasSize(1);
    }

    @SafeVarargs
    private static PCSCase clientClaim(YesOrNo privateLandlord, VerticalYesNo hasAdditionalClaimants,
                                       ListValue<AdditionalClaimantDetails>... additionalClaimants) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(privateLandlord)
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                                            .organisationAddress(FIRM_ADDRESS)
                                            .claimantContactEmail("firm@test.com")
                                            .claimantProvidePhoneNumber(VerticalYesNo.NO)
                                            .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder()
                                       .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                                       .firstName("Jo")
                                       .lastName("Smith")
                                       .registeredAddress(address("2 Client Street"))
                                       .build())
                                      .hasAdditionalClaimants(hasAdditionalClaimants)
                                      .additionalClaimants(List.of(additionalClaimants))
                                      .build())
            .defendant1(DefendantDetails.builder().nameKnown(VerticalYesNo.NO).build())
            .build();
    }

    private static ListValue<AdditionalClaimantDetails> additional(AdditionalClaimantType type, String firstName,
                                                                  String lastName, String organisationName,
                                                                  String addressLine1) {
        return ListValue.<AdditionalClaimantDetails>builder()
            .value(AdditionalClaimantDetails.builder()
                       .claimantType(type)
                       .firstName(firstName)
                       .lastName(lastName)
                       .organisationName(organisationName)
                       .address(address(addressLine1))
                       .build())
            .build();
    }

    private static AddressUK address(String line1) {
        return AddressUK.builder().addressLine1(line1).postTown("London").postCode("SW1A 1AA").build();
    }

}
