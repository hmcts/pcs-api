package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesSecureClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesStandardClaimGroundService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ClaimGroundServicePrivateLandlordTest {

    private final ClaimGroundService underTest = new ClaimGroundService(
        new WalesSecureClaimGroundService(), new WalesStandardClaimGroundService(),
        new PrivateLandlordClaimGroundService());

    @Test
    void shouldFileAPrivateLandlordsRentArrearsAndAdditionalGroundsUnderThePrivateLandlordCategories() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                              PrivateLandlordGroundsForPossession.builder()
            .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A))
            .additionalDiscretionaryGrounds(Set.of(PrivateLandlordAssuredAdditionalDiscretionaryGround.GROUND_18))
            .additionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
            .additionalOtherGroundDescription("Unlicensed HMO")
            .build());
        pcsCase.setClaimDueToRentArrears(YesOrNo.YES);
        pcsCase.setHasOtherAdditionalGrounds(YesOrNo.YES);
        pcsCase.setAssuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
            .rentArrearsGrounds(Set.of(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8,
                                       AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11))
            .build());
        pcsCase.privateLandlordClaim().setAssuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder()
            .ground1A("Selling the house").ground18("Support ended").otherGrounds("Licence refused").build());

        List<ClaimGroundEntity> grounds = underTest.createClaimGroundEntities(pcsCase);

        assertThat(grounds)
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getDescription, ClaimGroundEntity::getIsRentArrears)
            .containsExactly(
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_1A", "Selling the house",
                      null, false),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_8", null, null, true),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_DISCRETIONARY, "GROUND_11", null, null, true),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_DISCRETIONARY, "GROUND_18", "Support ended",
                      null, false),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER", "Licence refused",
                      "Unlicensed HMO", false));
    }

    @Test
    void shouldIgnoreAdditionalGroundsAnsweredNo() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                              PrivateLandlordGroundsForPossession.builder()
            .additionalMandatoryGrounds(Set.of(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1A))
            .build());
        pcsCase.setClaimDueToRentArrears(YesOrNo.YES);
        pcsCase.setHasOtherAdditionalGrounds(YesOrNo.NO);
        pcsCase.setAssuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
            .rentArrearsGrounds(Set.of(AssuredRentArrearsGround.RENT_ARREARS_GROUND10))
            .build());

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCode)
            .containsExactly("GROUND_10");
    }

    @Test
    void shouldFileAPrivateLandlordsNoRentArrearsGrounds() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.ASSURED_TENANCY,
                                              PrivateLandlordGroundsForPossession.builder()
            .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6,
                                              PrivateLandlordAssuredMandatoryGround.GROUND_8))
            .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_14))
            .build());
        pcsCase.setClaimDueToRentArrears(YesOrNo.NO);
        pcsCase.privateLandlordClaim().setAssuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder()
            .ground6("Planning permission granted").ground14("Noise").build());

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getReason, ClaimGroundEntity::getIsRentArrears)
            .containsExactly(tuple("GROUND_6", "Planning permission granted", false),
                             tuple("GROUND_8", null, true),
                             tuple("GROUND_14", "Noise", false));
    }

    @Test
    void shouldKeepTheSocialLandlordsAssuredGroundsAsTheyAre() {
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.NO)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.NO)
            .noRentArrearsGroundsOptions(AssuredNoArrearsPossessionGrounds.builder()
                .mandatoryGrounds(Set.of(AssuredMandatoryGround.HOLIDAY_LET_GROUND3))
                .build())
            .noRentArrearsGroundsReasons(NoRentArrearsGroundsReasons.builder().holidayLet("Let for holidays").build())
            .build();

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason)
            .containsExactly(tuple(ClaimGroundCategory.ASSURED_MANDATORY, "HOLIDAY_LET_GROUND3",
                                   "Let for holidays"));
    }

    @Test
    void shouldFileARegulatedTenancysGroundsWithGround1ForRentArrearsOnlyWhenRentIsOwed() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY,
                                              PrivateLandlordGroundsForPossession.builder()
            .regulatedMandatoryGrounds(Set.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13,
                                              PrivateLandlordRegulatedMandatoryGround.OTHERS))
            .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
            .regulatedOtherGroundDescription("Another reason")
            .regulatedOwedRent(VerticalYesNo.YES)
            .build());
        pcsCase.privateLandlordClaim().setRegulatedGroundReasons(PrivateLandlordRegulatedGroundReasons.builder()
            .ground13("Let as a holiday home").ground1("Rent unpaid since March").build());

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getDescription, ClaimGroundEntity::getIsRentArrears)
            .containsExactly(
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY, "REGULATED_GROUND_13",
                      "Let as a holiday home", null, false),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY, "REGULATED_GROUND_1",
                      "Rent unpaid since March", null, true),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER", null, "Another reason", false));
    }

    @Test
    void shouldFileRegulatedGround1WithoutRentArrearsWhenNoRentIsOwed() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.REGULATED_TENANCY,
                                              PrivateLandlordGroundsForPossession.builder()
            .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
            .regulatedOwedRent(VerticalYesNo.NO)
            .build());

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getIsRentArrears)
            .containsExactly(false);
    }

    @Test
    void shouldFileAnExcludedTenancysGroundsAsTheShortListDoes() {
        PCSCase pcsCase = privateLandlordCase(PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY, null);
        pcsCase.setIntroductoryDemotedOrOtherGroundsForPossession(IntroductoryDemotedOtherGroundsForPossession.builder()
            .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
            .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS))
            .build());
        pcsCase.setIntroductoryDemotedOtherGroundReason(new IntroductoryDemotedOtherGroundReason());

        assertThat(underTest.createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getIsRentArrears)
            .containsExactly(tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "RENT_ARREARS", true));
    }

    private static PCSCase privateLandlordCase(PrivateLandlordTenancyLicenceType tenancyType,
                                               PrivateLandlordGroundsForPossession grounds) {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(tenancyType)
                                       .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder().groundsForPossession(grounds).build())
            .build();
    }

}
