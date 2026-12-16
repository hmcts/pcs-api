package uk.gov.hmcts.reform.pcs.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class EnforcementOrderNumberingConfigurationTest {

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void shouldConfigureWithDefaultsWhenPropertiesAreNotSet(String propertyValue) {
        // When
        EnforcementOrderNumberingConfiguration underTest
            = new EnforcementOrderNumberingConfiguration(propertyValue, propertyValue, propertyValue);

        // Then
        assertThat(underTest.getInitialDigit()).isEqualTo("9");
        assertThat(underTest.getWarrantTypeLetter()).isEqualTo("A");
        assertThat(underTest.getWritTypeLetter()).isEqualTo("B");
    }

    @Test
    void shouldConfigureWithPropertiesWhenSet() {
        // When
        EnforcementOrderNumberingConfiguration underTest
            = new EnforcementOrderNumberingConfiguration("4", "P", "Q");

        // Then
        assertThat(underTest.getInitialDigit()).isEqualTo("4");
        assertThat(underTest.getWarrantTypeLetter()).isEqualTo("P");
        assertThat(underTest.getWritTypeLetter()).isEqualTo("Q");
    }

    @ParameterizedTest
    @ValueSource(strings = {"12", "-", "A", "b"})
    void shouldThrowExceptionIfInitialDigitNotASingleDigit(String initialDigit) {
        // When
        Throwable throwable = catchThrowable(
            () -> new EnforcementOrderNumberingConfiguration(initialDigit, "P", "Q")
        );

        // Then
        assertThat(throwable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Initial digit for warrant/writ number should be a number between 0-9");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "a", "AB", "-"})
    void shouldThrowExceptionIfWarrantTypeLetterNotAnUpperCaseChar(String warrantTypeLetter) {
        // When
        Throwable throwable = catchThrowable(
            () -> new EnforcementOrderNumberingConfiguration("3", warrantTypeLetter, "Q")
        );

        // Then
        assertThat(throwable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Warrant type letter should be a single letter from A-Z");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "a", "AB", "-"})
    void shouldThrowExceptionIfWritTypeLetterNotAnUpperCaseChar(String writTypeLetter) {
        // When
        Throwable throwable = catchThrowable(
            () -> new EnforcementOrderNumberingConfiguration("3", "A", writTypeLetter)
        );

        // Then
        assertThat(throwable)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Writ type letter should be a single letter from A-Z");
    }

}
