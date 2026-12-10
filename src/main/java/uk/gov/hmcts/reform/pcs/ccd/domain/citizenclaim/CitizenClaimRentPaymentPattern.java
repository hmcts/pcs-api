package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@AllArgsConstructor
@Getter
public enum CitizenClaimRentPaymentPattern implements HasLabel {

    FIXED_INTERVALS("They pay rent at fixed intervals", "Fixed intervals"),
    INFORMAL("We have an informal arrangement where they pay at different intervals", "Informal arrangement");

    private final String label;
    private final String tenancyLabel;
}
