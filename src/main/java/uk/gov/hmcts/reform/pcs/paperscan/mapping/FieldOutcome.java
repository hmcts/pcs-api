package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum FieldOutcome {
    EXTRACTED("Extracted"),
    LOW_CONFIDENCE("Low confidence - check against the scan"),
    UNREADABLE("Value could not be understood - enter it manually"),
    MISSING("Not found on the scan - enter it manually");

    private final String label;

    public boolean hasUsableValue() {
        return this == EXTRACTED || this == LOW_CONFIDENCE;
    }
}
