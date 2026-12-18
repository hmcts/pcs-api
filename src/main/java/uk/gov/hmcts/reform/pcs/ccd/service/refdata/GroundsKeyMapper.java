package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static java.util.Map.entry;

/**
 * Maps a PCS claim ground to its MRD keys.
 *
 * <p>A ground's specific {@code code} maps to a {@code grounds_type_key} (CRD category {@code GroundsType}).
 * Some grounds also have sub-grounds ({@code GroundsSubType}), which go into the {@code claim_ground_subtype}
 * join table: secure/flexible ground 1 (rent arrears and/or breach of tenancy), the section 84A conditions
 * under the absolute ground for antisocial behaviour, and the Wales estate management grounds A to I under
 * section 160. PCS saves each 84A condition and each estate management ground as a row of its own, so that
 * row takes its parent's type key and its own sub-ground key.
 * The broad PCS {@code category} has no MRD equivalent and is not mapped.
 *
 * <p>The keys and their parents come from the MRD grounds and sub-grounds list, matched to PCS grounds by
 * their labels. Grounds with no matching key in that list get no key (null) until the DA confirms one.
 */
public final class GroundsKeyMapper {

    private static final String GENERIC_OTHER_GROUND_TYPE = "AAA3-grounds-010";
    private static final String DEMOTED_TENANCY_GROUND_TYPE = "AAA3-grounds-048";
    private static final String INTRODUCTORY_TENANCY_GROUND_TYPE = "AAA3-grounds-049";
    private static final String ABSOLUTE_ANTISOCIAL_GROUND_TYPE = "AAA3-grounds-036";
    private static final String ESTATE_MANAGEMENT_GROUND_TYPE = "AAA3-grounds-050";
    private static final String BREACH_OF_CONTRACT_S157_GROUND_TYPE = "AAA3-grounds-051";
    private static final String SUB_GROUND_RENT_ARREARS = "AAA3-sub-grounds-001";
    private static final String SUB_GROUND_BREACH_OF_TENANCY = "AAA3-sub-grounds-002";

    // key = "<category>|<code>"
    private static final Map<String, String> TYPE_KEYS = Map.ofEntries(
        // England assured tenancy (legal rep journey)
        entry("ASSURED_MANDATORY|OWNER_OCCUPIER_GROUND1", GENERIC_OTHER_GROUND_TYPE),
        entry("ASSURED_MANDATORY|REPOSSESSION_GROUND2", "AAA3-grounds-006"),
        entry("ASSURED_MANDATORY|STUDENT_LET_GROUND4", "AAA3-grounds-009"),
        entry("ASSURED_MANDATORY|MINISTER_RELIGION_GROUND5", "AAA3-grounds-012"),
        entry("ASSURED_MANDATORY|REDEVELOPMENT_GROUND6", "AAA3-grounds-013"),
        entry("ASSURED_MANDATORY|DEATH_OF_TENANT_GROUND7", "AAA3-grounds-014"),
        entry("ASSURED_MANDATORY|ANTISOCIAL_BEHAVIOUR_GROUND7A", "AAA3-grounds-015"),
        entry("ASSURED_MANDATORY|NO_RIGHT_TO_RENT_GROUND7B", "AAA3-grounds-016"),
        entry("ASSURED_MANDATORY|SERIOUS_RENT_ARREARS_GROUND8", "AAA3-grounds-001"),
        entry("ASSURED_DISCRETIONARY|ALTERNATIVE_ACCOMMODATION_GROUND9", "AAA3-grounds-037"),
        entry("ASSURED_DISCRETIONARY|RENT_ARREARS_GROUND10", "AAA3-grounds-038"),
        entry("ASSURED_DISCRETIONARY|PERSISTENT_DELAY_GROUND11", "AAA3-grounds-039"),
        entry("ASSURED_DISCRETIONARY|BREACH_TENANCY_GROUND12", "AAA3-grounds-040"),
        entry("ASSURED_DISCRETIONARY|DETERIORATION_PROPERTY_GROUND13", "AAA3-grounds-041"),
        entry("ASSURED_DISCRETIONARY|NUISANCE_ANNOYANCE_GROUND14", "AAA3-grounds-042"),
        entry("ASSURED_DISCRETIONARY|DOMESTIC_VIOLENCE_GROUND14A", "AAA3-grounds-043"),
        entry("ASSURED_DISCRETIONARY|OFFENCE_RIOT_GROUND14ZA", "AAA3-grounds-044"),
        entry("ASSURED_DISCRETIONARY|DETERIORATION_FURNITURE_GROUND15", "AAA3-grounds-045"),
        entry("ASSURED_DISCRETIONARY|EMPLOYEE_LANDLORD_GROUND16", "AAA3-grounds-047"),
        entry("ASSURED_DISCRETIONARY|FALSE_STATEMENT_GROUND17", "AAA3-grounds-046"),
        entry("ASSURED_OTHER|OTHER", GENERIC_OTHER_GROUND_TYPE),

        // England assured tenancy (private landlord journey)
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_1", GENERIC_OTHER_GROUND_TYPE),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_1B", "AAA3-grounds-005"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_2", "AAA3-grounds-006"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_2ZA", "AAA3-grounds-007"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_2ZC", "AAA3-grounds-008"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_4", "AAA3-grounds-009"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_5", "AAA3-grounds-012"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_6", "AAA3-grounds-013"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_7", "AAA3-grounds-014"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_7A", "AAA3-grounds-015"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_7B", "AAA3-grounds-016"),
        entry("PRIVATE_LANDLORD_ASSURED_MANDATORY|GROUND_8", "AAA3-grounds-001"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_9", "AAA3-grounds-037"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_10", "AAA3-grounds-038"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_11", "AAA3-grounds-039"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_12", "AAA3-grounds-040"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_13", "AAA3-grounds-041"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_14", "AAA3-grounds-042"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_14A", "AAA3-grounds-043"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_14ZA", "AAA3-grounds-044"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_15", "AAA3-grounds-045"),
        entry("PRIVATE_LANDLORD_ASSURED_DISCRETIONARY|GROUND_17", "AAA3-grounds-046"),
        entry("PRIVATE_LANDLORD_ASSURED_OTHER|OTHER", GENERIC_OTHER_GROUND_TYPE),

        // England secure or flexible tenancy
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|RENT_ARREARS_OR_BREACH_OF_TENANCY", "AAA3-grounds-017"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|NUISANCE_OR_IMMORAL_USE", "AAA3-grounds-018"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|DOMESTIC_VIOLENCE", "AAA3-grounds-019"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|RIOT_OFFENCE", "AAA3-grounds-020"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|PROPERTY_DETERIORATION", "AAA3-grounds-021"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|FURNITURE_DETERIORATION", "AAA3-grounds-022"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|TENANCY_OBTAINED_BY_FALSE_STATEMENT", "AAA3-grounds-023"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|PREMIUM_PAID_MUTUAL_EXCHANGE", "AAA3-grounds-024"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|UNREASONABLE_CONDUCT_TIED_ACCOMMODATION", "AAA3-grounds-025"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY|REFUSAL_TO_MOVE_BACK", "AAA3-grounds-026"),
        entry("SECURE_OR_FLEXIBLE_MANDATORY_ALT|OVERCROWDING", "AAA3-grounds-027"),
        entry("SECURE_OR_FLEXIBLE_MANDATORY_ALT|LANDLORD_WORKS", "AAA3-grounds-028"),
        entry("SECURE_OR_FLEXIBLE_MANDATORY_ALT|PROPERTY_SOLD", "AAA3-grounds-029"),
        entry("SECURE_OR_FLEXIBLE_MANDATORY_ALT|CHARITABLE_LANDLORD", "AAA3-grounds-030"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT|TIED_ACCOMMODATION_NEEDED_FOR_EMPLOYEE", "AAA3-grounds-031"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT|ADAPTED_ACCOMMODATION", "AAA3-grounds-032"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT|HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES", "AAA3-grounds-033"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT|SPECIAL_NEEDS_ACCOMMODATION", "AAA3-grounds-034"),
        entry("SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT|UNDER_OCCUPYING_AFTER_SUCCESSION", "AAA3-grounds-035"),
        entry("SECURE_OR_FLEXIBLE_OTHER|OTHER", GENERIC_OTHER_GROUND_TYPE),

        // Wales secure contract
        // FAILURE_TO_GIVE_UP_POSSESSION_S170 has no key until the BA confirms whether it is section 165 (060)
        entry("WALES_SECURE_MANDATORY|LANDLORD_NOTICE_S186", "AAA3-grounds-055"),
        entry("WALES_SECURE_MANDATORY|FAILURE_TO_GIVE_UP_POSSESSION_S191", "AAA3-grounds-057"),
        entry("WALES_SECURE_MANDATORY|LANDLORD_NOTICE_S199", "AAA3-grounds-058"),
        entry("WALES_SECURE_DISCRETIONARY|RENT_ARREARS_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_SECURE_DISCRETIONARY|ANTISOCIAL_BEHAVIOUR_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_SECURE_DISCRETIONARY|OTHER_BREACH_OF_CONTRACT_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_SECURE_DISCRETIONARY|ESTATE_MANAGEMENT_GROUNDS_S160", ESTATE_MANAGEMENT_GROUND_TYPE),

        // Wales standard contract
        entry("WALES_STANDARD_OTHER_MANDATORY|FAILURE_TO_GIVE_UP_POSSESSION_S170", "AAA3-grounds-052"),
        entry("WALES_STANDARD_OTHER_MANDATORY|LANDLORD_NOTICE_PERIODIC_S178", "AAA3-grounds-053"),
        entry("WALES_STANDARD_OTHER_MANDATORY|SERIOUS_ARREARS_PERIODIC_S181", "AAA3-grounds-054"),
        entry("WALES_STANDARD_OTHER_MANDATORY|LANDLORD_NOTICE_FT_END_S186", "AAA3-grounds-055"),
        entry("WALES_STANDARD_OTHER_MANDATORY|SERIOUS_ARREARS_FIXED_TERM_S187", "AAA3-grounds-056"),
        entry("WALES_STANDARD_OTHER_MANDATORY|FAIL_TO_GIVE_UP_BREAK_NOTICE_S191", "AAA3-grounds-057"),
        entry("WALES_STANDARD_OTHER_MANDATORY|LANDLORD_BREAK_CLAUSE_S199", "AAA3-grounds-058"),
        entry("WALES_STANDARD_OTHER_MANDATORY|CONVERTED_FIXED_TERM_SCH12_25B2", "AAA3-grounds-059"),
        entry("WALES_STANDARD_OTHER_DISCRETIONARY|RENT_ARREARS_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_STANDARD_OTHER_DISCRETIONARY|ANTISOCIAL_BEHAVIOUR_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_STANDARD_OTHER_DISCRETIONARY|OTHER_BREACH_OF_CONTRACT_S157", BREACH_OF_CONTRACT_S157_GROUND_TYPE),
        entry("WALES_STANDARD_OTHER_DISCRETIONARY|ESTATE_MANAGEMENT_GROUNDS_S160", ESTATE_MANAGEMENT_GROUND_TYPE)
    );

    // Sub-grounds that PCS saves as a ground row of their own: key = code
    private static final Map<String, String> ANTISOCIAL_CONDITION_SUB_GROUNDS = Map.of(
        "S84A_CONDITION_1", "AAA3-sub-grounds-003",
        "S84A_CONDITION_2", "AAA3-sub-grounds-004",
        "S84A_CONDITION_3", "AAA3-sub-grounds-005",
        "S84A_CONDITION_4", "AAA3-sub-grounds-006",
        "S84A_CONDITION_5", "AAA3-sub-grounds-007"
    );

    private static final Map<String, String> ESTATE_MANAGEMENT_SUB_GROUNDS = Map.of(
        "BUILDING_WORKS", "AAA3-sub-grounds-008",
        "REDEVELOPMENT_SCHEMES", "AAA3-sub-grounds-009",
        "CHARITIES", "AAA3-sub-grounds-010",
        "DISABLED_SUITABLE_DWELLING", "AAA3-sub-grounds-011",
        "HOUSING_ASSOCIATIONS_AND_TRUSTS", "AAA3-sub-grounds-012",
        "SPECIAL_NEEDS_DWELLINGS", "AAA3-sub-grounds-013",
        "RESERVE_SUCCESSORS", "AAA3-sub-grounds-014",
        "JOINT_CONTRACT_HOLDERS", "AAA3-sub-grounds-015",
        "OTHER_ESTATE_MANAGEMENT_REASONS", "AAA3-sub-grounds-016"
    );

    private static final Map<String, List<GroundRef>> GROUNDS_BY_TYPE_KEY = groundsByTypeKey();

    private GroundsKeyMapper() {
    }

    /**
     * The grounds type key for a ground. The introductory/demoted/other journey is keyed by tenancy type,
     * not code: introductory and demoted tenancies have a key of their own, and an OTHER tenancy takes the
     * generic "other" ground. A section 84A condition or
     * an estate management ground takes its parent's type key.
     */
    public static Optional<String> groundsTypeKey(ClaimGroundCategory category, String code,
                                                  CombinedLicenceType tenancyType) {
        if (category == null || code == null) {
            return Optional.empty();
        }
        return switch (category) {
            case INTRODUCTORY_DEMOTED_OTHER, INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS -> tenancyGroundTypeKey(tenancyType);
            case SECURE_OR_FLEXIBLE_ANTISOCIAL -> ANTISOCIAL_CONDITION_SUB_GROUNDS.containsKey(code)
                ? Optional.of(ABSOLUTE_ANTISOCIAL_GROUND_TYPE) : Optional.empty();
            case WALES_SECURE_ESTATE_MANAGEMENT, WALES_STANDARD_OTHER_ESTATE_MANAGEMENT ->
                ESTATE_MANAGEMENT_SUB_GROUNDS.containsKey(code)
                    ? Optional.of(ESTATE_MANAGEMENT_GROUND_TYPE) : Optional.empty();
            default -> Optional.ofNullable(TYPE_KEYS.get(category.name() + "|" + code));
        };
    }

    private static Optional<String> tenancyGroundTypeKey(CombinedLicenceType tenancyType) {
        if (tenancyType == null) {
            return Optional.empty();
        }
        return switch (tenancyType) {
            case INTRODUCTORY_TENANCY -> Optional.of(INTRODUCTORY_TENANCY_GROUND_TYPE);
            case DEMOTED_TENANCY -> Optional.of(DEMOTED_TENANCY_GROUND_TYPE);
            case OTHER -> Optional.of(GENERIC_OTHER_GROUND_TYPE);
            default -> Optional.empty();
        };
    }

    /**
     * The sub-ground keys for a ground. Secure/flexible ground 1 has rent arrears and/or a breach of tenancy
     * (a non-empty reason); a section 84A condition or an estate management ground is its own sub-ground.
     * Everything else has none.
     */
    public static Set<String> subGroundKeys(ClaimGroundCategory category, String code,
                                            boolean isRentArrears, boolean hasReason) {
        if (category == null || code == null) {
            return Set.of();
        }
        return switch (category) {
            case SECURE_OR_FLEXIBLE_DISCRETIONARY -> groundOneSubGroundKeys(code, isRentArrears, hasReason);
            case SECURE_OR_FLEXIBLE_ANTISOCIAL -> singleKey(ANTISOCIAL_CONDITION_SUB_GROUNDS.get(code));
            case WALES_SECURE_ESTATE_MANAGEMENT, WALES_STANDARD_OTHER_ESTATE_MANAGEMENT ->
                singleKey(ESTATE_MANAGEMENT_SUB_GROUNDS.get(code));
            default -> Set.of();
        };
    }

    private static Set<String> groundOneSubGroundKeys(String code, boolean isRentArrears, boolean hasReason) {
        if (!"RENT_ARREARS_OR_BREACH_OF_TENANCY".equals(code)) {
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

    private static Set<String> singleKey(String key) {
        return key == null ? Set.of() : Set.of(key);
    }

    /**
     * A PCS ground as PCS saves it: its category and code.
     */
    public record GroundRef(ClaimGroundCategory category, String code) {
    }

    /**
     * Reads a saved ground back from its MRD keys, the reverse of {@link #groundsTypeKey} and
     * {@link #subGroundKeys}. Several PCS grounds can share a ground type key (the same ground on the legal rep
     * and private landlord journeys, or the three Wales section 157 grounds under 051), so where the keys match
     * more than one ground, only the ones in the saved ground's own category (its journey) count. Returns empty
     * when the keys still don't point to exactly one ground, or there is no key, so the caller can fall back to
     * the legacy category and code.
     *
     * @param typeKey       the saved {@code grounds_type_key}
     * @param subGroundKeys the saved sub-ground keys; only read for a ground type whose rows are sub-grounds
     * @param journey       the saved category, used only to choose between grounds that share a key
     */
    public static Optional<GroundRef> groundFor(String typeKey, Supplier<Set<String>> subGroundKeys,
                                                ClaimGroundCategory journey) {
        if (typeKey == null) {
            return Optional.empty();
        }
        List<GroundRef> candidates = switch (typeKey) {
            case ABSOLUTE_ANTISOCIAL_GROUND_TYPE, ESTATE_MANAGEMENT_GROUND_TYPE ->
                groundsUnderParent(typeKey, subGroundKeys.get());
            default -> GROUNDS_BY_TYPE_KEY.getOrDefault(typeKey, List.of());
        };
        List<GroundRef> matches = journey == null
            ? candidates
            : candidates.stream().filter(ground -> ground.category() == journey).toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    /**
     * Every ground that has a key of its own, for checking that each one reads back as itself.
     */
    static List<GroundRef> groundsWithKeys() {
        List<GroundRef> grounds = new ArrayList<>();
        GROUNDS_BY_TYPE_KEY.values().forEach(grounds::addAll);
        ANTISOCIAL_CONDITION_SUB_GROUNDS.keySet()
            .forEach(code -> grounds.add(new GroundRef(ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL, code)));
        ESTATE_MANAGEMENT_SUB_GROUNDS.keySet().forEach(code -> {
            grounds.add(new GroundRef(ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT, code));
            grounds.add(new GroundRef(ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT, code));
        });
        return grounds;
    }

    // A section 84A condition or estate management ground row carries its parent's type key, so its sub-ground
    // says which one it is. An estate management row with no sub-ground is the section 160 ground itself.
    private static List<GroundRef> groundsUnderParent(String typeKey, Set<String> subGroundKeys) {
        Set<String> keys = subGroundKeys == null ? Set.of() : subGroundKeys;
        if (keys.isEmpty()) {
            return ESTATE_MANAGEMENT_GROUND_TYPE.equals(typeKey)
                ? GROUNDS_BY_TYPE_KEY.getOrDefault(typeKey, List.of()) : List.of();
        }
        if (keys.size() > 1) {
            return List.of();
        }
        String subGroundKey = keys.iterator().next();
        boolean antisocial = ABSOLUTE_ANTISOCIAL_GROUND_TYPE.equals(typeKey);
        Map<String, String> subGrounds = antisocial ? ANTISOCIAL_CONDITION_SUB_GROUNDS : ESTATE_MANAGEMENT_SUB_GROUNDS;
        List<ClaimGroundCategory> categories = antisocial
            ? List.of(ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL)
            : List.of(ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT,
                      ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT);
        return subGrounds.entrySet().stream()
            .filter(entry -> entry.getValue().equals(subGroundKey))
            .flatMap(entry -> categories.stream().map(category -> new GroundRef(category, entry.getKey())))
            .toList();
    }

    private static Map<String, List<GroundRef>> groundsByTypeKey() {
        Map<String, List<GroundRef>> byKey = new HashMap<>();
        TYPE_KEYS.forEach((ground, key) -> {
            String[] categoryAndCode = ground.split("\\|");
            byKey.computeIfAbsent(key, k -> new ArrayList<>())
                .add(new GroundRef(ClaimGroundCategory.valueOf(categoryAndCode[0]), categoryAndCode[1]));
        });
        return byKey;
    }
}
