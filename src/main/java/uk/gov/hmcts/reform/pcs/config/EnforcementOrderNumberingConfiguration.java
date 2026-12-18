package uk.gov.hmcts.reform.pcs.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.util.regex.Pattern;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

@Slf4j
@Configuration
public class EnforcementOrderNumberingConfiguration {

    private static final String DEFAULT_INITIAL_DIGIT = "9";
    private static final String DEFAULT_WARRANT_TYPE_LETTER = "A";
    private static final String DEFAULT_WRIT_TYPE_LETTER = "B";
    private static final Pattern SINGLE_DIGIT_PATTERN = Pattern.compile("^\\d$");
    private static final Pattern UPPERCASE_LETTER_PATTERN = Pattern.compile("^[A-Z]$");

    private final String initialDigit;
    private final String warrantTypeLetter;
    private final String writTypeLetter;

    public EnforcementOrderNumberingConfiguration(
        @Value("${enforcement-order-numbering.initial-digit}") String initialDigit,
        @Value("${enforcement-order-numbering.warrant-type-letter}") String warrantTypeLetter,
        @Value("${enforcement-order-numbering.writ-type-letter}") String writTypeLetter
    ) {
        this.initialDigit = initialDigit;
        this.warrantTypeLetter = warrantTypeLetter;
        this.writTypeLetter = writTypeLetter;

        validateConfiguration();
    }

    private void validateConfiguration() {
        if (isNotBlank(initialDigit) && !SINGLE_DIGIT_PATTERN.matcher(initialDigit).matches()) {
            throw new IllegalArgumentException("Initial digit for warrant/writ number should be a number between 0-9");
        }

        if (isNotBlank(warrantTypeLetter) && !UPPERCASE_LETTER_PATTERN.matcher(warrantTypeLetter).matches()) {
            throw new IllegalArgumentException("Warrant type letter should be a single letter from A-Z");
        }

        if (isNotBlank(writTypeLetter) && !UPPERCASE_LETTER_PATTERN.matcher(writTypeLetter).matches()) {
            throw new IllegalArgumentException("Writ type letter should be a single letter from A-Z");
        }

        if (getWarrantTypeLetter().equals(getWritTypeLetter())) {
            throw new IllegalArgumentException("Warrant and writ type letters should be different");
        }
    }

    public String getInitialDigit() {
        return StringUtils.defaultIfBlank(initialDigit, DEFAULT_INITIAL_DIGIT);
    }

    public String getWarrantTypeLetter() {
        return StringUtils.defaultIfBlank(warrantTypeLetter, DEFAULT_WARRANT_TYPE_LETTER);
    }

    public String getWritTypeLetter() {
        return StringUtils.defaultIfBlank(writTypeLetter, DEFAULT_WRIT_TYPE_LETTER);
    }

}
