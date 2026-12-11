package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@Getter
@AllArgsConstructor
public enum AdditionalClaimantType implements HasLabel {

    INDIVIDUAL("An individual"),
    ORGANISATION("A registered company");

    private final String label;

}
