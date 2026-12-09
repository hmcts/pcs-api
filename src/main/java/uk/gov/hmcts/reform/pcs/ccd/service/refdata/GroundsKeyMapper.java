package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Map.entry;

/**
 * Maps a PCS claim ground to its MRD keys.
 *
 * <p>A ground's specific {@code code} maps to a {@code grounds_type_key} (CRD category {@code GroundsType}).
 * A handful of grounds also have sub-grounds, which go into the {@code claim_ground_subtype} join table
 * ({@code GroundsSubType}); only secure/flexible ground 1 (rent arrears or breach of tenancy) has them.
 * The broad PCS {@code category} has no MRD equivalent and is not mapped.
 *
 * <p>The mappings mirror the HDPI-8828 backfill crosswalk, which is narrowed to the grounds present in
 * production. Grounds not listed here get no key (null) until the full DA crosswalk is available.
 * TODO(HDPI-8826): extend with the complete code-to-key mapping from the DA.
 */
public final class GroundsKeyMapper {

    private static final String GENERIC_OTHER_GROUND_TYPE = "AAA3-grounds-010";
    private static final String SUB_GROUND_RENT_ARREARS = "AAA3-sub-grounds-001";
    private static final String SUB_GROUND_BREACH_OF_TENANCY = "AAA3-sub-grounds-002";

    // key = "<category>|<code>"
    private static final Map<String, String> TYPE_KEYS = Map.ofEntries(
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|RENT_ARREARS_OR_BREACH_OF_TENANCY", "AAA3-grounds-017"),
        entry("SECURE_OR_FLEXIBLE_MANDATORY_ALT|LANDLORD_WORKS", "AAA3-grounds-028"),
        entry("ASSURED_MANDATORY|SERIOUS_RENT_ARREARS_GROUND8", "AAA3-grounds-001"),
        entry("ASSURED_MANDATORY|OWNER_OCCUPIER_GROUND1", "AAA3-grounds-010"),
        entry("ASSURED_DISCRETIONARY|RENT_ARREARS_GROUND10", "AAA3-grounds-038"),
        entry("ASSURED_DISCRETIONARY|PERSISTENT_DELAY_GROUND11", "AAA3-grounds-039"),
        entry("ASSURED_DISCRETIONARY|BREACH_TENANCY_GROUND12", "AAA3-grounds-040"),
        entry("ASSURED_DISCRETIONARY|DETERIORATION_PROPERTY_GROUND13", "AAA3-grounds-041"),
        entry("ASSURED_DISCRETIONARY|NUISANCE_ANNOYANCE_GROUND14", "AAA3-grounds-042"),
        entry("WALES_SECURE_DISCRETIONARY|RENT_ARREARS_S157", "AAA3-grounds-051"),
        entry("WALES_SECURE_DISCRETIONARY|ANTISOCIAL_BEHAVIOUR_S157", "AAA3-grounds-051"),
        entry("WALES_SECURE_DISCRETIONARY|OTHER_BREACH_OF_CONTRACT_S157", "AAA3-grounds-051")
    );

    private GroundsKeyMapper() {
    }

    /**
     * The grounds type key for a ground. The introductory/demoted/other journey is keyed by tenancy type,
     * not code; the crosswalk only covers it on an OTHER tenancy (mapped to the generic "other" ground).
     */
    public static Optional<String> groundsTypeKey(ClaimGroundCategory category, String code,
                                                  CombinedLicenceType tenancyType) {
        if (category == null || code == null) {
            return Optional.empty();
        }
        if (category == ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER
            || category == ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS) {
            return tenancyType == CombinedLicenceType.OTHER
                ? Optional.of(GENERIC_OTHER_GROUND_TYPE) : Optional.empty();
        }
        return Optional.ofNullable(TYPE_KEYS.get(category.name() + "|" + code));
    }

    /**
     * The sub-ground keys for a ground. Only secure/flexible ground 1 has them: rent arrears and/or a
     * breach of tenancy (a non-empty reason). Everything else has none.
     */
    public static Set<String> subGroundKeys(ClaimGroundCategory category, String code,
                                            boolean isRentArrears, boolean hasReason) {
        if (category != ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY
            || !"RENT_ARREARS_OR_BREACH_OF_TENANCY".equals(code)) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        if (isRentArrears) {
            keys.add(SUB_GROUND_RENT_ARREARS);
        }
        if (hasReason) {
            keys.add(SUB_GROUND_BREACH_OF_TENANCY);
        }
        return keys;
    }
}
