package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordTenancyAnswersCleanerTest {

    private final PrivateLandlordTenancyAnswersCleaner underTest = new PrivateLandlordTenancyAnswersCleaner();

    @Test
    void shouldDropTheAssuredGroundsReasonsAndRentAnswersWhenTheTypeBecomesRegulated() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);

        underTest.clearAnswersNotAskedFor(caseData);

        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        assertThat(caseData.getClaimDueToRentArrears()).isNull();
        assertThat(caseData.getHasOtherAdditionalGrounds()).isNull();
        assertThat(caseData.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).isNull();
        assertThat(grounds.getAdditionalMandatoryGrounds()).isNull();
        assertThat(grounds.getAdditionalOtherGroundDescription()).isNull();
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround1()).isNull();
        assertThat(caseData.getRentDetails().getCurrentRent()).isNull();
    }

    @Test
    void shouldKeepTheAnswersOfTheTypeStillChosen() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);

        underTest.clearAnswersNotAskedFor(caseData);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getAdditionalMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1);
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround1()).isEqualTo("Moving back");
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("850");
    }

    @Test
    void shouldDropTheRegulatedAndShortListAnswersWhenTheTypeBecomesAssured() {
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .regulatedDiscretionaryGrounds(Set.of(
                        PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
                    .regulatedOwedRent(VerticalYesNo.YES)
                    .build())
                .build())
            .introductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
                .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS))
                .build())
            .build();

        underTest.clearAnswersNotAskedFor(caseData);

        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        assertThat(grounds.getRegulatedDiscretionaryGrounds()).isNull();
        assertThat(grounds.getRegulatedOwedRent()).isNull();
        assertThat(caseData.getIntroductoryDemotedOrOtherGroundsForPossession().getIntroductoryDemotedOrOtherGrounds())
            .isNull();
    }

    @Test
    void shouldDropTheNoRentArrearsGroundsWhenTheClaimIsForRentArrears() {
        PCSCase caseData = PCSCase.builder()
            .claimDueToRentArrears(YesOrNo.YES)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                    .showAssuredReasonsPage(YesOrNo.YES)
                    .build())
                .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder().ground6("Planning").build())
                .build())
            .build();

        underTest.clearAssuredRouteNotTaken(caseData);

        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        assertThat(grounds.getNoArrearsMandatoryGrounds()).isNull();
        assertThat(grounds.getShowAssuredReasonsPage()).isNull();
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround6()).isNull();
    }

    @Test
    void shouldDropTheRentArrearsGroundsAndAdditionalGroundsWhenTheClaimIsNotForRentArrears() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        caseData.setClaimDueToRentArrears(YesOrNo.NO);

        underTest.clearAssuredRouteNotTaken(caseData);

        assertThat(caseData.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).isNull();
        assertThat(caseData.getHasOtherAdditionalGrounds()).isNull();
        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getAdditionalMandatoryGrounds())
            .isNull();
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround1()).isNull();
    }

    private static PCSCase assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType tenancyType) {
        return PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(tenancyType)
                                       .build())
            .claimDueToRentArrears(YesOrNo.YES)
            .hasOtherAdditionalGrounds(YesOrNo.YES)
            .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                .rentArrearsGrounds(Set.of(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8))
                .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1))
                    .additionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                    .additionalOtherGroundDescription("Unlicensed")
                    .build())
                .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder().ground1("Moving back").build())
                .build())
            .rentDetails(RentDetails.builder().currentRent(new BigDecimal("850")).build())
            .build();
    }

}
