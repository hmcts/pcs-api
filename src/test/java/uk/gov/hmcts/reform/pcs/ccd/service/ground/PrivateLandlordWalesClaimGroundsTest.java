package uk.gov.hmcts.reform.pcs.ccd.service.ground;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.SecureWalesRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.wales.StandardOrOtherWalesRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class PrivateLandlordWalesClaimGroundsTest {

    @Test
    void shouldFileAPrivateLandlordsStandardContractGroundsWithOthers() {
        PCSCase pcsCase = walesCase(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        pcsCase.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157,
                                                        PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .privateLandlordOtherGroundsDetails("Company let")
            .build());

        assertThat(new WalesStandardClaimGroundService().createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getDescription,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactlyInAnyOrder(
                tuple(ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY, "RENT_ARREARS_S157", null, true),
                tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER", "Company let", false));
    }

    @Test
    void shouldFileAPrivateLandlordsSecureContractGroundsWithOthers() {
        PCSCase pcsCase = walesCase(OccupationLicenceTypeWales.SECURE_CONTRACT);
        pcsCase.setSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .privateLandlordOtherGroundsDetails("Company let")
            .build());

        assertThat(new WalesSecureClaimGroundService().createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getDescription)
            .containsExactly(tuple(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER, "OTHER", "Company let"));
    }

    @Test
    void shouldFileAPrivateLandlordsOtherContractGroundsAsTheShortListWithAReasonEachButRentArrears() {
        PCSCase pcsCase = walesCase(OccupationLicenceTypeWales.OTHER);
        pcsCase.privateLandlordClaim().setPrivateLandlordOtherContractGroundsWales(Set.of(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS, IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY));
        pcsCase.privateLandlordClaim().setPrivateLandlordOtherContractReasonsWales(
            IntroductoryDemotedOtherGroundReason.builder().breachOfTheTenancyGround("Sublet").build());

        assertThat(new WalesStandardClaimGroundService().createClaimGroundEntities(pcsCase))
            .extracting(ClaimGroundEntity::getCategory, ClaimGroundEntity::getCode, ClaimGroundEntity::getReason,
                        ClaimGroundEntity::getIsRentArrears)
            .containsExactly(
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "RENT_ARREARS", null, true),
                tuple(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "BREACH_OF_THE_TENANCY", "Sublet", false));
    }

    @Test
    void shouldShowTheRentPagesForAPrivateLandlordsOtherContractWithRentArrears() {
        PCSCase pcsCase = walesCase(OccupationLicenceTypeWales.OTHER);
        pcsCase.privateLandlordClaim().setShowPrivateLandlordOtherContractGroundsWales(YesOrNo.YES);
        pcsCase.privateLandlordClaim().setPrivateLandlordOtherContractGroundsWales(
            Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));

        assertThat(new StandardOrOtherWalesRentSectionRoutingPolicy().shouldShowRentSection(pcsCase))
            .isEqualTo(YesOrNo.YES);

        pcsCase.privateLandlordClaim().setPrivateLandlordOtherContractGroundsWales(
            Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL));
        assertThat(new StandardOrOtherWalesRentSectionRoutingPolicy().shouldShowRentSection(pcsCase))
            .isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldShowTheRentPagesFromAPrivateLandlordsDiscretionaryGrounds() {
        PCSCase standard = walesCase(OccupationLicenceTypeWales.STANDARD_CONTRACT);
        standard.setGroundsForPossessionWales(GroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.RENT_ARREARS_S157))
            .build());
        PCSCase secure = walesCase(OccupationLicenceTypeWales.SECURE_CONTRACT);
        secure.setSecureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
            .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.OTHERS))
            .build());

        assertThat(new StandardOrOtherWalesRentSectionRoutingPolicy().shouldShowRentSection(standard))
            .isEqualTo(YesOrNo.YES);
        assertThat(new SecureWalesRentSectionRoutingPolicy().shouldShowRentSection(secure)).isEqualTo(YesOrNo.NO);
    }

    private static PCSCase walesCase(OccupationLicenceTypeWales contractType) {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(contractType).build())
            .groundsReasonsWales(new GroundsReasonsWales())
            .privateLandlordClaim(new PrivateLandlordClaim())
            .build();
    }

}
