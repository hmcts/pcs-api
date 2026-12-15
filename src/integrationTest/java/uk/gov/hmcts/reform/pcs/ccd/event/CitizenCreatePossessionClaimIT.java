package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport.Actor;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimValidator;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPropertyCheckService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenCreatePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;

/**
 * A self-represented private landlord creates their claim from the answers they checked before it existed. The
 * property is checked against the postcode court table, as when they first gave it.
 */
@DisplayName("Citizen create possession claim")
@PcsCcdEventTest
class CitizenCreatePossessionClaimIT extends AbstractPostgresContainerIT {

    private static final AddressUK ENGLISH_PROPERTY = address("BD10 0JB");

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private FeatureToggleService featureToggleService;

    private Actor landlord;

    @BeforeEach
    void setUp() {
        landlord = events.registerActor("Lee", "Landlord", "citizen");
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
    }

    @Test
    @DisplayName("creates the case for the landlord, in the property's country, with their answers as its first draft")
    void createsTheCaseForTheLandlord() throws Exception {
        long caseReference = created(ENGLISH_PROPERTY, eligibility(null));

        assertThat(jdbc.queryForObject("SELECT legislative_country FROM pcs_case WHERE case_reference = ?",
                                       String.class, caseReference))
            .isEqualTo(LegislativeCountry.ENGLAND.name());
        assertThat(parties(caseReference)).singleElement().satisfies(party -> {
            assertThat(String.valueOf(party.get("idam_id"))).isEqualTo(landlord.uid());
            assertThat(party.get("claim_creator")).isEqualTo(true);
            assertThat(party.get("organisation_id")).isNull();
        });

        JsonNode draft = draft(caseReference).path("citizenPossessionClaim");
        assertThat(draft.path("propertyAddress").path("PostCode").asText()).isEqualTo("BD10 0JB");
        assertThat(draft.path("eligibility").path("claimantType").asText()).isEqualTo("PRIVATE_LANDLORD");
        assertThat(draft.path("eligibility").path("isTrespass").asText()).isEqualTo("NO");
        assertThat(draft.path("eligibility").path("whoIsClaiming").asText()).isEqualTo("MYSELF");
        assertThat(draft.path("eligibility").path("legislativeCountry").asText()).isEqualTo("England");
    }

    @Test
    @DisplayName("creates a new case each time, however many claims the landlord has started")
    void createsANewCaseEachTime() {
        long first = created(ENGLISH_PROPERTY, eligibility(null));
        long second = created(ENGLISH_PROPERTY, eligibility(null));

        assertThat(second).isNotEqualTo(first);
    }

    @Test
    @DisplayName("creates a cross-border property's case in the country the landlord chose")
    void createsACrossBorderCaseInTheChosenCountry() {
        long caseReference = created(address("SY13 2LH"), eligibility(LegislativeCountry.WALES));

        assertThat(jdbc.queryForObject("SELECT legislative_country FROM pcs_case WHERE case_reference = ?",
                                       String.class, caseReference))
            .isEqualTo(LegislativeCountry.WALES.name());
    }

    @Test
    @DisplayName("asks for the country of a cross-border property")
    void refusesACrossBorderPropertyWithoutACountry() {
        assertThat(create(address("SY13 2LH"), eligibility(null)).submitExpectingErrors().errors())
            .containsExactly(CitizenPropertyCheckService.LEGISLATIVE_COUNTRY_REQUIRED);
    }

    @Test
    @DisplayName("refuses a property whose postcode has no court")
    void refusesAPropertyWithNoCourt() {
        assertThat(create(address("SW1A 1AA"), eligibility(null)).submitExpectingErrors().errors())
            .containsExactly(CitizenPropertyCheckService.POSTCODE_NOT_ASSIGNED_TO_COURT);
    }

    @Test
    @DisplayName("refuses answers that do not make the claimant eligible")
    void refusesIneligibleAnswers() {
        CitizenClaimEligibility ineligible = eligibility(null).toBuilder()
            .isTrespass(VerticalYesNo.YES)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.AGENT)
            .build();

        assertThat(create(ENGLISH_PROPERTY, ineligible).submitExpectingErrors().errors()).containsExactly(
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE);
    }

    @Test
    @DisplayName("refuses to create a claim while the journey is switched off")
    void refusesWhileTheJourneyIsOff() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        assertThat(create(ENGLISH_PROPERTY, eligibility(null)).submitExpectingErrors().errors())
            .containsExactly(CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE);
    }

    private CcdEventTestSupport<PCSCase, State>.CreateSubmission create(AddressUK propertyAddress,
                                                                        CitizenClaimEligibility eligibility) {
        PCSCase data = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(propertyAddress)
                                        .eligibility(eligibility)
                                        .build())
            .build();
        return events.create(citizenCreatePossessionClaim.name(), State.AWAITING_SUBMISSION_TO_HMCTS, data)
            .as(landlord);
    }

    private long created(AddressUK propertyAddress, CitizenClaimEligibility eligibility) {
        CcdEventTestSupport<PCSCase, State>.CreateSubmission submission = create(propertyAddress, eligibility);
        submission.submitExpectingSuccess();
        return submission.reference();
    }

    private static CitizenClaimEligibility eligibility(LegislativeCountry chosenCountry) {
        return CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .isTrespass(VerticalYesNo.NO)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
            .legislativeCountry(chosenCountry)
            .build();
    }

    private static AddressUK address(String postcode) {
        return AddressUK.builder().addressLine1("1 Test Street").postTown("Bradford").postCode(postcode).build();
    }

    private List<Map<String, Object>> parties(long caseReference) {
        return jdbc.queryForList("""
            SELECT p.idam_id, p.claim_creator, p.organisation_id
            FROM party p JOIN pcs_case c ON c.id = p.case_id
            WHERE c.case_reference = ?""", caseReference);
    }

    private JsonNode draft(long caseReference) throws Exception {
        return objectMapper.readTree(jdbc.queryForObject(
            "SELECT case_data FROM draft.draft_case_data WHERE case_reference = ? AND event_id = ?",
            String.class, caseReference, citizenMakePossessionClaim.name()));
    }

}
