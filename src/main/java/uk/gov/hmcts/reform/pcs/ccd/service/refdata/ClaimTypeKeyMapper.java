package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Optional;

/**
 * Derives the MRD claim type key ({@code claim.claim_type_key}, CRD category {@code claimType}) from the
 * claimant type and the case's legislative country.
 *
 * <p>PCS has no claim type field of its own, so the key is derived. The rule mirrors the HDPI-8828
 * backfill crosswalk: claimant type plus country, with trespass claims excluded. Returns empty where no
 * key can be determined so the caller leaves the column null.
 *
 * <p>TODO(HDPI-8826): confirm the keys for the cases not yet in the crosswalk: trespass
 * (AAA3-TCM / AAA3-TCI), forfeiture (AAA3-FLC), and an OTHER claimant type.
 */
public final class ClaimTypeKeyMapper {

    private ClaimTypeKeyMapper() {
    }

    public static Optional<String> keyFor(ClaimantType claimantType,
                                          LegislativeCountry country,
                                          VerticalYesNo againstTrespassers) {
        if (againstTrespassers == VerticalYesNo.YES || claimantType == null || country == null) {
            return Optional.empty();
        }

        boolean wales = country == LegislativeCountry.WALES;
        return Optional.ofNullable(switch (claimantType) {
            case PRIVATE_LANDLORD -> wales ? "AAA3-WPL" : "AAA3-PLD";
            // Only the two country combos confirmed by the HDPI-8828 production crosswalk are mapped.
            // The cross-country combos (social housing in Wales, community landlord in England) are
            // left null until the DA confirms whether these are country-specific. See HDPI-8826 nulled-keys note.
            case PROVIDER_OF_SOCIAL_HOUSING -> wales ? null : "AAA3-SLD";
            case COMMUNITY_LANDLORD -> wales ? "AAA3-WSL" : null;
            case MORTGAGE_LENDER -> "AAA3-MOR";
            case OTHER -> null;                            // no catalogue claim type for an OTHER claimant yet
        });
    }
}
