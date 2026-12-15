package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseJsonMerger;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimCircumstancesJsonTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().draftCaseDataObjectMapper();
    private final ObjectMapper mainMapper = new JacksonConfiguration().getMapper();

    @Test
    void shouldReadTheFrontendShapedCircumstances() throws Exception {
        String json = """
            {"citizenPossessionClaim": {
              "defendantCircumstances": {"defendantCircumstancesInfo": "The tenant has lost their job"},
              "claimantCircumstances": {"claimantCircumstancesDetails": "I rely on the rent to pay my mortgage"},
              "confirmedSections": ["situation-cya"]
            }}
            """;

        CitizenPossessionClaim claim = objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();

        assertThat(claim.getDefendantCircumstances().getDefendantCircumstancesInfo())
            .isEqualTo("The tenant has lost their job");
        assertThat(claim.getClaimantCircumstances().getClaimantCircumstancesDetails())
            .isEqualTo("I rely on the rent to pay my mortgage");
        assertThat(claim.getConfirmedSections()).containsExactly(CitizenClaimSection.SITUATION);
    }

    @Test
    void shouldRoundTripBothAnswersThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .defendantCircumstances(DefendantCircumstances.builder()
                                        .defendantCircumstancesInfo("The tenant has lost their job").build())
            .claimantCircumstances(ClaimantCircumstances.builder()
                                       .claimantCircumstancesDetails("I rely on the rent to pay my mortgage").build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());

        assertThat(objectMapper.readTree(stored)
                       .at("/citizenPossessionClaim/claimantCircumstances/claimantCircumstancesDetails").asText())
            .isEqualTo("I rely on the rent to pay my mortgage");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    // What the frontend sends for a page continued from with nothing written, and for one saved for later
    private static final String BLANK_ANSWERED_JSON = """
        {"citizenPossessionClaim": {
          "defendantCircumstances": {"defendantCircumstancesInfo": ""},
          "defendantCircumstancesAnswered": "YES",
          "claimantCircumstances": {"claimantCircumstancesDetails": ""}
        }}
        """;

    @Test
    void shouldKeepAnEmptyAnswerAndItsMarkerWhenReadByEitherMapper() throws Exception {
        for (ObjectMapper mapper : new ObjectMapper[] {mainMapper, objectMapper}) {
            CitizenPossessionClaim claim = mapper.readValue(BLANK_ANSWERED_JSON, PCSCase.class)
                .getCitizenPossessionClaim();

            assertThat(claim.getDefendantCircumstances().getDefendantCircumstancesInfo()).isEmpty();
            assertThat(claim.getDefendantCircumstancesAnswered()).isEqualTo(VerticalYesNo.YES);
            assertThat(claim.getClaimantCircumstances().getClaimantCircumstancesDetails()).isEmpty();
            assertThat(claim.getClaimantCircumstancesAnswered()).isNull();
        }
    }

    @Test
    void shouldReplaceASavedAnswerWithAnEmptyOneAndLeaveAnUnsentMarkerAlone() throws Exception {
        String saved = """
            {"citizenPossessionClaim": {
              "defendantCircumstances": {"defendantCircumstancesInfo": "Old answer"},
              "defendantCircumstancesAnswered": "YES"
            }}
            """;
        String merged = new DraftCaseJsonMerger(objectMapper).mergeJson(saved, BLANK_ANSWERED_JSON);

        JsonNode claim = objectMapper.readTree(merged).at("/citizenPossessionClaim");
        assertThat(claim.at("/defendantCircumstances/defendantCircumstancesInfo").asText()).isEmpty();
        assertThat(claim.get("defendantCircumstancesAnswered").asText()).isEqualTo("YES");

        String saveForLater = """
            {"citizenPossessionClaim": {"defendantCircumstances": {"defendantCircumstancesInfo": "Half written"}}}
            """;
        JsonNode later = objectMapper.readTree(new DraftCaseJsonMerger(objectMapper).mergeJson(merged, saveForLater))
            .at("/citizenPossessionClaim");
        assertThat(later.at("/defendantCircumstances/defendantCircumstancesInfo").asText()).isEqualTo("Half written");
        assertThat(later.get("defendantCircumstancesAnswered").asText()).isEqualTo("YES");
    }

}
