package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimTenancyAndGroundsJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();

    @Test
    void shouldReadTheFrontendShapedTenancyAndGrounds() throws Exception {
        String json = """
            {"citizenPossessionClaim": {
              "tenancy_PrivateLandlordTypeOfTenancyLicence": "REGULATED_TENANCY",
              "tenancy_DetailsOfOtherTypeOfTenancyLicence": "Details",
              "tenancy_TenancyLicenceDate": "2023-04-01",
              "tenancy_HasCopyOfTenancyLicence": "NO",
              "tenancy_ReasonsForNoTenancyLicenceDocuments": "Lost it",
              "claimDueToRentArrears": "YES",
              "rentArrears_RentArrearsGrounds": ["SERIOUS_RENT_ARREARS_GROUND8", "RENT_ARREARS_GROUND10"],
              "plGrounds_RegulatedDiscretionaryGrounds": ["REGULATED_GROUND_1", "REGULATED_GROUND_10A"],
              "plRegulatedReasons_Ground10A": "No right to rent",
              "introGrounds_IntroductoryDemotedOrOtherGrounds": ["RENT_ARREARS", "OTHER"],
              "introGrounds_OtherGroundDescription": "Lodger",
              "antiSocialBehaviourGround": "Noise",
              "possessionGroundsWales_MandatoryGrounds": ["LANDLORD_BREAK_CLAUSE_S199"],
              "walesLandlordBreakClauseS199Reason": "Break clause used"
            }}
            """;

        CitizenPossessionClaim claim = objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();

        TenancyLicenceDetails tenancy = claim.getTenancyLicenceDetails();
        assertThat(tenancy.getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
        assertThat(tenancy.getTenancyLicenceDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(tenancy.getHasCopyOfTenancyLicence()).isEqualTo(VerticalYesNo.NO);
        assertThat(tenancy.getReasonsForNoTenancyLicenceDocuments()).isEqualTo("Lost it");
        assertThat(claim.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claim.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).containsExactlyInAnyOrder(
            AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8, AssuredRentArrearsGround.RENT_ARREARS_GROUND10);
        assertThat(claim.getGroundsForPossession().getRegulatedDiscretionaryGrounds()).containsExactlyInAnyOrder(
            PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1,
            PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_10A);
        assertThat(claim.getRegulatedGroundReasons().reasonFor(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A))
            .isEqualTo("No right to rent");
        assertThat(claim.getIntroductoryDemotedOrOtherGroundsForPossession().getIntroductoryDemotedOrOtherGrounds())
            .containsExactlyInAnyOrder(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                       IntroductoryDemotedOrOtherGrounds.OTHER);
        assertThat(claim.getIntroductoryDemotedOrOtherGroundsForPossession().getOtherGroundDescription())
            .isEqualTo("Lodger");
        assertThat(claim.getIntroductoryDemotedOtherGroundReason().getAntiSocialBehaviourGround()).isEqualTo("Noise");
        assertThat(claim.getGroundsForPossessionWales().getMandatoryGrounds())
            .containsExactly(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199);
        assertThat(claim.getGroundsReasonsWales().getLandlordBreakClauseS199Reason()).isEqualTo("Break clause used");
        assertThat(claim.getSecureContractGroundsForPossessionWales()).isNull();
        assertThat(claim.getAssuredGroundReasons()).isNull();
    }

    @Test
    void shouldRoundTripTenancyAndGroundsThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                         .privateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                         .tenancyLicenceDate(LocalDate.of(2023, 4, 1))
                         .hasCopyOfTenancyLicence(VerticalYesNo.YES)
                         .tenancyLicenceDocuments(List.of(ListValue.<Document>builder().id("1").value(
                             Document.builder().url("http://dm-store/documents/a.pdf")
                                 .binaryUrl("http://dm-store/documents/a.pdf/binary")
                                 .filename("a.pdf").build()).build()))
                         .build())
            .claimDueToRentArrears(YesOrNo.YES)
            .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                         .rentArrearsGrounds(Set.of(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8))
                         .build())
            .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                         .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A))
                         .build())
            .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder().ground1A("Selling").build())
            .build();
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        JsonNode json = objectMapper.readTree(stored).get("citizenPossessionClaim");

        assertThat(json.at("/tenancy_PrivateLandlordTypeOfTenancyLicence").asText())
            .isEqualTo("ASSURED_TENANCY");
        assertThat(json.at("/tenancy_TenancyLicenceDate").asText()).isEqualTo("2023-04-01");
        assertThat(json.at("/claimDueToRentArrears").asText()).isEqualTo("YES");
        assertThat(json.at("/rentArrears_RentArrearsGrounds/0").asText()).isEqualTo("SERIOUS_RENT_ARREARS_GROUND8");
        assertThat(json.at("/plGrounds_AdditionalMandatoryGrounds/0").asText()).isEqualTo("GROUND_1A");
        assertThat(json.at("/plAssuredReasons_Ground1A").asText()).isEqualTo("Selling");
        assertThat(json.has("grounds")).isFalse();
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

}
