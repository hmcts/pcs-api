package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.Optional;

/**
 * Derives the MRD claim type key ({@code claim.claim_type_key}, CRD category {@code claimType}) from the
 * claimant type and the case's legislative country.
 *
 * <p>PCS has no claim type field of its own, so the key is derived. The key comes from the claimant
 * type plus the country, with trespass claims excluded. Returns empty where there is no key for the
 * combination (trespass, an OTHER claimant, social housing in Wales, community landlord in England),
 * so the caller leaves the column null.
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
            case PROVIDER_OF_SOCIAL_HOUSING -> wales ? null : "AAA3-SLD";
            case COMMUNITY_LANDLORD -> wales ? "AAA3-WSL" : null;
            case MORTGAGE_LENDER -> "AAA3-MOR";
            case OTHER -> null;
        });
    }
}
