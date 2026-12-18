package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;

import static org.assertj.core.api.Assertions.assertThat;

class GroundsKeyMapperTest {

    @Test
    void shouldMapKnownGroundCodeToTypeKey() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.ASSURED_DISCRETIONARY, "RENT_ARREARS_GROUND10", CombinedLicenceType.ASSURED_TENANCY))
            .contains("AAA3-grounds-038");
    }

    @Test
    void shouldMapIntroductoryOtherJourneyByTenancyTypeOnly() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.OTHER))
            .contains("AAA3-grounds-010");
        // Not an OTHER tenancy -> not in the crosswalk -> no key
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.INTRODUCTORY_TENANCY))
            .isEmpty();
    }

    @Test
    void shouldReturnEmptyForUnmappedGround() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.ASSURED_MANDATORY, "HOLIDAY_LET_GROUND3",
            CombinedLicenceType.ASSURED_TENANCY))
            .isEmpty();
    }

    @Test
    void shouldGiveBothSubGroundsForGroundOneWithArrearsAndBreach() {
        assertThat(GroundsKeyMapper.subGroundKeys(
            ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY, "RENT_ARREARS_OR_BREACH_OF_TENANCY", true, true))
            .containsExactlyInAnyOrder("AAA3-sub-grounds-001", "AAA3-sub-grounds-002");
    }

    @Test
    void shouldGiveOnlyArrearsSubGroundWhenNoBreachReason() {
        assertThat(GroundsKeyMapper.subGroundKeys(
            ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY, "RENT_ARREARS_OR_BREACH_OF_TENANCY", true, false))
            .containsExactly("AAA3-sub-grounds-001");
    }

    @Test
    void shouldGiveNoSubGroundsForOtherGrounds() {
        assertThat(GroundsKeyMapper.subGroundKeys(
            ClaimGroundCategory.ASSURED_DISCRETIONARY, "RENT_ARREARS_GROUND10", true, true)).isEmpty();
    }

    @Test
    void shouldMapPrivateLandlordGroundToTypeKey() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_8", CombinedLicenceType.ASSURED_TENANCY))
            .contains("AAA3-grounds-004");
    }

    @Test
    void shouldGiveAnAntisocialConditionItsParentTypeAndItsOwnSubGround() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL, "S84A_CONDITION_3", CombinedLicenceType.SECURE_TENANCY))
            .contains("AAA3-grounds-036");
        assertThat(GroundsKeyMapper.subGroundKeys(
            ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL, "S84A_CONDITION_3", false, true))
            .containsExactly("AAA3-sub-grounds-005");
    }

    @Test
    void shouldGiveAnEstateManagementGroundItsParentTypeAndItsOwnSubGround() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT, "BUILDING_WORKS",
            CombinedLicenceType.STANDARD_CONTRACT))
            .contains("AAA3-grounds-050");
        assertThat(GroundsKeyMapper.subGroundKeys(
            ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT, "OTHER_ESTATE_MANAGEMENT_REASONS", false, true))
            .containsExactly("AAA3-sub-grounds-016");
    }
}
