package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormAdditionalClaimantRow;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormGround;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;

class ClaimFormPayloadBuilderPrivateLandlordTest {

    private static final Clock UK_CLOCK =
        Clock.fixed(Instant.parse("2026-12-09T08:00:00Z"), ZoneId.of("Europe/London"));

    private ClaimFormPayloadBuilder builder;

    @BeforeEach
    void setUp() {
        builder = new ClaimFormPayloadBuilder(new CaseReferenceFormatter(),
                                              new ClaimFormPartyMapper(new CaseNameFormatter()), UK_CLOCK,
                                              mock(FeatureToggleService.class));
    }

    @Test
    void shouldGiveTheClientsRegisteredAddressAndEachOtherClaimant() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        PartyEntity client = party("Jo", "Smith", null, address("1 Firm Street"));
        client.setRegisteredAddress(address("2 Client Street"));
        PartyEntity coOwner = party("Pat", "Jones", null, address("1 Firm Street"));
        coOwner.setRegisteredAddress(address("3 Co-owner Road"));
        PartyEntity company = party(null, null, "Acme Lettings Ltd", address("1 Firm Street"));
        attach(pcsCase, client, PartyRole.CLAIMANT, 1);
        attach(pcsCase, coOwner, PartyRole.CLAIMANT, 2);
        attach(pcsCase, company, PartyRole.CLAIMANT, 3);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.getClaimantDisplayName()).isEqualTo("Jo Smith");
        assertThat(payload.getClaimant().getAddress().getAddressLine1()).isEqualTo("1 Firm Street");
        assertThat(payload.isShowClaimantRegisteredAddress()).isTrue();
        assertThat(payload.getClaimantRegisteredAddress().getAddressLine1()).isEqualTo("2 Client Street");
        assertThat(payload.isShowAdditionalClaimants()).isTrue();
        assertThat(payload.getAdditionalClaimants())
            .extracting(ClaimFormAdditionalClaimantRow::getClaimantNumber, ClaimFormAdditionalClaimantRow::getHeading,
                        ClaimFormAdditionalClaimantRow::getDisplayName, ClaimFormAdditionalClaimantRow::getAddressLine1)
            .containsExactly(
                tuple(1, "Additional claimant 1 details", "Pat Jones",
                                                    "3 Co-owner Road"),
                tuple(2, "Additional claimant 2 details", "Acme Lettings Ltd",
                                                    "1 Firm Street"));
    }

    @Test
    void shouldShowNoRegisteredAddressOrOtherClaimantsForASingleFirmClaimant() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        attach(pcsCase, party(null, null, "Housing Association", address("1 Firm Street")), PartyRole.CLAIMANT, 1);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isShowClaimantRegisteredAddress()).isFalse();
        assertThat(payload.isShowAdditionalClaimants()).isFalse();
        assertThat(payload.getAdditionalClaimants()).isEmpty();
    }

    @Test
    void shouldFlagAnExcludedTenancyAndKeepTheIntroDemotedOtherRows() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        pcsCase.setTenancyLicence(TenancyLicenceEntity.builder().type(CombinedLicenceType.EXCLUDED_TENANCY).build());

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isExcludedTenancy()).isTrue();
        assertThat(payload.isRegulatedTenancy()).isFalse();
        assertThat(payload.getTenancyTypeLabel()).isEqualTo("Excluded tenancy or licence");
        assertThat(payload.isIntroDemotedOtherTenancy()).isTrue();
        assertThat(payload.isShowGroundsYesNoQuestion()).isTrue();
        assertThat(payload.getHasGroundsYesNo()).isEqualTo("No");
        assertThat(payload.isPrivateLandlordClaim()).isTrue();
    }

    @Test
    void shouldFlagARegulatedTenancyWithoutTheIntroDemotedOtherRowsOrTheGroundsQuestion() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        pcsCase.setTenancyLicence(TenancyLicenceEntity.builder().type(CombinedLicenceType.REGULATED_TENANCY).build());
        addGround(pcsCase, ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY, "REGULATED_GROUND_2",
                  "Reason", false);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isRegulatedTenancy()).isTrue();
        assertThat(payload.isExcludedTenancy()).isFalse();
        assertThat(payload.getTenancyTypeLabel()).isEqualTo("Regulated tenancy");
        assertThat(payload.isIntroDemotedOtherTenancy()).isFalse();
        assertThat(payload.isShowGroundsYesNoQuestion()).isFalse();
        assertThat(payload.getHasGroundsYesNo()).isNull();
        assertThat(payload.isShowRegulatedGrounds()).isTrue();
        assertThat(payload.isPrivateLandlordClaim()).isTrue();
    }

    @Test
    void shouldFlagThePrivateLandlordAssuredGrounds() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        addGround(pcsCase, ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_1A", "Selling", false);
        addGround(pcsCase, ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_8", null, true);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isShowPrivateLandlordAssuredGrounds()).isTrue();
        assertThat(payload.isShowRegulatedGrounds()).isFalse();
        assertThat(payload.isShowRegulatedOwedRent()).isFalse();
        assertThat(payload.getGrounds()).extracting(ClaimFormGround::getNameAndNumber)
            .contains("Sale of dwelling house (Ground 1A)", "Rent arrears (Ground 8)");
    }

    @ParameterizedTest
    @CsvSource({"true, Yes", "false, No"})
    void shouldGiveTheOwedRentAnswerOfARegulatedTenancysGround1(boolean owedRent, String expected) {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.ENGLAND);
        addGround(pcsCase, ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY, "REGULATED_GROUND_1",
                  "Unpaid", owedRent);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isShowRegulatedGrounds()).isTrue();
        assertThat(payload.isShowRegulatedOwedRent()).isTrue();
        assertThat(payload.getRegulatedOwedRentYesNo()).isEqualTo(expected);
    }

    @Test
    void shouldDescribeAPrivateLandlordsOthersGroundOnAWalesClaim() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.WALES);
        ClaimGroundEntity others = addGround(pcsCase, ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER",
                                             null, false);
        others.setDescription("Company let");

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isShowDescriptionOfGrounds()).isTrue();
        assertThat(payload.getOtherGroundsDescription()).isEqualTo("Company let");
    }

    @Test
    void shouldNotDescribeAnOthersGroundOnASocialLandlordsWalesClaim() {
        PcsCaseEntity pcsCase = legalRepCase(LegislativeCountry.WALES);
        pcsCase.getClaims().getFirst().setClaimantType(ClaimantType.COMMUNITY_LANDLORD);
        addGround(pcsCase, ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY, "RENT_ARREARS_S157", null, true);

        ClaimFormPayload payload = builder.build(pcsCase);

        assertThat(payload.isShowDescriptionOfGrounds()).isFalse();
        assertThat(payload.isPrivateLandlordClaim()).isFalse();
    }

    private static PcsCaseEntity legalRepCase(LegislativeCountry country) {
        PcsCaseEntity pcs = new PcsCaseEntity();
        pcs.setCaseReference(1234567812345678L);
        pcs.setLegislativeCountry(country);
        pcs.setPropertyAddress(address("1 Property Lane"));
        pcs.setParties(new HashSet<>());
        pcs.addParty(PartyEntity.builder().idamId("solicitor").organisationId("ORG1").claimCreator(true)
                         .claimParties(new HashSet<>()).build());
        ClaimEntity claim = ClaimEntity.builder()
            .pcsCase(pcs)
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .claimGrounds(new HashSet<>())
            .claimParties(new ArrayList<>())
            .build();
        pcs.setClaims(new ArrayList<>(List.of(claim)));
        return pcs;
    }

    private static ClaimGroundEntity addGround(PcsCaseEntity pcsCase, ClaimGroundCategory category, String code,
                                               String reason, boolean rentArrears) {
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        ClaimGroundEntity ground = ClaimGroundEntity.builder()
            .category(category).code(code).reason(reason).isRentArrears(rentArrears).claim(claim).build();
        claim.getClaimGrounds().add(ground);
        return ground;
    }

    private static PartyEntity party(String first, String last, String orgName, AddressEntity address) {
        return PartyEntity.builder()
            .firstName(first)
            .lastName(last)
            .orgName(orgName)
            .nameKnown(VerticalYesNo.YES)
            .address(address)
            .claimParties(new HashSet<>())
            .build();
    }

    private static AddressEntity address(String line1) {
        return AddressEntity.builder().addressLine1(line1).postcode("AA1 1AA").build();
    }

    private static void attach(PcsCaseEntity pcsCase, PartyEntity party, PartyRole role, int rank) {
        party.setPcsCase(pcsCase);
        pcsCase.getParties().add(party);
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        claim.getClaimParties().add(ClaimPartyEntity.builder().claim(claim).party(party).role(role).rank(rank)
                                        .build());
    }

}
