package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimValidatorTest {

    private final CitizenPossessionClaimValidator underTest = new CitizenPossessionClaimValidator();

    @Test
    void shouldRefuseIneligibleAnswers() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING)
            .isTrespass(VerticalYesNo.YES)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.SOLICITOR)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).containsExactly(
            CitizenPossessionClaimValidator.CLAIMANT_TYPE_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE
        );
    }

    @Test
    void shouldRefuseAnswersLeftOut() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).containsExactly(
            CitizenPossessionClaimValidator.CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE,
            CitizenPossessionClaimValidator.WHO_IS_CLAIMING_NOT_ELIGIBLE
        );
    }

    @Test
    void shouldAcceptAPrivateLandlordClaimingForThemselvesAgainstATenant() {
        CitizenClaimEligibility eligibility = CitizenClaimEligibility.builder()
            .claimantType(ClaimantType.PRIVATE_LANDLORD)
            .isTrespass(VerticalYesNo.NO)
            .whoIsClaiming(CitizenClaimWhoIsClaiming.MYSELF)
            .build();

        assertThat(underTest.validateEligibility(eligibility)).isEmpty();
    }

}
