package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The two statements of truth the N5 offers. Their names are those of the online claim's agreements: the claimant
 * signs the first, and a legal representative the second.
 */
@Getter
public enum N5Statement {
    BELIEVE_TRUE("I believe the facts are true",
        "I believe that the facts stated in this claim form and any attached sheets are true.",
        "I believe that the facts stated in these particulars of claim are true."),
    AGREED("The claimant believes the facts are true",
        "The claimant(s) believe(s) that the facts stated in this claim form and any attached sheets are true. "
            + "I am authorised by the claimant(s) to sign this statement.",
        "The claimant(s) believe(s) that the facts stated in these particulars of claim are true. "
            + "I am authorised by the claimant(s) to sign this statement.");

    private final String displayName;
    private final List<String> labels;

    N5Statement(String displayName, String... labels) {
        this.displayName = displayName;
        this.labels = List.of(labels);
    }

    public static Optional<N5Statement> fromDisplayName(String displayName) {
        return Arrays.stream(values()).filter(statement -> statement.displayName.equals(displayName)).findFirst();
    }
}
