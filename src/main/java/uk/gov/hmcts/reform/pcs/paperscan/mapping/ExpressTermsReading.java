package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What was read from question 13 of the N119, which is for demotion claims: whether a statement of the express terms
 * of the demoted tenancy was served, and the details given. The text is a "Served" line, and a "Details" line that
 * runs to the end when there are any.
 */
public record ExpressTermsReading(Boolean served, String details) {

    private static final String SERVED = "Served: ";
    private static final String DETAILS = "Details: ";
    private static final String YES = "Yes";
    private static final String NO = "No";

    public String text() {
        List<String> lines = new ArrayList<>();
        if (served != null) {
            lines.add(SERVED + (served ? YES : NO));
        }
        if (StringUtils.isNotBlank(details)) {
            lines.add(DETAILS + details.strip());
        }
        return String.join("\n", lines);
    }

    public static Optional<ExpressTermsReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        String served = null;
        String details = null;
        List<String> lines = text.lines().toList();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(SERVED)) {
                served = StringUtils.trimToNull(lines.get(i).substring(SERVED.length()));
            } else if (lines.get(i).startsWith(DETAILS)) {
                details = StringUtils.trimToNull(String.join("\n", lines.subList(i, lines.size()))
                                                     .substring(DETAILS.length()));
                break;
            }
        }
        return Optional.of(new ExpressTermsReading(served == null ? null : YES.equals(served), details));
    }
}
