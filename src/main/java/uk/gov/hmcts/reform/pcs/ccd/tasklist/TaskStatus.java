package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TaskStatus {

    AVAILABLE("Available", "blue"),
    IN_PROGRESS("In progress", "yellow"),
    DONE("Done", "green"),
    NOT_AVAILABLE_YET("Not available yet", "grey");

    private final String label;
    private final String tagColour;

    public boolean isLinked() {
        return this != NOT_AVAILABLE_YET;
    }
}
