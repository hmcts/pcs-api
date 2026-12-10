package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

@Getter
@AllArgsConstructor
public enum ClaimMadeFor implements HasLabel {

    MY_ORGANISATION("My organisation - I’m authorised to act for the Company"),
    A_CLIENT("A Client - I’m their solicitor"),
    LITIGATION_FRIEND("I’m the Litigation Friend");

    private final String label;

    public boolean isForClient() {
        return this == A_CLIENT;
    }

    public static boolean isForClient(ClaimMadeFor claimMadeFor) {
        return claimMadeFor != null && claimMadeFor.isForClient();
    }

}
