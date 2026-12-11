package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CitizenClaimGroundsTest {

    @Test
    void shouldDropNullGroundsWhenCollectingThem() {
        CitizenClaimGrounds grounds = CitizenClaimGrounds.builder()
            .rentArrearsGrounds(setOf(null, PrivateLandlordAssuredGround.GROUND_8))
            .otherGrounds(setOf(PrivateLandlordAssuredGround.GROUND_1, null))
            .build();

        assertThat(grounds.allGrounds())
            .containsExactly(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_1);
        assertThat(new CitizenClaimGrounds().allGrounds()).isEmpty();
    }

    @Test
    void shouldFindTheWalesRentArrearsGrounds() {
        assertThat(wales(DiscretionaryGroundWales.RENT_ARREARS_S157).hasWalesRentArrearsGround()).isTrue();
        assertThat(wales(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181).hasWalesRentArrearsGround()).isTrue();
        assertThat(wales(MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187).hasWalesRentArrearsGround()).isTrue();
        assertThat(wales(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199).hasWalesRentArrearsGround()).isFalse();
        assertThat(new CitizenClaimGrounds().hasWalesRentArrearsGround()).isFalse();
    }

    @Test
    void shouldListTheEstateManagementGroundsAfterSection160AndAskReasonsForThemInsteadOfIt() {
        CitizenClaimGrounds grounds = CitizenClaimGrounds.builder()
            .walesDiscretionaryGrounds(Set.of(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160,
                                              DiscretionaryGroundWales.RENT_ARREARS_S157,
                                              DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157))
            .walesEstateManagementGrounds(new LinkedHashSet<>(Arrays.asList(
                EstateManagementGroundsWales.RESERVE_SUCCESSORS, null, EstateManagementGroundsWales.BUILDING_WORKS)))
            .walesMandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
            .build();

        assertThat(grounds.walesGroundCodes()).containsExactly(
            "RENT_ARREARS_S157", "ANTISOCIAL_BEHAVIOUR_S157", "ESTATE_MANAGEMENT_GROUNDS_S160", "BUILDING_WORKS",
            "RESERVE_SUCCESSORS", "LANDLORD_BREAK_CLAUSE_S199");
        assertThat(grounds.walesGroundCodesNeedingReasons()).containsExactly(
            "ANTISOCIAL_BEHAVIOUR_S157", "BUILDING_WORKS", "RESERVE_SUCCESSORS", "LANDLORD_BREAK_CLAUSE_S199");
        assertThat(grounds.toBuilder().walesDiscretionaryGrounds(null).build().walesGroundCodes())
            .containsExactly("LANDLORD_BREAK_CLAUSE_S199");
    }

    @Test
    void shouldOfferOnlyFourMandatoryGroundsOnASecureContract() {
        assertThat(Arrays.stream(MandatoryGroundWales.values()).filter(CitizenClaimGrounds::isOfferedOnSecureContract))
            .containsExactly(MandatoryGroundWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
                             MandatoryGroundWales.LANDLORD_NOTICE_FT_END_S186,
                             MandatoryGroundWales.FAIL_TO_GIVE_UP_BREAK_NOTICE_S191,
                             MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199);
    }

    @Test
    void shouldNameEachMandatoryGroundOfASecureContractByItsSecureContractCode() {
        assertThat(Arrays.stream(MandatoryGroundWales.values())
                       .filter(CitizenClaimGrounds::isOfferedOnSecureContract)
                       .map(CitizenClaimGrounds::toSecureContractGround))
            .containsExactly(SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
                             SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186,
                             SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S191,
                             SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S199);
        assertThat(Arrays.stream(MandatoryGroundWales.values())
                       .filter(CitizenClaimGrounds::isOfferedOnSecureContract)
                       .map(ground -> CitizenClaimGrounds.toSecureContractGround(ground).getLabel()))
            .containsExactlyElementsOf(Arrays.stream(MandatoryGroundWales.values())
                                           .filter(CitizenClaimGrounds::isOfferedOnSecureContract)
                                           .map(MandatoryGroundWales::getLabel)
                                           .toList());
    }

    @Test
    void shouldRefuseAMandatoryGroundNotOfferedOnASecureContract() {
        Arrays.stream(MandatoryGroundWales.values())
            .filter(ground -> !CitizenClaimGrounds.isOfferedOnSecureContract(ground))
            .forEach(ground -> assertThatThrownBy(() -> CitizenClaimGrounds.toSecureContractGround(ground))
                .isInstanceOf(IllegalArgumentException.class));
    }

    @Test
    void shouldNameEachDiscretionaryGroundOfASecureContractByItsSecureContractCode() {
        assertThat(Arrays.stream(DiscretionaryGroundWales.values()).map(CitizenClaimGrounds::toSecureContractGround))
            .containsExactly(SecureContractDiscretionaryGroundsWales.RENT_ARREARS_S157,
                             SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157,
                             SecureContractDiscretionaryGroundsWales.OTHER_BREACH_OF_CONTRACT_S157,
                             SecureContractDiscretionaryGroundsWales.ESTATE_MANAGEMENT_GROUNDS_S160);
        assertThat(Arrays.stream(DiscretionaryGroundWales.values())
                       .map(ground -> CitizenClaimGrounds.toSecureContractGround(ground).getLabel()))
            .containsExactlyElementsOf(Arrays.stream(DiscretionaryGroundWales.values())
                                           .map(DiscretionaryGroundWales::getLabel)
                                           .toList());
    }

    @Test
    void shouldListTheOtherTenancyGroundsInPageOrderAndTheirReasons() {
        CitizenClaimGrounds grounds = CitizenClaimGrounds.builder()
            .otherTenancyGrounds(new LinkedHashSet<>(Arrays.asList(IntroductoryDemotedOrOtherGrounds.OTHER, null,
                                                                   IntroductoryDemotedOrOtherGrounds.RENT_ARREARS)))
            .otherTenancyGroundReasons(Arrays.asList(
                null,
                CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.OTHER, " "),
                CitizenPossessionClaimFixtures.otherTenancyReason(IntroductoryDemotedOrOtherGrounds.OTHER, "Later")))
            .build();

        assertThat(grounds.chosenOtherTenancyGrounds()).containsExactly(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.OTHER);
        assertThat(grounds.otherTenancyReasonsByGround())
            .containsExactly(Map.entry(IntroductoryDemotedOrOtherGrounds.OTHER, "Later"));
        assertThat(new CitizenClaimGrounds().otherTenancyReasonsByGround()).isEmpty();
    }

    @Test
    void shouldListTheRegulatedGroundsInPageOrderWithoutNulls() {
        CitizenClaimGrounds grounds = CitizenClaimGrounds.builder()
            .regulatedGrounds(new LinkedHashSet<>(Arrays.asList(PrivateLandlordRegulatedGround.REGULATED_GROUND_1, null,
                                                                PrivateLandlordRegulatedGround.REGULATED_GROUND_13)))
            .build();

        assertThat(grounds.chosenRegulatedGrounds()).containsExactly(
            PrivateLandlordRegulatedGround.REGULATED_GROUND_13, PrivateLandlordRegulatedGround.REGULATED_GROUND_1);
        assertThat(new CitizenClaimGrounds().chosenRegulatedGrounds()).isEmpty();
    }

    @Test
    void shouldClaimRegulatedRentArrearsOnlyWithGroundOneAndRentOwed() {
        CitizenClaimGrounds grounds = CitizenClaimGrounds.builder()
            .regulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_1))
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .build();

        assertThat(grounds.hasRegulatedRentArrearsGround()).isTrue();
        assertThat(grounds.toBuilder().hasRentArrearsGrounds(VerticalYesNo.NO).build()
                       .hasRegulatedRentArrearsGround()).isFalse();
        assertThat(grounds.toBuilder().regulatedGrounds(Set.of(PrivateLandlordRegulatedGround.REGULATED_GROUND_2))
                       .build().hasRegulatedRentArrearsGround()).isFalse();
    }

    private static CitizenClaimGrounds wales(DiscretionaryGroundWales ground) {
        return CitizenClaimGrounds.builder().walesDiscretionaryGrounds(Set.of(ground)).build();
    }

    private static CitizenClaimGrounds wales(MandatoryGroundWales ground) {
        return CitizenClaimGrounds.builder().walesMandatoryGrounds(Set.of(ground)).build();
    }

    private static Set<PrivateLandlordAssuredGround> setOf(PrivateLandlordAssuredGround... grounds) {
        return new LinkedHashSet<>(Arrays.asList(grounds));
    }
}
