package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.AssuredTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.IntroductoryDemotedOtherRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RegulatedTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.SecureFlexibleRentSectionRoutingPolicy;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordTenancyAnswersCleanerTest {

    private final PrivateLandlordTenancyAnswersCleaner underTest = new PrivateLandlordTenancyAnswersCleaner();

    private final RentSectionRoutingService rentSectionRouting = new RentSectionRoutingService(List.of(
        new AssuredTenancyRentSectionRoutingPolicy(),
        new SecureFlexibleRentSectionRoutingPolicy(),
        new IntroductoryDemotedOtherRentSectionRoutingPolicy(),
        new RegulatedTenancyRentSectionRoutingPolicy()));

    @Test
    void shouldOnlyClearTheSocialTypeAndOtherDetailsAfterTheTenancyPage() {
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                                       .detailsOfOtherTypeOfTenancyLicence("Licence")
                                       .build())
            .build();

        underTest.clearAnswersNotAskedFor(caseData);

        assertThat(caseData.getTenancyLicenceDetails().getTypeOfTenancyLicence()).isNull();
        assertThat(caseData.getTenancyLicenceDetails().getDetailsOfOtherTypeOfTenancyLicence()).isNull();
        assertThat(caseData.getPrivateLandlordClaim()).isNull();
        assertThat(caseData.getRentDetails()).isNull();
    }

    @Test
    void shouldKeepTheOtherTypeDetailsWhenTheTypeIsOther() {
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.OTHER)
                                       .detailsOfOtherTypeOfTenancyLicence("Licence")
                                       .build())
            .build();

        underTest.clearAnswersNotAskedFor(caseData);

        assertThat(caseData.getTenancyLicenceDetails().getDetailsOfOtherTypeOfTenancyLicence()).isEqualTo("Licence");
    }

    @Test
    void shouldDropTheAssuredAnswersAndRentWhenTheSavedTypeIsRegulatedWithoutOwedRent() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY);

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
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

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getAdditionalMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1);
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround1()).isEqualTo("Moving back");
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("850");
    }

    @Test
    void shouldDropTheRegulatedRentAnswersWhenTheTypeChangedToAssuredWithoutARentArrearsGround() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.NO)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                    .regulatedDiscretionaryGrounds(Set.of(
                        PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
                    .regulatedOwedRent(VerticalYesNo.YES)
                    .build())
                .build())
            .rentDetails(RentDetails.builder().currentRent(new BigDecimal("850")).build())
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1700")).build())
            .build();

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        PrivateLandlordGroundsForPossession grounds = caseData.privateLandlordClaim().getGroundsForPossession();
        assertThat(grounds.getRegulatedDiscretionaryGrounds()).isNull();
        assertThat(grounds.getRegulatedOwedRent()).isNull();
        assertThat(grounds.getNoArrearsMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredMandatoryGround.GROUND_6);
        assertThat(caseData.getRentDetails().getCurrentRent()).isNull();
        assertThat(caseData.getRentArrears().getTotal()).isNull();
    }

    @Test
    void shouldDropTheShortListAnswersWhenTheTypeIsAssured() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        caseData.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession
            .builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS))
            .build());

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.getIntroductoryDemotedOrOtherGroundsForPossession().getIntroductoryDemotedOrOtherGrounds())
            .isNull();
    }

    @Test
    void shouldKeepRegulatedRentAnswersWhenGround1IsChosenAndRentIsOwed() {
        PCSCase caseData = regulatedClaim(VerticalYesNo.YES,
                                          PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1);

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getRegulatedOwedRent())
            .isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("850");
    }

    @Test
    void shouldDropTheRentAnswersWhenARegulatedClaimIsNoLongerForOwedRent() {
        PCSCase caseData = regulatedClaim(VerticalYesNo.NO,
                                          PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1);

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.getRentDetails().getCurrentRent()).isNull();
        assertThat(caseData.getRentArrears().getTotal()).isNull();
    }

    @Test
    void shouldDropTheOwedRentAnswerAndRentAnswersWhenGround1IsUnticked() {
        PCSCase caseData = regulatedClaim(VerticalYesNo.YES,
                                          PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_2);

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getRegulatedOwedRent()).isNull();
        assertThat(caseData.getRentDetails().getCurrentRent()).isNull();
        assertThat(caseData.getRentArrears().getTotal()).isNull();
    }

    @Test
    void shouldDropTheNoArrearsGroundsAndKeepTheRentAnswersOnTheRentArrearsRouteOnSubmit() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        caseData.privateLandlordClaim().getGroundsForPossession()
            .setNoArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_10));

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getNoArrearsDiscretionaryGrounds())
            .isEmpty();
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("850");
    }

    @Test
    void shouldLeaveTheCaseAloneWhenNoTenancyTypeIsAnswered() {
        PCSCase caseData = PCSCase.builder()
            .rentDetails(RentDetails.builder().currentRent(new BigDecimal("850")).build())
            .build();

        underTest.clearStaleAnswers(caseData, rentSectionRouting);

        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("850");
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
        assertThat(grounds.getNoArrearsMandatoryGrounds()).isEmpty();
    }

    @Test
    void shouldKeepTheReasonsWhenTheRouteIsUnchanged() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        caseData.privateLandlordClaim().getGroundsForPossession().setShowAssuredReasonsPage(YesOrNo.YES);

        underTest.clearAssuredRouteNotTaken(caseData);

        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getShowAssuredReasonsPage())
            .isEqualTo(YesOrNo.YES);
        assertThat(caseData.privateLandlordClaim().getAssuredGroundReasons().getGround1()).isEqualTo("Moving back");
        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getAdditionalMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1);
    }

    @Test
    void shouldDropTheRentArrearsGroundsAndAdditionalGroundsWhenTheClaimIsNotForRentArrears() {
        PCSCase caseData = assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY);
        caseData.setClaimDueToRentArrears(YesOrNo.NO);

        underTest.clearAssuredRouteNotTaken(caseData);

        assertThat(caseData.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds()).isEmpty();
        assertThat(caseData.getHasOtherAdditionalGrounds()).isNull();
        assertThat(caseData.privateLandlordClaim().getGroundsForPossession().getAdditionalMandatoryGrounds())
            .isEmpty();
    }

    private static PCSCase regulatedClaim(VerticalYesNo owedRent, PrivateLandlordRegulatedDiscretionaryGround ground) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.REGULATED_TENANCY)
                                       .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .regulatedDiscretionaryGrounds(Set.of(ground))
                    .regulatedOwedRent(owedRent)
                    .build())
                .build())
            .rentDetails(RentDetails.builder().currentRent(new BigDecimal("850")).build())
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1700")).build())
            .build();
    }

    private static PCSCase assuredClaimWithRentArrears(PrivateLandlordTenancyLicenceType tenancyType) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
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
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("1700")).build())
            .build();
    }

}
