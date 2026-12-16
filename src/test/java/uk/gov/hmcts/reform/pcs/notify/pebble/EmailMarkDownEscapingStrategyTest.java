package uk.gov.hmcts.reform.pcs.notify.pebble;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EmailMarkDownEscapingStrategyTest {

    private EmailMarkDownEscapingStrategy underTest;

    @BeforeEach
    void setUp() {
        underTest = new EmailMarkDownEscapingStrategy();
    }

    @Test
    void shouldReturnNullForNullContent() {
        // When
        String escaped = underTest.escape(null);

        // Then
        assertThat(escaped).isNull();
    }

    @Test
    void shouldEscapeSpecificMarkdownCharacters() {
        // When
        String escaped = underTest.escape("Some (content) [with] ** markdown ##");

        // Then
        assertThat(escaped).isEqualTo("Some \\(content) \\[with] \\*\\* markdown \\#\\#");
    }
}
