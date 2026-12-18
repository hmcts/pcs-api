package uk.gov.hmcts.reform.pcs.ccd.entity;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ClaimGroundEntityTest {

    @Test
    void shouldReadTheGroundFromItsKeys() {
        // The legacy code says otherwise, so this proves the key wins
        ClaimGroundEntity ground = ground(ClaimGroundCategory.ASSURED_DISCRETIONARY, "RENT_ARREARS_GROUND11",
                                          "AAA3-grounds-038", Set.of());

        assertThat(ground.getCategory()).isEqualTo(ClaimGroundCategory.ASSURED_DISCRETIONARY);
        assertThat(ground.getCode()).isEqualTo("RENT_ARREARS_GROUND10");
    }

    @Test
    void shouldReadASection84AConditionFromItsSubGround() {
        ClaimGroundEntity ground = ground(ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL, "S84A_CONDITION_1",
                                          "AAA3-grounds-036", Set.of("AAA3-sub-grounds-007"));

        assertThat(ground.getCode()).isEqualTo("S84A_CONDITION_5");
    }

    @Test
    void shouldFallBackToTheLegacyColumnsWhenThereIsNoKey() {
        ClaimGroundEntity ground = ground(ClaimGroundCategory.ASSURED_MANDATORY, "HOLIDAY_LET_GROUND3", null, Set.of());

        assertThat(ground.getCategory()).isEqualTo(ClaimGroundCategory.ASSURED_MANDATORY);
        assertThat(ground.getCode()).isEqualTo("HOLIDAY_LET_GROUND3");
    }

    @Test
    void shouldFallBackToTheLegacyColumnsWhenTheKeyIsShared() {
        ClaimGroundEntity ground = ground(ClaimGroundCategory.WALES_SECURE_DISCRETIONARY,
                                          "ANTISOCIAL_BEHAVIOUR_S157", "AAA3-grounds-051", Set.of());

        assertThat(ground.getCode()).isEqualTo("ANTISOCIAL_BEHAVIOUR_S157");
    }

    private static ClaimGroundEntity ground(ClaimGroundCategory category, String code, String typeKey,
                                            Set<String> subGroundKeys) {
        return ClaimGroundEntity.builder()
            .category(category)
            .code(code)
            .groundsTypeKey(typeKey)
            .groundsSubtypeKeys(subGroundKeys)
            .build();
    }
}
