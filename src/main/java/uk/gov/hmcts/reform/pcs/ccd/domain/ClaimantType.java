package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

import static java.util.Objects.requireNonNull;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.WALES;

/**
 * Claimant type. This enum is the single, central mapping between the legacy stored
 * {@code claim.claimant_type} value and its Master Reference Data (MRD) key written to
 * {@code claim_party.claimant_type_key} (the {@code claimant_type} reference-data cache table,
 * category {@code claimantType}).
 *
 * <p>The {@code mrdKey} values are the real MRD keys for service AAA3 (category {@code claimantType}),
 * taken from the CRD List of Values. The same keys are used in the test seed data.
 */
@Getter
public enum ClaimantType implements HasLabel {

    PRIVATE_LANDLORD("Private landlord", "AAA3-PLD", Set.of(ENGLAND, WALES)),
    // TODO(HDPI-8826): confirm with DA — mapped to AAA3-SHS "Social Housing" by meaning (no exact label match)
    PROVIDER_OF_SOCIAL_HOUSING("Registered provider of social housing or local authority",
        "AAA3-SHS", Set.of(ENGLAND)),
    // TODO(HDPI-8826): confirm with DA — mapped to AAA3-RCL "Registered Community Landlord" by meaning
    COMMUNITY_LANDLORD("Community landlord", "AAA3-RCL", Set.of(WALES)),
    MORTGAGE_LENDER("Mortgage lender", "AAA3-MPL", Set.of(ENGLAND, WALES)),
    OTHER("Other", "AAA3-OTH", Set.of(ENGLAND, WALES));

    private final String label;
    private final String mrdKey;
    private final Set<LegislativeCountry> legislativeCountries;

    ClaimantType(String label, String mrdKey, Set<LegislativeCountry> legislativeCountries) {
        this.label = label;
        this.mrdKey = mrdKey;
        this.legislativeCountries = requireNonNull(legislativeCountries, "legislative countries must not be null");
    }

    public boolean isApplicableFor(LegislativeCountry legislativeCountry) {
        return legislativeCountries.contains(legislativeCountry);
    }

    public static ClaimantType fromName(String code) {

        return Arrays.stream(values())
            .filter(type -> type.name().equals(code))
            .findFirst()
            .orElse(null);
    }

    /**
     * Resolves the claimant type from a stored MRD key, returning empty when the key is null/blank or
     * unknown (so callers can fall back to the legacy column).
     */
    public static Optional<ClaimantType> fromMrdKey(String mrdKey) {
        if (mrdKey == null || mrdKey.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(values())
            .filter(type -> type.mrdKey.equals(mrdKey))
            .findFirst();
    }

    public static boolean isPrivateLandlord(ClaimantType claimantType) {
        return claimantType == PRIVATE_LANDLORD;
    }

    public static ClaimantType fromSelection(DynamicStringList selection) {
        return selection != null ? fromName(selection.getValueCode()) : null;
    }

}
