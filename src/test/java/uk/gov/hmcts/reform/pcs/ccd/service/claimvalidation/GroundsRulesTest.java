package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GroundsRulesTest {

    @Test
    void shouldFindAGroundInAnyList() {
        assertThat(GroundsRules.hasAtLeastOneGround(null, Set.of(), List.of("GROUND_1"))).isTrue();
        assertThat(GroundsRules.hasAtLeastOneGround(null, Set.of())).isFalse();
    }

    @Test
    void shouldNeedAWalesGroundAndAnEstateManagementGroundWithSection160() {
        assertThat(GroundsRules.walesGrounds(false, true, Set.of()))
            .containsExactly(FieldProblem.required("grounds"));
        assertThat(GroundsRules.walesGrounds(true, true, Set.of()))
            .containsExactly(FieldProblem.required("estateManagementGrounds"));
        assertThat(GroundsRules.walesGrounds(true, true, Set.of("BUILDING_WORKS"))).isEmpty();
        assertThat(GroundsRules.walesGrounds(true, false, null)).isEmpty();
    }

    @Test
    void shouldNeedTheDetailsOfAnOtherGroundOnlyWhenItIsChosen() {
        assertThat(GroundsRules.otherGroundDetails("details", true, " "))
            .containsExactly(FieldProblem.required("details"));
        assertThat(GroundsRules.otherGroundDetails("details", false, null)).isEmpty();
        assertThat(GroundsRules.otherGroundDetails("details", false, "x".repeat(501)))
            .containsExactly(FieldProblem.tooLong("details"));
    }

    @Test
    void shouldNeedAReasonOfAtMostFiveHundredCharacters() {
        assertThat(GroundsRules.reason("reason", null)).containsExactly(FieldProblem.required("reason"));
        assertThat(GroundsRules.reason("reason", "x".repeat(501))).containsExactly(FieldProblem.tooLong("reason"));
        assertThat(GroundsRules.reason("reason", "x".repeat(500))).isEmpty();
    }
}
