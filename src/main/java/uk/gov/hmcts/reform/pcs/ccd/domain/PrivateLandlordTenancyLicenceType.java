package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;

import java.util.Arrays;

/**
 * The tenancy or licence types a private landlord can claim on in England. Secure, introductory, flexible and
 * demoted tenancies are for social landlords only.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordTenancyLicenceType implements HasLabel {

    ASSURED_TENANCY("Assured or assured periodic tenancy", CombinedLicenceType.ASSURED_TENANCY),
    EXCLUDED_TENANCY("Excluded tenancy or licence", CombinedLicenceType.EXCLUDED_TENANCY),
    REGULATED_TENANCY("Regulated tenancy", CombinedLicenceType.REGULATED_TENANCY),
    OTHER("Other", CombinedLicenceType.OTHER);

    private final String label;
    private final CombinedLicenceType combinedLicenceType;

    /**
     * The private landlord type for a stored type, or null when the stored type is not one of them.
     */
    public static PrivateLandlordTenancyLicenceType from(CombinedLicenceType combinedLicenceType) {
        return Arrays.stream(values())
            .filter(value -> value.getCombinedLicenceType() == combinedLicenceType)
            .findFirst()
            .orElse(null);
    }

}
