package uk.gov.hmcts.reform.pcs.notify.pebble;

import io.pebbletemplates.pebble.extension.escaper.EscapingStrategy;

import java.util.regex.Pattern;

public class EmailMarkDownEscapingStrategy implements EscapingStrategy {

    /**
     * Escape the input string for Markdown characters where the
     * escaping is supported in Gov Notify. Currently escaping
     * the following characters is not supported and results in the
     * escape character appearing in the email content: `^` `-`
     * @param input The input string, can be null
     * @return The escaped content, or null if the input was null.
     */
    @Override
    public String escape(String input) {
        if (input == null) {
            return null;
        }

        Pattern pattern = Pattern.compile("[\\[(#*]");
        return pattern.matcher(input).replaceAll("\\\\$0");
    }

}
