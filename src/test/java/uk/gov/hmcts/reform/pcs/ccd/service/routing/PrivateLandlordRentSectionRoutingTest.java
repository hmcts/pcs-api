package uk.gov.hmcts.reform.pcs.ccd.service.routing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordRentSectionRoutingTest {

    private final RentSectionRoutingService underTest = new RentSectionRoutingService(List.of(
        new AssuredTenancyRentSectionRoutingPolicy(),
        new SecureFlexibleRentSectionRoutingPolicy(),
        new IntroductoryDemotedOtherRentSectionRoutingPolicy(),
        new RegulatedTenancyRentSectionRoutingPolicy()));

    @Test
    void shouldHaveAPolicyForEveryEnglandTenancyType() {
        Arrays.stream(CombinedLicenceType.values())
            .filter(type -> type != CombinedLicenceType.SECURE_CONTRACT
                && type != CombinedLicenceType.STANDARD_CONTRACT)
            .forEach(type -> assertThat(
                List.of(new AssuredTenancyRentSectionRoutingPolicy(), new SecureFlexibleRentSectionRoutingPolicy(),
                        new IntroductoryDemotedOtherRentSectionRoutingPolicy(),
                        new RegulatedTenancyRentSectionRoutingPolicy()))
                .filteredOn(policy -> policy.supports(type))
                .hasSize(1));
    }

    @ParameterizedTest
    @CsvSource({
        "REGULATED_GROUND_1, YES, YES",
        "REGULATED_GROUND_1, NO, NO",
        "REGULATED_GROUND_2, YES, NO"
    })
    void shouldShowTheRentPagesForARegulatedTenancyOnlyWhenGround1IsForRentOwed(
        PrivateLandlordRegulatedDiscretionaryGround ground, VerticalYesNo owedRent, YesOrNo expected) {
        PCSCase caseData = privateLandlordCase(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY,
                                               PrivateLandlordGroundsForPossession.builder()
                                                   .regulatedDiscretionaryGrounds(Set.of(ground))
                                                   .regulatedMandatoryGrounds(
                                                       Set.of(PrivateLandlordRegulatedMandatoryGround.OTHERS))
                                                   .regulatedOwedRent(owedRent)
                                                   .build());

        assertThat(underTest.shouldShowRentSection(caseData)).isEqualTo(expected);
    }

    @Test
    void shouldShowTheRentPagesForAPrivateLandlordsAssuredRentArrearsGroundWithoutRentArrearsFirst() {
        PCSCase caseData = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                               PrivateLandlordGroundsForPossession.builder()
                                                   .noArrearsDiscretionaryGrounds(Set.of(
                                                       PrivateLandlordAssuredDiscretionaryGround.GROUND_11))
                                                   .build());
        caseData.setClaimDueToRentArrears(YesOrNo.NO);

        assertThat(underTest.shouldShowRentSection(caseData)).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldNotShowTheRentPagesForAPrivateLandlordsAssuredGroundThatIsNotForRent() {
        PCSCase caseData = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                               PrivateLandlordGroundsForPossession.builder()
                                                   .noArrearsMandatoryGrounds(Set.of(
                                                       PrivateLandlordAssuredMandatoryGround.GROUND_6))
                                                   .build());
        caseData.setClaimDueToRentArrears(YesOrNo.NO);
        caseData.setNoRentArrearsGroundsOptions(new AssuredNoArrearsPossessionGrounds());

        assertThat(underTest.shouldShowRentSection(caseData)).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldIgnoreTheSocialLandlordRentArrearsGroundsOfAPrivateLandlordClaim() {
        PCSCase caseData = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                               PrivateLandlordGroundsForPossession.builder()
                                                   .noArrearsMandatoryGrounds(Set.of(
                                                       PrivateLandlordAssuredMandatoryGround.GROUND_6))
                                                   .build());
        caseData.setClaimDueToRentArrears(YesOrNo.NO);
        caseData.setNoRentArrearsGroundsOptions(AssuredNoArrearsPossessionGrounds.builder()
            .mandatoryGrounds(Set.of(AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8))
            .build());

        assertThat(underTest.shouldShowRentSection(caseData)).isEqualTo(YesOrNo.NO);
    }

    @ParameterizedTest
    @CsvSource({"EXCLUDED_TENANCY, RENT_ARREARS, YES", "EXCLUDED_TENANCY, ANTI_SOCIAL, NO",
        "OTHER, RENT_ARREARS, YES"})
    void shouldShowTheRentPagesForAnExcludedOrOtherTenancyWithRentArrears(
        PrivateLandlordTenancyLicenceType tenancyType, IntroductoryDemotedOrOtherGrounds ground, YesOrNo expected) {
        PCSCase caseData = privateLandlordCase(tenancyType, null);
        caseData.setIntroductoryDemotedOrOtherGroundsForPossession(
            IntroductoryDemotedOtherGroundsForPossession.builder()
                .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                .introductoryDemotedOrOtherGrounds(Set.of(ground))
                .build());

        assertThat(underTest.shouldShowRentSection(caseData)).isEqualTo(expected);
    }

    private static PCSCase privateLandlordCase(PrivateLandlordTenancyLicenceType tenancyType,
                                               PrivateLandlordGroundsForPossession grounds) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(tenancyType)
                                       .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder().groundsForPossession(grounds).build())
            .build();
    }

}
