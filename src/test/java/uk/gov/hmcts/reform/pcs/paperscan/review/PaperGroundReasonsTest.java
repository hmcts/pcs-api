package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGroundReasons.Resolution;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PaperGroundReasonsTest {

    private static final PaperGrounds.Family FAMILY = PaperGrounds.Family.ASSURED_PRIVATE_LANDLORD;

    @Test
    void shouldGiveEachChosenGroundTheReasonWrittenForItsNumber() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8", "GROUND_10"), List.of(
            new GroundReason(null, "The claimants rely on grounds 8, 10 and 14."),
            new GroundReason("8", "Arrears over two months."), new GroundReason("10", "Rent unpaid."),
            new GroundReason("14", "Noise.")));

        // Then
        assertThat(resolution.byGround()).containsOnly(
            java.util.Map.entry("GROUND_8", "Arrears over two months."),
            java.util.Map.entry("GROUND_10", "Rent unpaid."));
        assertThat(resolution.leftover()).containsExactly(
            "N119 4.1, reason not for a ground: The claimants rely on grounds 8, 10 and 14.",
            "N119 4.1, reason for ground 14, which was not chosen: Noise.");
    }

    @Test
    void shouldPutAllTheReasonsOnTheFirstChosenGroundWhenNoneIsForAChosenGround() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_11", "GROUND_8"), List.of(
            new GroundReason(null, "The defendants owe rent."), new GroundReason("14", "Noise.")));

        // Then
        assertThat(resolution.byGround()).containsOnlyKeys("GROUND_11");
        assertThat(resolution.byGround().get("GROUND_11")).isEqualTo("The defendants owe rent.\n\nNoise.");
        assertThat(resolution.leftover()).isEmpty();
    }

    @Test
    void shouldPutTheWholeTextOnTheFirstChosenGroundWhenItIsNotSplit() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"),
                                                           List.of(new GroundReason(null, "Everything.")));

        // Then
        assertThat(resolution.byGround()).containsOnly(java.util.Map.entry("GROUND_8", "Everything."));
    }

    @Test
    void shouldKeepTheReasonsInTheCaseNoteWhenNoGroundIsChosenAndIgnoreBlankOnes() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of(),
                                                           List.of(new GroundReason(null, "Everything."),
                                                                   new GroundReason("8", " ")));

        // Then
        assertThat(resolution.byGround()).isEmpty();
        assertThat(resolution.leftover()).containsExactly("N119 4.1, reason for the grounds: Everything.");
        assertThat(PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"), null).byGround()).isEmpty();
    }

    @Test
    void shouldTakeTheNumberOfAGroundFromTheLabelTheOnlineClaimGivesIt() {
        assertThat(PaperGrounds.grounds(FAMILY)).filteredOn(ground -> ground.value().equals("GROUND_14A"))
            .singleElement().satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).contains("14A"));
        assertThat(PaperGrounds.grounds(PaperGrounds.Family.WALES_STANDARD))
            .filteredOn(ground -> ground.value().equals("RENT_ARREARS_S157")).singleElement()
            .satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).contains("157"));
        assertThat(PaperGrounds.grounds(FAMILY)).filteredOn(PaperGrounds.Ground::needsDescription).singleElement()
            .satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).isEmpty());
    }
}
