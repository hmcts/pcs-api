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
}
