package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.service.refdata.GroundsKeyMapper.GroundRef;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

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
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.INTRODUCTORY_TENANCY))
            .contains("AAA3-grounds-049");
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS, "NO_GROUNDS",
            CombinedLicenceType.DEMOTED_TENANCY))
            .contains("AAA3-grounds-048");
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER, "ANTI_SOCIAL", CombinedLicenceType.EXCLUDED_TENANCY))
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
            .contains("AAA3-grounds-001");
    }

    @Test
    void shouldLeaveTheWalesSecureContractSection170GroundWithoutAKey() {
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.WALES_SECURE_MANDATORY, "FAILURE_TO_GIVE_UP_POSSESSION_S170",
            CombinedLicenceType.SECURE_CONTRACT))
            .isEmpty();
        assertThat(GroundsKeyMapper.groundsTypeKey(
            ClaimGroundCategory.WALES_STANDARD_OTHER_MANDATORY, "CONVERTED_FIXED_TERM_SCH12_25B2",
            CombinedLicenceType.STANDARD_CONTRACT))
            .contains("AAA3-grounds-059");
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

    @Test
    void shouldReadEveryKeyedGroundBackAsItselfExceptTheSection157Grounds() {
        List<GroundRef> unreadable = new ArrayList<>();
        for (GroundRef ground : GroundsKeyMapper.groundsWithKeys()) {
            String typeKey = GroundsKeyMapper.groundsTypeKey(ground.category(), ground.code(), null).orElseThrow();
            Set<String> subGrounds = GroundsKeyMapper.subGroundKeys(ground.category(), ground.code(), false, false);

            GroundsKeyMapper.groundFor(typeKey, () -> subGrounds, ground.category()).ifPresentOrElse(
                readBack -> assertThat(readBack).as("%s %s", ground.category(), ground.code()).isEqualTo(ground),
                () -> unreadable.add(ground));
        }

        // The three section 157 grounds share 051 on both Wales journeys, so they fall back to the legacy code
        assertThat(unreadable).extracting(GroundRef::code).containsExactlyInAnyOrder(
            "RENT_ARREARS_S157", "ANTISOCIAL_BEHAVIOUR_S157", "OTHER_BREACH_OF_CONTRACT_S157",
            "RENT_ARREARS_S157", "ANTISOCIAL_BEHAVIOUR_S157", "OTHER_BREACH_OF_CONTRACT_S157");
    }

    @Test
    void shouldReadAKeySharedAcrossJourneysAsTheGroundInItsOwnJourney() {
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-001", Set::of, ClaimGroundCategory.ASSURED_MANDATORY))
            .contains(new GroundRef(ClaimGroundCategory.ASSURED_MANDATORY, "SERIOUS_RENT_ARREARS_GROUND8"));
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-001", Set::of,
                                              ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY))
            .contains(new GroundRef(ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY, "GROUND_8"));
    }

    @Test
    void shouldNotReadAKeySharedWithinAJourney() {
        // Rent arrears, antisocial behaviour and other breach of contract (section 157) all save 051
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-051", Set::of,
                                              ClaimGroundCategory.WALES_SECURE_DISCRETIONARY)).isEmpty();
    }

    @Test
    void shouldNotReadATenancyTypeKey() {
        // Every ground on an introductory tenancy claim saves 049
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-049", Set::of,
                                              ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER)).isEmpty();
    }

    @Test
    void shouldReadAnAntisocialConditionFromItsSubGround() {
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-036", () -> Set.of("AAA3-sub-grounds-005"),
                                              ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL))
            .contains(new GroundRef(ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL, "S84A_CONDITION_3"));
    }

    @Test
    void shouldReadTheSection160GroundFromItsKeyWithoutASubGround() {
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-050", Set::of,
                                              ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY))
            .contains(new GroundRef(ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY,
                                    "ESTATE_MANAGEMENT_GROUNDS_S160"));
    }

    @Test
    void shouldNotReadAGroundFromAnotherJourney() {
        assertThat(GroundsKeyMapper.groundFor("AAA3-grounds-038", Set::of,
                                              ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY)).isEmpty();
    }

    @Test
    void shouldNotReadAGroundWithoutAKeyOrWithAnUnknownKey() {
        assertThat(GroundsKeyMapper.groundFor(null, Set::of, ClaimGroundCategory.ASSURED_MANDATORY)).isEmpty();
        assertThat(GroundsKeyMapper.groundFor("UNKNOWN", Set::of, ClaimGroundCategory.ASSURED_MANDATORY)).isEmpty();
    }
}
