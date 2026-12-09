package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.Getter;

import java.util.List;

/**
 * A hearing listed through HMC is missing data its new hearing notice needs (HDPI-9890 AC07), e.g. its hearing type
 * or days. The notice task retrieves the hearing from HMC again and retries with a backoff until the data arrives
 * or it gives up.
 */
@Getter
public class MissingHearingDataException extends RuntimeException {

    private final transient List<String> missing;

    public MissingHearingDataException(String hmcHearingId, long caseReference, List<String> missing) {
        super("Hearing " + hmcHearingId + " on case " + caseReference + " is missing mandatory data: "
            + String.join(", ", missing));
        this.missing = List.copyOf(missing);
    }
}
