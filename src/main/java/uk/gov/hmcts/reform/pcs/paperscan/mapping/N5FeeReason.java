package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Why the N5's page 6 says payment of the court fee is not included with the claim form.
 */
@Getter
public enum N5FeeReason {
    HWF_ONLINE("Help with Fees applied for online",
        "I have applied for Help with Fees online and my reference number is"),
    HWF_EX160("Help with Fees being applied for, form EX160",
        "I am applying for Help with Fees, see attached form EX160"),
    OTHER("Other reason", "Other - please explain why");

    /** The box that opens the three reasons. */
    public static final String PARENT_LABEL = "I have not included payment because";

    private static final String DETAIL_SEPARATOR = ": ";

    private final String displayName;
    private final List<String> labels;

    N5FeeReason(String displayName, String... labels) {
        this.displayName = displayName;
        this.labels = List.of(labels);
    }

    /**
     * What was read about the reason: the reason, and the Help with Fees reference or the explanation if it was
     * on the scan.
     */
    public record Reading(N5FeeReason reason, String detail) {
    }

    public String text(String detail) {
        return StringUtils.isBlank(detail) ? displayName : displayName + DETAIL_SEPARATOR + detail.trim();
    }

    public static Optional<Reading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(reason -> text.equals(reason.displayName) || text.startsWith(reason.displayName + DETAIL_SEPARATOR))
            .findFirst()
            .map(reason -> new Reading(reason, StringUtils.trimToNull(
                StringUtils.substringAfter(text, reason.displayName + DETAIL_SEPARATOR))));
    }
}
