package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Who the N5's statement of truth says signed it. The online claim records a claimant or a legal representative; a
 * litigation friend signs for the claimant.
 */
@Getter
public enum N5Signer {
    CLAIMANT("Claimant", StatementOfTruthCompletedBy.CLAIMANT, "Claimant"),
    LITIGATION_FRIEND("Litigation friend", StatementOfTruthCompletedBy.CLAIMANT,
        "Litigation friend (where Claimant is a child or a protected party)",
        "Litigation friend (where claimant is a child or a patient)"),
    LEGAL_REPRESENTATIVE("Claimant's legal representative", StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE,
        "Claimant's legal representative (as defined by CPR 2.3(1))");

    private final String displayName;
    private final StatementOfTruthCompletedBy completedBy;
    private final List<String> labels;

    N5Signer(String displayName, StatementOfTruthCompletedBy completedBy, String... labels) {
        this.displayName = displayName;
        this.completedBy = completedBy;
        this.labels = List.of(labels);
    }

    public static Optional<N5Signer> fromDisplayName(String displayName) {
        return Arrays.stream(values()).filter(signer -> signer.displayName.equals(displayName)).findFirst();
    }
}
