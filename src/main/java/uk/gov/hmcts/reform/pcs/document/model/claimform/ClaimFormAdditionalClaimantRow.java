package uk.gov.hmcts.reform.pcs.document.model.claimform;

import lombok.Builder;
import lombok.Data;

/**
 * One row in the {@code additionalClaimants} repeating section of the claim form template: each claimant after
 * the first, such as a co-owner of the property.
 *
 * <p>{@code heading} is the "Additional claimant N details" string and {@code displayName} the claimant's name or
 * company name. The address is the claimant's registered address when one was given (a legal representative's
 * claim), otherwise their postal address (a citizen's claim).</p>
 */
@Data
@Builder
public class ClaimFormAdditionalClaimantRow implements ClaimFormAddressRow {

    private int claimantNumber;
    private String heading;
    private String displayName;

    private String addressLine1;
    private String addressLine2;
    private String addressLine3;
    private String postTown;
    private String county;
    private String postcode;

    private boolean hasAddressLine2;
    private boolean hasAddressLine3;
    private boolean hasCounty;

}
