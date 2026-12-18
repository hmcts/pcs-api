package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsOrBreachOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.ClaimRoutingFlags.WalesGroundsRouting;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimRoutingFlagsTest {

    private final ClaimRoutingFlags underTest = TestClaimRoutingFlags.create();

    @Test
    void shouldClaimRentArrearsOnAnAssuredTenancyWhenTheClaimIsDueToRentArrears() {
        PCSCase assured = assuredTenancy().claimDueToRentArrears(YesOrNo.YES).build();

        assertThat(underTest.showRentSectionPage(assured)).isEqualTo(YesOrNo.YES);
        assertThat(underTest.claimsRentArrears(assured)).isTrue();
        assertThat(underTest.claimsRentArrears(
            assured.toBuilder().claimDueToRentArrears(YesOrNo.NO).build())).isFalse();
    }

    @Test
    void shouldNotClaimRentArrearsBeforeATenancyTypeIsChosen() {
        assertThat(underTest.showRentSectionPage(PCSCase.builder().build())).isEqualTo(YesOrNo.NO);
        assertThat(underTest.showRentSectionPage(
            PCSCase.builder().legislativeCountry(LegislativeCountry.WALES).build())).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldNotFailForASecureTenancyWithNoGroundsYet() {
        PCSCase secure = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .tenancyLicenceDetails(null).build();

        assertThat(underTest.claimsRentArrears(secure)).isFalse();
    }

    @Test
    void shouldWorkTheFlagsOutAgainWhenAnAnswerTheyCameFromChanges() {
        PCSCase caseData = assuredTenancy().claimDueToRentArrears(YesOrNo.YES)
            .showRentSectionPage(YesOrNo.NO).build();

        underTest.applyTo(caseData);

        assertThat(caseData.getShowRentSectionPage()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldWorkOutThePrivateLandlordFlagsFromTheClaimantTypeAndTheLiveFlag() {
        FeatureFlags on = FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build();
        PCSCase caseData = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).featureFlags(on)
            .claimantType(claimantType("PRIVATE_LANDLORD")).claimantTypePrivateLandlord(YesOrNo.NO).build();

        underTest.applyTo(caseData);
        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.YES);
        assertThat(caseData.getShowClaimantTypeNotEligibleEngland()).isEqualTo(YesOrNo.NO);

        caseData.setFeatureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO).build());
        underTest.applyTo(caseData);
        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.NO);
        assertThat(caseData.getShowClaimantTypeNotEligibleEngland()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldLeaveTheClaimantTypeFlagsAloneWhenThereIsNoClaimantTypeOrNoFeatureFlags() {
        PCSCase caseData = PCSCase.builder().claimantTypePrivateLandlord(YesOrNo.YES)
            .claimantType(claimantType("PRIVATE_LANDLORD")).build();

        underTest.applyTo(caseData);

        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldAskForReasonsOfSecureOrFlexibleGroundsOtherThanRentArrearsOrBreach() {
        assertThat(ClaimRoutingFlags.showsSecureOrFlexibleReasonsPage(SecureOrFlexiblePossessionGrounds.builder()
            .secureOrFlexibleDiscretionaryGrounds(
                Set.of(SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY)).build())).isFalse();
        assertThat(ClaimRoutingFlags.showsSecureOrFlexibleReasonsPage(SecureOrFlexiblePossessionGrounds.builder()
            .secureOrFlexibleDiscretionaryGrounds(Set.of(SecureOrFlexibleDiscretionaryGrounds.NUISANCE_OR_IMMORAL_USE))
            .build())).isTrue();
    }

    @Test
    void shouldAskForReasonsWhenTheOtherGroundIsChosenAlone() {
        assertThat(ClaimRoutingFlags.showsSecureOrFlexibleReasonsPage(SecureOrFlexiblePossessionGrounds.builder()
            .secureOrFlexibleOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER)).build())).isTrue();
        assertThat(ClaimRoutingFlags.showsSecureOrFlexibleReasonsPage(SecureOrFlexiblePossessionGrounds.builder()
            .secureOrFlexibleOtherGround(Set.of()).build())).isFalse();
    }

    @Test
    void shouldAskForTheBreachDetailsOnlyWhenBreachIsChosen() {
        assertThat(ClaimRoutingFlags.showsBreachOfTenancyTextarea(
            Set.of(RentArrearsOrBreachOfTenancy.BREACH_OF_TENANCY))).isTrue();
        assertThat(ClaimRoutingFlags.showsBreachOfTenancyTextarea(Set.of(RentArrearsOrBreachOfTenancy.RENT_ARREARS)))
            .isFalse();
    }

    @Test
    void shouldAskForIntroductoryReasonsWhenThereAreNoGroundsOrOtherThanRentArrears() {
        IntroductoryDemotedOtherGroundsForPossession none = IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.NO).build();

        assertThat(ClaimRoutingFlags.showsIntroductoryDemotedOtherReasonsPage(none)).isTrue();
    }

    @Test
    void shouldRouteWalesGroundsToTheAsbQuestionsOrTheReasonsOrNeither() {
        assertThat(ClaimRoutingFlags.standardWalesRouting(
            Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157), Set.of()))
            .isEqualTo(new WalesGroundsRouting(YesOrNo.NO, YesOrNo.NO));
        assertThat(ClaimRoutingFlags.standardWalesRouting(
            Set.of(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157), Set.of()))
            .isEqualTo(new WalesGroundsRouting(YesOrNo.YES, YesOrNo.NO));
        assertThat(ClaimRoutingFlags.standardWalesRouting(
            Set.of(DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157),
            Set.of(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181,
                   MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178)))
            .isEqualTo(new WalesGroundsRouting(YesOrNo.NO, YesOrNo.YES));
    }

    @Test
    void shouldDeriveTheRentSectionFromTheOtherContractFlagAppliedFromTheAnswers() {
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT).build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .showPrivateLandlordOtherContractGroundsWales(YesOrNo.YES)
                .privateLandlordOtherContractGroundsWales(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS))
                .build())
            .build();

        underTest.applyTo(caseData);

        assertThat(caseData.getPrivateLandlordClaim().getShowPrivateLandlordOtherContractGroundsWales())
            .isEqualTo(YesOrNo.NO);
        assertThat(caseData.getShowRentSectionPage()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldNotReadAStalePrivateLandlordGroundsListOnceTheClaimIsNotAPrivateLandlordOne() {
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .claimantTypePrivateLandlord(YesOrNo.NO)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT).build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                .discretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157))
                .privateLandlordDiscretionaryGrounds(Set.of(
                    PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157))
                .build())
            .build();

        underTest.applyTo(caseData);

        assertThat(caseData.getShowASBQuestionsPageWales()).isNotEqualTo(YesOrNo.YES);
        assertThat(ClaimRoutingFlags.hasAntisocialBehaviourGroundWales(caseData)).isFalse();
    }

    @Test
    void shouldNotReadTheSecureContractGroundsOnceTheContractTypeIsStandard() {
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .claimantTypePrivateLandlord(YesOrNo.NO)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                .occupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT).build())
            .secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                .discretionaryGrounds(Set.of(SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157))
                .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                .discretionaryGrounds(Set.of(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
                .build())
            .build();
        underTest.applyTo(caseData);
        assertThat(caseData.getShowASBQuestionsPageWales()).isEqualTo(YesOrNo.YES);

        caseData.getOccupationLicenceDetailsWales()
            .setOccupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        underTest.applyTo(caseData);

        assertThat(caseData.getShowASBQuestionsPageWales()).isEqualTo(YesOrNo.NO);
    }

    private static PCSCase.PCSCaseBuilder assuredTenancy() {
        return PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .tenancyLicenceDetails(uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails.builder()
                .typeOfTenancyLicence(uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType.ASSURED_TENANCY)
                .build());
    }

    private static DynamicStringList claimantType(String code) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(code).label(code).build()).build();
    }

    @Test
    void shouldSetTheClaimantTypeFlagsFromTheGivenPrivateLandlordJourneySetting() {
        PCSCase enabled = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();
        PCSCase disabled = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        ClaimRoutingFlags.applyClaimantTypeFlags(enabled, ClaimantType.PRIVATE_LANDLORD, true);
        ClaimRoutingFlags.applyClaimantTypeFlags(disabled, ClaimantType.PRIVATE_LANDLORD, false);

        assertThat(enabled.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.YES);
        assertThat(enabled.getShowClaimantTypeNotEligibleEngland()).isEqualTo(YesOrNo.NO);
        assertThat(disabled.getClaimantTypePrivateLandlord()).isEqualTo(YesOrNo.NO);
        assertThat(disabled.getShowClaimantTypeNotEligibleEngland()).isEqualTo(YesOrNo.YES);
    }
}
