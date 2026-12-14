package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@AllArgsConstructor
@Getter
public enum CitizenClaimRentIntervalUnit implements HasLabel {

    DAYS("Days", "day"),
    WEEKS("Weeks", "week"),
    MONTHS("Months", "month"),
    YEARS("Years", "year");

    private final String label;
    private final String singular;

    public String plural() {
        return singular + "s";
    }
}
