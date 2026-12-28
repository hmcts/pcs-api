package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.GroundReasonsReading.Entry;

import static org.assertj.core.api.Assertions.assertThat;

class GroundReasonsReadingTest {

    @Test
    void shouldSplitTheReasonsByTheNumberOfTheGroundTheyStartWith() {
        // When
        var entries = GroundReasonsReading.split("""
            The claimants rely on grounds 8, 10 and 11 of Schedule 2.

            Ground 8: the arrears were over two months.

            Ground 10: rent was unpaid when the notice was served.

            Ground 14A - domestic abuse.""");

        // Then
        assertThat(entries).containsExactly(
            new Entry(null, "The claimants rely on grounds 8, 10 and 11 of Schedule 2."),
            new Entry("8", "the arrears were over two months."),
            new Entry("10", "rent was unpaid when the notice was served."),
            new Entry("14A", "domestic abuse."));
    }

    @Test
    void shouldKeepAParagraphThatFollowsAGroundsAsPartOfIt() {
        // When
        var entries = GroundReasonsReading.split("Ground 12: breach of clause 4.\n\nThe breach continued.");

        // Then
        assertThat(entries).containsExactly(new Entry("12", "breach of clause 4.\n\nThe breach continued."));
    }

    @Test
    void shouldNotSplitTextWithNoNumberedGround() {
        String text = "The defendants have not paid the instalments.\n\nThe arrears are £9,862.";
        assertThat(GroundReasonsReading.split(text)).containsExactly(new Entry(null, text));
        assertThat(GroundReasonsReading.isSplit("The defendants have not paid.")).isFalse();
        assertThat(GroundReasonsReading.isSplit("Ground 8: arrears.")).isTrue();
        assertThat(GroundReasonsReading.split(" ")).isEmpty();
    }

    @Test
    void shouldSplitOnTheLetterOfAWalesEstateManagementGround() {
        // When
        var entries = GroundReasonsReading.split("Ground A: the building is to be rebuilt.\n\nGround i - other.");

        // Then
        assertThat(entries).containsExactly(new Entry("A", "the building is to be rebuilt."),
                                            new Entry("I", "other."));
    }

    @Test
    void shouldNameTheGroundsByParagraphAndByASentenceThatListsThem() {
        assertThat(GroundReasonsReading.named("""
            The claimants rely on grounds 8, 10 and 11 of Schedule 2 to the Housing Act 1988.

            Ground 8: arrears.

            Ground 14A: noise.""")).containsExactly("8", "14A", "10", "11");
        assertThat(GroundReasonsReading.named("The claimant relies on ground 12 and 14.")).containsExactly("12", "14");
        assertThat(GroundReasonsReading.named("The defendants owe rent.")).isEmpty();
        assertThat(GroundReasonsReading.named(" ")).isEmpty();
    }

    @Test
    void shouldNameGroundsListedWithASerialCommaOrAnOrAnAmpersandOrARepeatedGround() {
        assertThat(GroundReasonsReading.named("The claimants rely on grounds 8, 10, and 11 of Schedule 2."))
            .containsExactly("8", "10", "11");
        assertThat(GroundReasonsReading.named("The claimant relies on ground 8, ground 10 and ground 11."))
            .containsExactly("8", "10", "11");
        assertThat(GroundReasonsReading.named("The claimant is relying on grounds 8 or 10."))
            .containsExactly("8", "10");
        assertThat(GroundReasonsReading.named("We rely on grounds 8, 10, or 14A.")).containsExactly("8", "10", "14A");
        assertThat(GroundReasonsReading.named("We rely on grounds 8 & 10.")).containsExactly("8", "10");
        assertThat(GroundReasonsReading.named("We rely on grounds 8, and ground 10.")).containsExactly("8", "10");
        assertThat(GroundReasonsReading.named("The claimant relies on grounds 12, 14A and 17."))
            .containsExactly("12", "14A", "17");
    }

    @Test
    void shouldNameWalesEstateManagementGroundsByLetterInASentence() {
        assertThat(GroundReasonsReading.named("The landlord relies on grounds A, B and C."))
            .containsExactly("A", "B", "C");
        assertThat(GroundReasonsReading.named("The landlord relies on ground A or ground B."))
            .containsExactly("A", "B");
    }

    @Test
    void shouldNameNothingFromAmountsSchedulesAndActsThatAreNotListedAsGrounds() {
        assertThat(GroundReasonsReading.named("Arrears of £4,075.00 are owed, and 2 months of rent.")).isEmpty();
        assertThat(GroundReasonsReading.named("Schedule 2 to the Housing Act 1988 applies, and 8 notices.")).isEmpty();
        assertThat(GroundReasonsReading.named("They rely on grounds 8 and the Housing Act 1988.")).containsExactly("8");
        assertThat(GroundReasonsReading.named("They rely on grounds 8 and a notice served in 2024."))
            .containsExactly("8");
    }
}
