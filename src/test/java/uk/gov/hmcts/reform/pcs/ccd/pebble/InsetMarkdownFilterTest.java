package uk.gov.hmcts.reform.pcs.ccd.pebble;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class InsetMarkdownFilterTest {

    private InsetMarkdownFilter underTest;

    @BeforeEach
    void setUp() {
        underTest = new InsetMarkdownFilter();
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldReturnEmptyStringForNullOrEmptyInput(String input) {
        // When
        Object output = underTest.apply(input, Map.of(), null, null, 0);

        // Then
        assertThat(output).isEqualTo("");
    }

    @Test()
    void shouldThrowExceptionWhenInputIsNotAString() {
        // Given
        Integer input = 44;

        // When
        Throwable throwable = catchThrowable(() -> underTest.apply(input, Map.of(), null, null, 0));

        // Then
        assertThat(throwable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("InsetMarkdownFilter expects a String but received: Integer");
    }

    @Test
    void shouldPrefixSingleLineWithMarkdownInsetCharacter() {
        // Given
        String input = "One line";

        // When
        Object output = underTest.apply(input, Map.of(), null, null, 0);

        // Then
        assertThat(output).isEqualTo("^ One line");
    }

    @Test
    @SuppressWarnings("TextBlockMigration")
    void shouldPrefixMultipleLinesWithMarkdownInsetCharacter() {
        // Given
        String input = "First line\r\n\n"
            + "Second line\r\r"
            + "Third line\n\n"
            + "Fourth line";

        // When
        Object output = underTest.apply(input, Map.of(), null, null, 0);

        // Then
        assertThat(output).isEqualTo(
            "^ First line\n"
                + "^ \n"
                + "^ Second line\n"
                + "^ \n"
                + "^ Third line\n"
                + "^ \n"
                + "^ Fourth line"
        );
    }

}
