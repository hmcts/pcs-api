package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

/**
 * The emails a citizen private landlord is sent about the claim they make online. The wording is copied from the
 * Notify templates they replace. The Welsh subjects repeat the English ones until the Welsh translations are done.
 */
@RequiredArgsConstructor
@Getter
public enum PrivateLandlordEmailTemplate implements PebbleEmailTemplate {

    CLAIM_SAVED_FOR_LATER(
        "Claim saved as a draft", "Claim saved as a draft",
        "claim/private-landlord/claim-saved-for-later"
    ),
    CLAIM_ISSUED(
        "Possession claim made", "Possession claim made",
        "claim/private-landlord/claim-issued"
    );

    private final String englishSubject;
    private final String welshSubject;
    private final String bodyTemplatePath;

}
