package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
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
              "tenancyLicenceDetails": {
                "PrivateLandlordTypeOfTenancyLicence": "REGULATED_TENANCY",
                "DetailsOfOtherTypeOfTenancyLicence": "Details",
                "TenancyLicenceDate": "2023-04-01",
                "HasCopyOfTenancyLicence": "NO",
                "ReasonsForNoTenancyLicenceDocuments": "Lost it"
              },
              "grounds": {
                "hasRentArrearsGrounds": "YES",
                "rentArrearsGrounds": ["GROUND_8", "GROUND_10"],
                "otherGrounds": ["OTHER"],
                "regulatedGrounds": ["REGULATED_GROUND_1", "REGULATED_GROUND_10A"],
                "regulatedGroundReasons": [
                  {"id": "1", "value": {"ground": "REGULATED_GROUND_10A", "reason": "No right to rent"}}
                ],
                "excludedGrounds": ["RENT_ARREARS", "OTHER"],
                "otherTenancyGrounds": ["ANTI_SOCIAL"],
                "otherTenancyGroundReasons": [
                  {"id": "1", "value": {"ground": "ANTI_SOCIAL", "reason": "Noise"}}
                ]
              }
            }}
            """;

        CitizenPossessionClaim claim = objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();

        TenancyLicenceDetails tenancy = claim.getTenancyLicenceDetails();
        assertThat(tenancy.getPrivateLandlordTypeOfTenancyLicence())
            .isEqualTo(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);
        assertThat(tenancy.getTenancyLicenceDate()).isEqualTo(LocalDate.of(2023, 4, 1));
        assertThat(tenancy.getHasCopyOfTenancyLicence()).isEqualTo(VerticalYesNo.NO);
        assertThat(tenancy.getReasonsForNoTenancyLicenceDocuments()).isEqualTo("Lost it");
        assertThat(claim.getGrounds().getRentArrearsGrounds())
            .containsExactlyInAnyOrder(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10);
        assertThat(claim.getGrounds().getRegulatedGrounds()).containsExactlyInAnyOrder(
            PrivateLandlordRegulatedGround.REGULATED_GROUND_1, PrivateLandlordRegulatedGround.REGULATED_GROUND_10A);
        assertThat(claim.getGrounds().getRegulatedGroundReasons().getFirst().getValue().getGround())
            .isEqualTo(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A);
        assertThat(claim.getGrounds().getExcludedGrounds()).containsExactlyInAnyOrder(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.OTHER);
        assertThat(claim.getGrounds().getOtherTenancyGroundReasons().getFirst().getValue().getReason())
            .isEqualTo("Noise");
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
            .grounds(CitizenClaimGrounds.builder()
                         .hasRentArrearsGrounds(VerticalYesNo.YES)
                         .rentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8))
                         .groundReasons(List.of(ListValue.<CitizenClaimGroundReason>builder().id("1").value(
                             CitizenClaimGroundReason.builder()
                                 .ground(PrivateLandlordAssuredGround.GROUND_8).reason("Owed rent").build())
                             .build()))
                         .regulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_20))
                         .build())
            .build();
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        JsonNode json = objectMapper.readTree(stored).get("citizenPossessionClaim");

        assertThat(json.at("/tenancyLicenceDetails/PrivateLandlordTypeOfTenancyLicence").asText())
            .isEqualTo("ASSURED_TENANCY");
        assertThat(json.at("/tenancyLicenceDetails/TenancyLicenceDate").asText()).isEqualTo("2023-04-01");
        assertThat(json.at("/grounds/regulatedGrounds/0").asText()).isEqualTo("REGULATED_GROUND_20");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

}
