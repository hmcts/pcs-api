package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordRentArrearsRouteTest {

    @Test
    void shouldMakeTheClaimOneForRentArrearsWithTheOtherGroundsAsAdditionalGrounds() {
        PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
            .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_1,
                                              PrivateLandlordAssuredMandatoryGround.GROUND_8))
            .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_11,
                                                  PrivateLandlordAssuredDiscretionaryGround.GROUND_14))
            .noArrearsOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
            .noArrearsOtherGroundDescription("Unlicensed")
            .build();
        PCSCase caseData = assuredCase(grounds);

        PrivateLandlordRentArrearsRoute.applyTo(caseData);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(caseData.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds())
            .containsExactlyInAnyOrder(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8,
                                       AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11);
        assertThat(caseData.getHasOtherAdditionalGrounds()).isEqualTo(YesOrNo.YES);
        assertThat(grounds.getAdditionalMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1);
        assertThat(grounds.getAdditionalDiscretionaryGrounds())
            .containsExactly(PrivateLandlordAssuredAdditionalDiscretionaryGround.GROUND_14);
        assertThat(grounds.getAdditionalOtherGround()).containsExactly(AssuredAdditionalOtherGround.OTHER);
        assertThat(grounds.getAdditionalOtherGroundDescription()).isEqualTo("Unlicensed");
        assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.YES);
        assertThat(grounds.getNoArrearsMandatoryGrounds()).isNull();
        assertThat(grounds.getNoArrearsDiscretionaryGrounds()).isNull();
        assertThat(grounds.getNoArrearsOtherGround()).isNull();
        assertThat(grounds.getNoArrearsOtherGroundDescription()).isNull();
    }

    @Test
    void shouldAskForNoReasonsWhenOnlyRentArrearsGroundsAreChosen() {
        PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
            .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_10))
            .build();
        PCSCase caseData = assuredCase(grounds);

        PrivateLandlordRentArrearsRoute.applyTo(caseData);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(caseData.getHasOtherAdditionalGrounds()).isEqualTo(YesOrNo.NO);
        assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldLeaveTheClaimNotForRentArrearsWhenNoRentArrearsGroundIsChosen() {
        PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
            .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
            .build();
        PCSCase caseData = assuredCase(grounds);

        PrivateLandlordRentArrearsRoute.applyTo(caseData);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
        assertThat(caseData.getAssuredRentArrearsPossessionGrounds()).isNull();
        assertThat(grounds.getNoArrearsMandatoryGrounds())
            .containsExactly(PrivateLandlordAssuredMandatoryGround.GROUND_6);
    }

    @Test
    void shouldLeaveASocialLandlordsClaimAlone() {
        PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
            .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_8))
            .build();
        PCSCase caseData = assuredCase(grounds);
        caseData.setClaimantTypePrivateLandlord(YesOrNo.NO);

        PrivateLandlordRentArrearsRoute.applyTo(caseData);

        assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
    }

    private static PCSCase assuredCase(PrivateLandlordGroundsForPossession grounds) {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .claimDueToRentArrears(YesOrNo.NO)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .privateLandlordTypeOfTenancyLicence(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder().groundsForPossession(grounds).build())
            .build();
    }
}
