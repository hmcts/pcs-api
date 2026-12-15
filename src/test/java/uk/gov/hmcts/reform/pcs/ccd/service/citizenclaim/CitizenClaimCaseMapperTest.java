package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.ClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesSecureClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesStandardClaimGroundService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class CitizenClaimCaseMapperTest {

    private final CitizenClaimCaseMapper underTest = new CitizenClaimCaseMapper();
    private final CitizenPossessionClaimApplicableAnswers applicableAnswers =
        new CitizenPossessionClaimApplicableAnswers(CitizenPossessionClaimFixtures.draftObjectMapper());
    private final PrivateLandlordClaimGroundService groundService = new PrivateLandlordClaimGroundService();
    private final ClaimGroundService claimGroundService = new ClaimGroundService(
        new WalesSecureClaimGroundService(), new WalesStandardClaimGroundService(), groundService);

    @Test
    void shouldHandTheAssuredGroundsToTheClaimWhereTheLegalRepClaimHoldsThem() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claimCase.getAssuredRentArrearsPossessionGrounds())
            .isSameAs(claim.getAssuredRentArrearsPossessionGrounds());
        assertThat(claimCase.getHasOtherAdditionalGrounds()).isEqualTo(YesOrNo.YES);
        assertThat(claimCase.getPrivateLandlordClaim().getGroundsForPossession())
            .isSameAs(claim.getGroundsForPossession());
        assertThat(claimCase.getPrivateLandlordClaim().getAssuredGroundReasons())
            .isSameAs(claim.getAssuredGroundReasons());
        assertThat(groundService.assuredGrounds(claimCase))
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason)
            .containsExactlyInAnyOrder(
                tuple("GROUND_8", null),
                tuple("GROUND_10", null),
                tuple("GROUND_1A", "I am selling the property."),
                tuple("GROUND_14", "Repeated noise complaints from neighbours."));
    }

    @Test
    void shouldRecordTheRentArrearsAnswerOfATenancyThatDoesNotAskIt() {
        CitizenPossessionClaim regulated = CitizenPossessionClaimFixtures.completeRegulatedClaim();
        CitizenPossessionClaim otherTenancy = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();
        otherTenancy.getIntroductoryDemotedOrOtherGroundsForPossession()
            .setIntroductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));

        assertThat(underTest.toClaimCase(regulated, false).getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(underTest.toClaimCase(otherTenancy, false).getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldHandTheNoticeAnswersToTheClaimAsTheyAre() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNoticeNotServedReason("Not asked");
        claim.setWalesNoticeDetails(WalesNoticeDetails.builder().noticeServed(YesOrNo.NO).build());

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(claimCase.privateLandlordClaim().getNoticeNotServedReason()).isEqualTo("Not asked");
        assertThat(claimCase.getWalesNoticeDetails()).isSameAs(claim.getWalesNoticeDetails());
        assertThat(claimCase.getNoticeServedDetails()).isSameAs(claim.getNoticeServedDetails());
    }

    @Test
    void shouldCalculateTheDailyRentOfAFixedFrequencyAndOfAFixedInterval() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentDetails().setCurrentRent(new BigDecimal("700.00"));
        claim.getRentDetails().setFrequency(RentPaymentFrequency.WEEKLY);

        assertThat(underTest.toClaimCase(applicableAnswers.of(claim), false).getRentDetails()
                       .getCalculatedDailyCharge())
            .isEqualByComparingTo("100.00");

        claim.getRentDetails().setFrequency(RentPaymentFrequency.OTHER);
        claim.getRentStatement().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentStatement().setRentIntervalCount(2);
        claim.getRentStatement().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(underTest.toClaimCase(applicableAnswers.of(claim), false).getRentDetails())
            .satisfies(rent -> {
                assertThat(rent.getOtherFrequency()).isEqualTo("Every 2 weeks");
                assertThat(rent.getDailyCharge()).isEqualByComparingTo("50.00");
            });
    }

    @Test
    void shouldHandTheStatementOfTruthToTheClaimAsItIs() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getStatementOfTruth()).isSameAs(claim.getStatementOfTruth());
        assertThat(claimCase.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

    @Test
    void shouldSetTheClaimantTypeThatMakesTheLegalRepServicesTakeTheirPrivateLandlordPaths() {
        PCSCase claimCase = underTest.toClaimCase(CitizenPossessionClaimFixtures.completeClaim(), false);

        assertThat(claimCase.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.YES);
        assertThat(claimCase.isPrivateLandlordCase()).isTrue();
    }

    @Test
    void shouldMapTheGroundsOfAnOtherTenancyWithTheirReasonsForEngland() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeOtherTenancyClaim();

        List<ClaimGroundEntity> entities =
            claimGroundService.createClaimGroundEntities(underTest.toClaimCase(claim, false));

        assertThat(entities).extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrderElementsOf(otherTenancyRows(claim));
    }

    @Test
    void shouldMapTheGroundsOfAnOtherContractWithTheirReasonsForWales() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();

        List<ClaimGroundEntity> entities =
            claimGroundService.createClaimGroundEntities(underTest.toClaimCase(claim, true));

        assertThat(entities).extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrderElementsOf(otherTenancyRows(claim));
    }

    private static List<Tuple> otherTenancyRows(CitizenPossessionClaim claim) {
        return List.of(tuple("RENT_ARREARS", null, true),
                       tuple("ANTI_SOCIAL", "Noise every night", false),
                       tuple("ABSOLUTE_GROUNDS", "Serious offence", false));
    }

    @Test
    void shouldMapTheWalesTenancy() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeWalesOtherContractClaim();

        PCSCase claimCase = underTest.toClaimCase(claim, true);

        assertThat(claimCase.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(claimCase.getOccupationLicenceDetailsWales().getOccupationLicenceTypeWales())
            .isEqualTo(OccupationLicenceTypeWales.OTHER);
        assertThat(claimCase.getOccupationLicenceDetailsWales().getOtherLicenceTypeDetails())
            .isEqualTo("Licence to occupy");
        assertThat(claimCase.getOccupationLicenceDetailsWales())
            .isSameAs(claim.getOccupationLicenceDetailsWales());
        assertThat(claimCase.getTenancyLicenceDetails()).isNull();
    }

}
