package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@Getter
@AllArgsConstructor
public enum ClientClaimantType implements HasLabel {

    INDIVIDUAL("Individual – enter first name and last name"),
    ORGANISATION("Organisation – enter name of organisation");

    private final String label;

}
