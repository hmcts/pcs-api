package uk.gov.hmcts.reform.pcs.ccd.domain.hearing;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * A change to a hearing that parties are told about in a hearing change notice. The wording completes the
 * notice's sentence about the original listing, so it has no full stop.
 */
@Getter
@AllArgsConstructor
public enum HearingChange {

    VACATED("has been vacated"),
    ADJOURNED("has been adjourned");

    private final String wording;
}
