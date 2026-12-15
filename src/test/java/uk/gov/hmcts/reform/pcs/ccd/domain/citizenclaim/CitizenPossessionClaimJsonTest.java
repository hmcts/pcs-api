package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Flags;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimJsonTest {

    private final ObjectMapper objectMapper = CitizenPossessionClaimFixtures.draftObjectMapper();

    @Test
    void shouldReadTheFrontendShapedClaim() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        assertThat(claim.getEligibility().getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getClaimant().getContactByPhone()).isEqualTo(VerticalYesNo.YES);
        assertThat(claim.getDefendants()).hasSize(2);
        assertThat(claim.getGrounds().getRentArrearsGrounds())
            .containsExactlyInAnyOrder(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10);
        assertThat(claim.getNotice().getNoticeMethods())
            .containsExactlyInAnyOrder(CitizenClaimNoticeMethod.FIRST_CLASS_POST, CitizenClaimNoticeMethod.EMAIL);

        CitizenClaimRentArrears rentArrears = claim.getRentArrears();
        assertThat(rentArrears.getRentAmount()).isEqualByComparingTo(new BigDecimal("1250.00"));
        assertThat(rentArrears.getRentFrequency()).isEqualTo(RentPaymentFrequency.MONTHLY);
        assertThat(rentArrears.getRentDueDay()).isEqualTo(1);
        assertThat(rentArrears.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE);
        assertThat(rentArrears.getRentHistoryTable()).hasSize(3);
        CitizenClaimRentPeriodEntry september = rentArrears.getRentHistoryTable().getFirst().getValue();
        assertThat(september.getPeriodStart()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(september.getAmountDue()).isEqualByComparingTo(new BigDecimal("1250.00"));
        assertThat(september.getDatePaid()).isEqualTo(LocalDate.of(2026, 9, 5));
        assertThat(rentArrears.getRentHistoryTable().get(1).getValue().getAmountDue()).isNull();
        assertThat(rentArrears.getRentStatementDocuments()).isNull();
    }

    @Test
    void shouldWriteMoneyAsPenceAndEnumsByName() throws Exception {
        PCSCase pcsCase = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaimFixtures.completeClaim())
            .build();

        JsonNode json = objectMapper.valueToTree(pcsCase).get("citizenPossessionClaim");

        assertThat(json.at("/rentArrears/currentArrears").asText()).isEqualTo("500000");
        assertThat(json.at("/rentArrears/rentHistoryTable/0/value/amountDue").asText()).isEqualTo("125000");
        assertThat(json.at("/tenancyLicenceDetails/PrivateLandlordTypeOfTenancyLicence").asText())
            .isEqualTo("ASSURED_TENANCY");
        assertThat(json.at("/tenancyLicenceDetails/TenancyLicenceDate").asText()).isEqualTo("2023-04-01");
        assertThat(json.at("/submission/statementOfTruthAgreed").asText()).isEqualTo("YES");
    }

    @Test
    void shouldRoundTripThroughTheDraftStore() throws Exception {
        PCSCase pcsCase = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaimFixtures.completeClaim())
            .build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        PCSCase restored = objectMapper.readValue(stored, PCSCase.class);

        assertThat(restored.getCitizenPossessionClaim()).isEqualTo(pcsCase.getCitizenPossessionClaim());
    }

    @Test
    void shouldRoundTripAdditionalClaimantsExcludedGroundsAndSupportThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setHasAdditionalClaimants(VerticalYesNo.YES);
        claim.setAdditionalClaimants(List.of(ListValue.<AdditionalClaimantDetails>builder()
            .id("1")
            .value(AdditionalClaimantDetails.builder()
                       .claimantType(AdditionalClaimantType.INDIVIDUAL)
                       .firstName("Sam").lastName("Sharer")
                       .contactByPhone(VerticalYesNo.NO).contactByText(VerticalYesNo.NO)
                       .build())
            .build()));
        claim.getGrounds().setHasExcludedGrounds(VerticalYesNo.YES);
        claim.getGrounds().setExcludedGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        claim.getGrounds().setExcludedReason("Noise");
        claim.getOtherInformation().setEqualityQuestionsChoice(CitizenClaimEqualityChoice.CONTINUE);
        claim.getOtherInformation().setPcqId("pcq-1");
        claim.getOtherInformation().setSupportFlags(Flags.builder().partyName("Jane Landlord")
            .roleOnCase("Claimant").details(List.of()).build());
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        PCSCase restored = objectMapper.readValue(objectMapper.writeValueAsString(pcsCase), PCSCase.class);

        assertThat(restored.getCitizenPossessionClaim()).isEqualTo(claim);
        JsonNode json = objectMapper.valueToTree(pcsCase).get("citizenPossessionClaim");
        assertThat(json.at("/additionalClaimants/0/value/claimantType").asText())
            .isEqualTo("INDIVIDUAL");
        assertThat(json.at("/grounds/excludedGrounds/0").asText()).isEqualTo("ANTI_SOCIAL");
        assertThat(json.at("/otherInformation/equalityQuestionsChoice").asText()).isEqualTo("CONTINUE");
    }

    @Test
    void shouldRoundTripDefendantsConfirmedThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setDefendantsConfirmed(VerticalYesNo.YES);
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        PCSCase restored = objectMapper.readValue(stored, PCSCase.class);

        assertThat(objectMapper.readTree(stored).at("/citizenPossessionClaim/defendantsConfirmed").asText())
            .isEqualTo("YES");
        assertThat(restored.getCitizenPossessionClaim().getDefendantsConfirmed()).isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldRoundTripAdditionalClaimantsConfirmedThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setAdditionalClaimantsConfirmed(VerticalYesNo.YES);
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        PCSCase restored = objectMapper.readValue(stored, PCSCase.class);

        assertThat(objectMapper.readTree(stored).at("/citizenPossessionClaim/additionalClaimantsConfirmed").asText())
            .isEqualTo("YES");
        assertThat(restored.getCitizenPossessionClaim().getAdditionalClaimantsConfirmed())
            .isEqualTo(VerticalYesNo.YES);
    }

    @Test
    void shouldRoundTripConfirmedSectionsAsTheFrontendStepNames() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setConfirmedSections(Set.of(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY));
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);
        PCSCase restored = objectMapper.readValue(stored, PCSCase.class);

        assertThat(objectMapper.readTree(stored).at("/citizenPossessionClaim/confirmedSections"))
            .extracting(JsonNode::asText)
            .containsExactlyInAnyOrder("claimant-cya", "tenancy-cya");
        assertThat(restored.getCitizenPossessionClaim().getConfirmedSections())
            .containsExactlyInAnyOrder(CitizenClaimSection.CLAIMANT, CitizenClaimSection.TENANCY);
    }

    @Test
    void shouldStoreAnEmptiedConfirmedSectionsAsAnEmptyArray() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder().confirmedSections(Set.of()).build();
        PCSCase pcsCase = PCSCase.builder().citizenPossessionClaim(claim).build();

        String stored = objectMapper.writeValueAsString(pcsCase);

        assertThat(objectMapper.readTree(stored).at("/citizenPossessionClaim/confirmedSections").isArray()).isTrue();
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim().getConfirmedSections())
            .isEmpty();
    }

}
