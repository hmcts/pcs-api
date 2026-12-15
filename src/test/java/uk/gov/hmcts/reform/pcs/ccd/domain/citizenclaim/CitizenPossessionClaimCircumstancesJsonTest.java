package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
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
              "circumstances": {
                "defendantCircumstances": "The tenant has lost their job",
                "claimantCircumstances": "I rely on the rent to pay my mortgage"
              },
              "confirmedSections": ["situation-cya"]
            }}
            """;

        CitizenPossessionClaim claim = objectMapper.readValue(json, PCSCase.class).getCitizenPossessionClaim();

        assertThat(claim.getCircumstances().getDefendantCircumstances()).isEqualTo("The tenant has lost their job");
        assertThat(claim.getCircumstances().getClaimantCircumstances())
            .isEqualTo("I rely on the rent to pay my mortgage");
        assertThat(claim.getConfirmedSections()).containsExactly(CitizenClaimSection.SITUATION);
    }

    @Test
    void shouldKeepAnEmptyAnswerAsAnswered() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .circumstances(CitizenClaimCircumstances.builder().defendantCircumstances("").build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());
        JsonNode json = objectMapper.readTree(stored).get("citizenPossessionClaim");

        assertThat(json.at("/circumstances/defendantCircumstances").isTextual()).isTrue();
        assertThat(json.at("/circumstances/defendantCircumstances").asText()).isEmpty();
        assertThat(json.at("/circumstances/claimantCircumstances").isMissingNode()).isTrue();
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim().getCircumstances())
            .isEqualTo(claim.getCircumstances());
    }

    @Test
    void shouldRoundTripBothAnswersThroughTheDraftStore() throws Exception {
        CitizenPossessionClaim claim = CitizenPossessionClaim.builder()
            .circumstances(CitizenClaimCircumstances.builder()
                               .defendantCircumstances("The tenant has lost their job")
                               .claimantCircumstances("I rely on the rent to pay my mortgage")
                               .build())
            .build();

        String stored = objectMapper.writeValueAsString(PCSCase.builder().citizenPossessionClaim(claim).build());

        assertThat(objectMapper.readTree(stored).at("/citizenPossessionClaim/circumstances/claimantCircumstances")
                       .asText()).isEqualTo("I rely on the rent to pay my mortgage");
        assertThat(objectMapper.readValue(stored, PCSCase.class).getCitizenPossessionClaim()).isEqualTo(claim);
    }

    // What the frontend sends for a page continued from with nothing written, and for one saved for later
    private static final String BLANK_ANSWERED_JSON = """
        {"citizenPossessionClaim": {"circumstances": {
          "defendantCircumstances": "", "defendantCircumstancesAnswered": "YES",
          "claimantCircumstances": ""
        }}}
        """;

    @Test
    void shouldKeepAnEmptyAnswerAndItsMarkerWhenReadByTheMainMapper() throws Exception {
        CitizenClaimCircumstances circumstances = mainMapper.readValue(BLANK_ANSWERED_JSON, PCSCase.class)
            .getCitizenPossessionClaim().getCircumstances();

        assertThat(circumstances.getDefendantCircumstances()).isEmpty();
        assertThat(circumstances.getDefendantCircumstancesAnswered()).isEqualTo(VerticalYesNo.YES);
        assertThat(circumstances.getClaimantCircumstances()).isEmpty();
        assertThat(circumstances.getClaimantCircumstancesAnswered()).isNull();
    }

    @Test
    void shouldKeepAnEmptyAnswerAndItsMarkerWhenReadByTheDraftMapper() throws Exception {
        CitizenClaimCircumstances circumstances = objectMapper.readValue(BLANK_ANSWERED_JSON, PCSCase.class)
            .getCitizenPossessionClaim().getCircumstances();

        assertThat(circumstances.getDefendantCircumstances()).isEmpty();
        assertThat(circumstances.getDefendantCircumstancesAnswered()).isEqualTo(VerticalYesNo.YES);
        assertThat(circumstances.getClaimantCircumstances()).isEmpty();
    }

    @Test
    void shouldReplaceASavedAnswerWithAnEmptyOneAndLeaveAnUnsentMarkerAlone() throws Exception {
        String saved = """
            {"citizenPossessionClaim": {"circumstances": {
              "defendantCircumstances": "Old answer", "defendantCircumstancesAnswered": "YES"
            }}}
            """;
        String merged = new DraftCaseJsonMerger(objectMapper).mergeJson(saved, BLANK_ANSWERED_JSON);

        JsonNode circumstances = objectMapper.readTree(merged).at("/citizenPossessionClaim/circumstances");
        assertThat(circumstances.get("defendantCircumstances").asText()).isEmpty();
        assertThat(circumstances.get("defendantCircumstancesAnswered").asText()).isEqualTo("YES");

        String saveForLater = """
            {"citizenPossessionClaim": {"circumstances": {"defendantCircumstances": "Half written"}}}
            """;
        JsonNode later = objectMapper.readTree(new DraftCaseJsonMerger(objectMapper).mergeJson(merged, saveForLater))
            .at("/citizenPossessionClaim/circumstances");
        assertThat(later.get("defendantCircumstances").asText()).isEqualTo("Half written");
        assertThat(later.get("defendantCircumstancesAnswered").asText()).isEqualTo("YES");
    }

}
