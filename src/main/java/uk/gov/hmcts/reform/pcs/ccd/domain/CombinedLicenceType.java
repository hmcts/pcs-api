package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Optional;

/**
 * Combined tenancy/occupation licence type.
 *
 * <p>This enum is the single, central mapping between the legacy stored {@code tenancy_licence.type}
 * value and its Master Reference Data (MRD) key written to {@code tenancy_licence.tenancy_type_key}
 * (the {@code tenancy_type} reference-data cache table, category {@code tenancyType}).
 *
 * <p>The {@code mrdKey} values below are the real MRD keys for service AAA3, taken from the CRD
 * List of Values (category {@code tenancyType}). The same keys are used in the test seed data so the
 * end-to-end save/load path can be exercised.
 */
@AllArgsConstructor
@Getter
public enum CombinedLicenceType {

    // Non-Wales
    ASSURED_TENANCY("AAA3-ATY"),
    SECURE_TENANCY("AAA3-STY"),
    INTRODUCTORY_TENANCY("AAA3-ITY"),
    FLEXIBLE_TENANCY("AAA3-FTY"),
    DEMOTED_TENANCY("AAA3-DTY"),
    // No AAA3 tenancyType key exists for these yet, so no key is saved (tenancy_type_key is a foreign key).
    REGULATED_TENANCY(null),
    EXCLUDED_TENANCY(null),

    // Wales
    SECURE_CONTRACT("AAA3-SEC"),
    STANDARD_CONTRACT("AAA3-STN"),

    // All countries
    OTHER("AAA3-OTH");

    private final String mrdKey;

    /**
     * Resolves the enum from a stored MRD key, returning empty when the key is null/blank or
     * does not correspond to a known value (so callers can fall back to the legacy column).
     */
    public static Optional<CombinedLicenceType> fromMrdKey(String mrdKey) {
        if (mrdKey == null || mrdKey.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(value -> mrdKey.equals(value.mrdKey))
            .findFirst();
    }

}
