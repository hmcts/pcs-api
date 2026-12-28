package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGroundReasons.Resolution;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PaperGroundReasonsTest {

    private static final PaperGrounds.Family FAMILY = PaperGrounds.Family.ASSURED_PRIVATE_LANDLORD;

    @Test
    void shouldPutEachReasonOnTheChosenGroundItIsKeyedBy() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8", "GROUND_10"), List.of(
            new GroundReason("GROUND_8", "Arrears over two months."), new GroundReason("GROUND_10", "Rent unpaid.")),
                                                           null);

        // Then
        assertThat(resolution.byGround()).containsOnly(Map.entry("GROUND_8", "Arrears over two months."),
                                                       Map.entry("GROUND_10", "Rent unpaid."));
        assertThat(resolution.leftover()).isEmpty();
    }

    @Test
    void shouldGiveTwoChosenGroundsThatShareANumberOnlyTheirOwnReason() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(
            PaperGrounds.Family.SECURE_OR_FLEXIBLE, List.of("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY"),
            List.of(new GroundReason("SECURE_RENT_ARREARS", "Rent is owed."),
                    new GroundReason("SECURE_BREACH_OF_TENANCY", "A pet was kept.")), null);

        // Then
        assertThat(resolution.byGround()).containsOnly(Map.entry("SECURE_RENT_ARREARS", "Rent is owed."),
                                                       Map.entry("SECURE_BREACH_OF_TENANCY", "A pet was kept."));
    }

    @Test
    void shouldNeverFallBackToTheFirstChosenGroundWhenTheOnlyGroundHasNoReason() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"), List.of(),
                                                           List.of("Ground 14: Noise."));

        // Then
        assertThat(resolution.byGround()).isEmpty();
        assertThat(resolution.leftover()).containsExactly("N119 4.1, reason not for a ground: Ground 14: Noise.");
    }

    @Test
    void shouldKeepReasonsForGroundsThatAreNotChosenAndTheOnesKeptApartInTheCaseNote() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"), List.of(
            new GroundReason("GROUND_8", "Arrears."), new GroundReason("GROUND_14", "Noise."),
            new GroundReason("GROUND_10", " ")), List.of("The claimants rely on grounds 8 and 14.", " "));

        // Then
        assertThat(resolution.byGround()).containsOnly(Map.entry("GROUND_8", "Arrears."));
        assertThat(resolution.leftover()).containsExactly(
            "N119 4.1, reason not for a ground: The claimants rely on grounds 8 and 14.",
            "N119 4.1, reason for ground " + PaperGroundReasons.labelOf(FAMILY, "GROUND_14")
                + ", which was not chosen: Noise.");
    }

    @Test
    void shouldCountALineBreakAsOneCharacter() {
        assertThat(PaperGroundReasons.length("a\r\nb\r\nc")).isEqualTo(5);
        assertThat(PaperGroundReasons.length(null)).isZero();
        assertThat(PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"),
                                              List.of(new GroundReason("GROUND_8", "a\r\nb")), null).byGround())
            .containsOnly(Map.entry("GROUND_8", "a\nb"));
    }

    @Test
    void shouldTakeTheNumberOfAGroundFromTheLabelTheOnlineClaimGivesIt() {
        assertThat(PaperGrounds.grounds(FAMILY)).filteredOn(ground -> ground.value().equals("GROUND_14A"))
            .singleElement().satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).contains("14A"));
        assertThat(PaperGrounds.grounds(PaperGrounds.Family.WALES_STANDARD))
            .filteredOn(ground -> ground.value().equals("RENT_ARREARS_S157")).singleElement()
            .satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).contains("157"));
        assertThat(PaperGrounds.grounds(PaperGrounds.Family.WALES_STANDARD))
            .filteredOn(ground -> ground.value().equals("BUILDING_WORKS")).singleElement()
            .satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).contains("A"));
        assertThat(PaperGrounds.grounds(FAMILY)).filteredOn(PaperGrounds.Ground::needsDescription).singleElement()
            .satisfies(ground -> assertThat(PaperGroundReasons.number(ground)).isEmpty());
    }

    @Test
    void shouldKeyReasonsWrittenForNumbersByTheChosenGroundsOnce() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of("GROUND_8", "GROUND_10"),
            new GroundReason(null, "The claimants rely on grounds 8, 10 and 14."),
            new GroundReason("8", "Arrears over two months."), new GroundReason("10", "Rent unpaid."),
            new GroundReason("14", "Noise."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).containsExactly(
            new GroundReason("GROUND_8", "Arrears over two months."), new GroundReason("GROUND_10", "Rent unpaid."));
        assertThat(particulars.unassignedReasons()).containsExactly(
            "The claimants rely on grounds 8, 10 and 14.", "Ground 14: Noise.");
    }

    @Test
    void shouldPutAllTheReasonsOnTheFirstChosenGroundWhenNoneIsForAChosenGround() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of("GROUND_11", "GROUND_8"),
            new GroundReason(null, "The defendants owe rent."), new GroundReason("14", "Noise."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).containsExactly(
            new GroundReason("GROUND_11", "The defendants owe rent.\n\nNoise."));
        assertThat(particulars.unassignedReasons()).isEmpty();
    }

    @Test
    void shouldKeyAReasonForALetteredWalesGround() {
        // Given
        PaperClaimReviewRequest base = withReasons(List.of("BUILDING_WORKS", "RENT_ARREARS_S157"),
            new GroundReason("A", "The building is to be rebuilt."), new GroundReason("157", "Rent is owed."));
        PaperClaimReviewRequest answers = new PaperClaimReviewRequest(
            base.propertyAddress(), "WALES", base.claimant(), null, "COMMUNITY_LANDLORD", base.defendants(),
            new PaperClaimReviewRequest.Tenancy(null, null, "STANDARD_CONTRACT", null, "2023-09-01"), base.rent(),
            base.dailyRate(), base.arrearsTotal(), base.grounds(), null, base.fees(), base.statementOfTruth(), null,
            null, base.particulars());

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).containsExactlyInAnyOrder(
            new GroundReason("BUILDING_WORKS", "The building is to be rebuilt."),
            new GroundReason("RENT_ARREARS_S157", "Rent is owed."));
    }

    @Test
    void shouldKeepReasonsThatAreKeyedByGroundAsTheyAre() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of("GROUND_8"), new GroundReason("GROUND_8", "Arrears."));

        // When / Then
        assertThat(PaperGroundReasons.keyed(answers)).isSameAs(answers);
    }

    @Test
    void shouldKeepReasonsForNoGroundWhenNoGroundIsChosen() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of(), new GroundReason("8", "Arrears."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).isEmpty();
        assertThat(particulars.unassignedReasons()).containsExactly("Ground 8: Arrears.");
    }

    @Test
    void shouldLeaveReasonsAsWrittenWhileTheGroundsThatApplyAreNotKnown() {
        // Given
        PaperClaimReviewRequest known = withReasons(null, new GroundReason("8", "Arrears."));
        PaperClaimReviewRequest answers = new PaperClaimReviewRequest(
            known.propertyAddress(), known.legislativeCountry(), known.claimant(), null, null, known.defendants(),
            known.tenancy(), known.rent(), known.dailyRate(), known.arrearsTotal(), null, null, known.fees(),
            known.statementOfTruth(), null, null, known.particulars());

        // When / Then
        assertThat(PaperGroundReasons.keyed(answers, Set.of(), List.of("8"))).isSameAs(answers);
    }

    @Test
    void shouldChooseTheGroundsNamedByTheReasonsWhenTheAnswersHaveNone() {
        // Given
        PaperClaimReviewRequest answers = withReasons(null, new GroundReason("8", "Arrears."),
                                                      new GroundReason("10", "Rent."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers, Set.of(N5Ground.RENT_ARREARS),
                                                           List.of("8", "10", "11")).particulars();

        // Then
        assertThat(particulars.groundReasons()).extracting(GroundReason::ground)
            .containsExactlyInAnyOrder("GROUND_8", "GROUND_10");
        assertThat(particulars.unassignedReasons()).isEmpty();
    }

    @Test
    void shouldPreselectTheGroundsNamedByNumberAndTheOnesAnN5TickMeans() {
        assertThat(PaperGrounds.preselected(FAMILY, Set.of(N5Ground.RENT_ARREARS), List.of("8", "10", "11")))
            .containsExactlyInAnyOrder("GROUND_8", "GROUND_10", "GROUND_11");
        assertThat(PaperGrounds.preselected(FAMILY, Set.of(N5Ground.OTHER_BREACH_OF_TENANCY), List.of("8")))
            .containsExactlyInAnyOrder("GROUND_12", "GROUND_8");
        assertThat(PaperGrounds.preselected(PaperGrounds.Family.SECURE_OR_FLEXIBLE, Set.of(N5Ground.RENT_ARREARS),
                                            List.of("1"))).containsExactly("SECURE_RENT_ARREARS");
        assertThat(PaperGrounds.preselected(PaperGrounds.Family.SECURE_OR_FLEXIBLE, Set.of(), List.of("1")))
            .containsExactlyInAnyOrder("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY");
    }

    private static PaperClaimReviewRequest withReasons(List<String> grounds, GroundReason... reasons) {
        PaperClaimReviewRequest base = PaperScanFixtures.validAnswers();
        return new PaperClaimReviewRequest(
            base.propertyAddress(), base.legislativeCountry(), base.claimant(), null, base.claimantType(),
            base.defendants(), base.tenancy(), base.rent(), base.dailyRate(), base.arrearsTotal(), grounds, null,
            base.fees(), base.statementOfTruth(), null, null,
            new Particulars(List.of(reasons), null, null, null, null, null, null, null));
    }

    @Test
    void shouldGiveASharedNumbersReasonOnlyToTheFirstChosenGroundOfEachSharedRow() {
        // Given
        PaperClaimReviewRequest base = withReasons(List.of("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY"),
                                                   new GroundReason("1", "Rent is owed and a pet was kept."));
        PaperClaimReviewRequest answers = new PaperClaimReviewRequest(
            base.propertyAddress(), base.legislativeCountry(), base.claimant(), null, base.claimantType(),
            base.defendants(), new PaperClaimReviewRequest.Tenancy("SECURE_TENANCY", null, null, null, "2019-03-01"),
            base.rent(), base.dailyRate(), base.arrearsTotal(), base.grounds(), null, base.fees(),
            base.statementOfTruth(), null, null, base.particulars());
        assertThat(PaperGroundReasons.family(answers)).contains(PaperGrounds.Family.SECURE_OR_FLEXIBLE);

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();
        // Then
        assertThat(particulars.groundReasons()).containsExactly(
            new GroundReason("SECURE_RENT_ARREARS", "Rent is owed and a pet was kept."));
        assertThat(PaperGroundReasons.resolve(PaperGroundReasons.keyed(answers)).byGround())
            .containsOnly(Map.entry("SECURE_RENT_ARREARS", "Rent is owed and a pet was kept."));
    }

    @Test
    void shouldJoinTheSameTextOfOneGroundOnlyOnce() {
        // When
        Resolution resolution = PaperGroundReasons.resolve(FAMILY, List.of("GROUND_8"), List.of(
            new GroundReason("GROUND_8", "Arrears."), new GroundReason("GROUND_8", "Arrears."),
            new GroundReason("GROUND_8", "More arrears.")), null);

        // Then
        assertThat(resolution.byGround()).containsOnly(Map.entry("GROUND_8", "Arrears.\n\nMore arrears."));
    }

    @Test
    void shouldKeepTheGroundsAlreadyKeyedByValueAndConvertOnlyTheOthersInAMixedList() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of("GROUND_8", "GROUND_10", "GROUND_11"),
            new GroundReason("GROUND_8", "Arrears."), new GroundReason("10", "Rent unpaid."),
            new GroundReason(null, "The claimants rely on grounds 8, 10 and 14."),
            new GroundReason("14", "Noise."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).containsExactly(
            new GroundReason("GROUND_8", "Arrears."), new GroundReason("GROUND_10", "Rent unpaid."));
        assertThat(particulars.unassignedReasons()).containsExactly(
            "The claimants rely on grounds 8, 10 and 14.", "Ground 14: Noise.");
    }

    @Test
    void shouldNotPutTheFirstChosenGroundsFallbackOverAReasonAlreadyKeyedByValue() {
        // Given
        PaperClaimReviewRequest answers = withReasons(List.of("GROUND_11", "GROUND_8"),
            new GroundReason("GROUND_8", "Arrears."), new GroundReason("14", "Noise."));

        // When
        Particulars particulars = PaperGroundReasons.keyed(answers).particulars();

        // Then
        assertThat(particulars.groundReasons()).containsExactly(new GroundReason("GROUND_8", "Arrears."));
        assertThat(particulars.unassignedReasons()).containsExactly("Ground 14: Noise.");
    }

}
