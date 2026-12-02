package uk.gov.hmcts.reform.pcs.ccd.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenCreatePossessionClaim.SERVICE_NOT_AVAILABLE;
import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.CASE_ACCESS_DENIED;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenCreatePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.citizenMakePossessionClaim;

/**
 * A self-represented private landlord opens the claim they created, which reads its draft for the task list.
 */
@DisplayName("Citizen make possession claim")
@PcsCcdEventTest
class CitizenMakePossessionClaimIT extends AbstractPostgresContainerIT {

    private static final AddressUK ENGLISH_PROPERTY = AddressUK.builder()
        .addressLine1("1 Test Street").postTown("Bradford").postCode("BD10 0JB").build();

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private FeatureToggleService featureToggleService;

    private Actor landlord;
    private long caseReference;

    @BeforeEach
    void setUp() {
        landlord = events.registerActor("Lee", "Landlord", "citizen");
        doReturn(true).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);
        caseReference = createdClaim();
    }

    @Test
    @DisplayName("starts for the landlord who created the claim, with the draft and the case's address and country")
    void startsWithTheDraftForTheClaimCreator() {
        CitizenPossessionClaim claim = events.start(caseReference, citizenMakePossessionClaim.name())
            .as(landlord).startExpectingSuccess().caseData().getCitizenPossessionClaim();

        assertThat(claim.getPropertyAddress().getPostCode()).isEqualTo("BD10 0JB");
        assertThat(claim.getEligibility().getClaimantType()).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(claim.getEligibility().getWhoIsClaiming()).isEqualTo(CitizenClaimWhoIsClaiming.MYSELF);
        assertThat(claim.getEligibility().getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    @DisplayName("does not start for another citizen")
    void doesNotStartForAnotherCitizen() {
        Actor otherCitizen = events.registerActor("Olive", "Other", "citizen");

        assertThat(events.start(caseReference, citizenMakePossessionClaim.name()).as(otherCitizen).start().errors())
            .containsExactly(CASE_ACCESS_DENIED);
    }

    @Test
    @DisplayName("does not start while the journey is switched off")
    void doesNotStartWhileTheJourneyIsOff() {
        doReturn(false).when(featureToggleService).isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM);

        assertThat(events.start(caseReference, citizenMakePossessionClaim.name()).as(landlord).start().errors())
            .containsExactly(SERVICE_NOT_AVAILABLE);
    }

    @Test
    @DisplayName("refuses to submit the claim, which is not offered yet")
    void refusesToSubmit() {
        var rejected = events.event(caseReference, citizenMakePossessionClaim.name(), PCSCase.builder().build())
            .as(landlord).submitExpectingErrors();

        assertThat(rejected.errors()).containsExactly(SERVICE_NOT_AVAILABLE);
    }

    private long createdClaim() {
        PCSCase data = PCSCase.builder()
            .citizenPossessionClaim(CitizenPossessionClaim.builder()
                                        .propertyAddress(ENGLISH_PROPERTY)
                                        .eligibility(CitizenClaimEligibility.builder()
                                                         .claimantType(ClaimantType.PRIVATE_LANDLORD)
                                                         .isTrespass(VerticalYesNo.NO)
                                                         .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
                                                         .build())
                                        .build())
            .build();
        CcdEventTestSupport<PCSCase, State>.CreateSubmission submission =
            events.create(citizenCreatePossessionClaim.name(), State.AWAITING_SUBMISSION_TO_HMCTS, data)
                .as(landlord);
        submission.submitExpectingSuccess();
        return submission.reference();
    }

}
