package uk.gov.hmcts.reform.pcs.ccd.entity.party;

import java.util.Arrays;
import java.util.Optional;

/**
 * A party's role on a claim.
 *
 * <p>This enum is the single, central mapping between the legacy stored {@code claim_party.role} value
 * and its Master Reference Data (MRD) key written to {@code claim_party.entity_role_code_key} (the
 * {@code entity_role_code} reference-data cache table, category {@code EntityRoleCode}).
 *
 * <p>The {@code mrdKey} values are the real MRD keys for service AAA3 (category {@code EntityRoleCode}),
 * taken from the CRD List of Values, except where noted. The same keys are used in the test seed data.
 */
public enum PartyRole {

    CLAIMANT("CLAI"),
    DEFENDANT("DEFE"),
    // No AAA3 EntityRoleCode key exists for this role yet, so no key is saved (entity_role_code_key is a foreign key).
    UNDERLESSEE_OR_MORTGAGEE(null),
    LITIGATION_FRIEND("LIFR");

    private final String mrdKey;

    PartyRole(String mrdKey) {
        this.mrdKey = mrdKey;
    }

    public String getMrdKey() {
        return mrdKey;
    }

    /**
     * Resolves the role from a stored MRD key, returning empty when the key is null/blank or unknown
     * (so callers can fall back to the legacy column).
     */
    public static Optional<PartyRole> fromMrdKey(String mrdKey) {
        if (mrdKey == null || mrdKey.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(value -> mrdKey.equals(value.mrdKey))
            .findFirst();
    }

}
