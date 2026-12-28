package uk.gov.hmcts.reform.pcs.paperscan.review;

import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureAntisocialAdditionalGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.ASSURED_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.ASSURED_MANDATORY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.ASSURED_OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.SECURE_OR_FLEXIBLE_MANDATORY_ALT;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.SECURE_OR_FLEXIBLE_OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_SECURE_MANDATORY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.WALES_STANDARD_OTHER_MANDATORY;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.ANTISOCIAL_BEHAVIOUR;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.FORMER_TENANT_DIED;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.LANDLORD_OR_FAMILY_TO_MOVE_IN;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.LANDLORD_TO_SELL;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.OTHER;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.OTHER_BREACH_OF_TENANCY;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.RENT_ARREARS;
import static uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground.UNLAWFUL_PURPOSES;

/**
 * The grounds for possession the review offers, which are the ones the online claim offers for the same country,
 * tenancy and claimant, and how each is saved: under the category and code the online claim files it under, and as a
 * rent arrears ground where the online claim does. A ground is also paired with the N5 ticks that unambiguously mean
 * it, which is how a scan pre-selects grounds. Rent arrears is paired only where the online claim has one ground for
 * it, as the choice between its mandatory and discretionary grounds is the caseworker's.
 */
public final class PaperGrounds {

    /** The grounds an online claim offers for a kind of tenancy, claimant and country. */
    public enum Family {
        ASSURED,
        ASSURED_PRIVATE_LANDLORD,
        SECURE_OR_FLEXIBLE,
        INTRODUCTORY_DEMOTED_OTHER,
        WALES_STANDARD,
        WALES_SECURE
    }

    /**
     * A ground the review offers. The value is what the answers hold, the category and code are what the claim
     * is saved with.
     */
    public record Ground(String value, String label, String group, ClaimGroundCategory category, String code,
                         boolean rentArrears, boolean needsDescription, Set<N5Ground> n5Grounds) {
    }

    static final String MANDATORY = "Mandatory grounds";
    static final String DISCRETIONARY = "Discretionary grounds";
    static final String ANTISOCIAL = "Antisocial behaviour grounds";
    static final String ESTATE_MANAGEMENT = "Estate management grounds";
    static final String OTHER_GROUNDS = "Other grounds";

    static final String SECURE_RENT_ARREARS = "SECURE_RENT_ARREARS";
    static final String SECURE_BREACH_OF_TENANCY = "SECURE_BREACH_OF_TENANCY";

    private static final String RENT_ARREARS_OR_BREACH_OF_TENANCY = "RENT_ARREARS_OR_BREACH_OF_TENANCY";
    private static final String OTHER_CODE = AssuredAdditionalOtherGround.OTHER.name();

    private static final Map<Family, List<Ground>> CATALOGUE = catalogue();

    private PaperGrounds() {
    }

    public static List<Ground> grounds(Family family) {
        return CATALOGUE.get(family);
    }

    /**
     * The grounds that apply to a claim. It is empty until the country and the type of tenancy are known.
     */
    public static Optional<Family> family(String country, String tenancyType, String walesType,
                                          String claimantType) {
        boolean privateLandlord = ClaimantType.PRIVATE_LANDLORD.name().equals(claimantType);
        if (LegislativeCountry.WALES.name().equals(country)) {
            return Arrays.stream(OccupationLicenceTypeWales.values())
                .filter(type -> type.name().equals(walesType))
                .findFirst()
                .map(type -> walesFamily(type, privateLandlord));
        }
        if (!LegislativeCountry.ENGLAND.name().equals(country)) {
            return Optional.empty();
        }
        return Arrays.stream(TenancyLicenceType.values())
            .filter(type -> type.name().equals(tenancyType))
            .findFirst()
            .map(type -> englandFamily(type, privateLandlord));
    }

    private static Family walesFamily(OccupationLicenceTypeWales type, boolean privateLandlord) {
        return switch (type) {
            case SECURE_CONTRACT -> Family.WALES_SECURE;
            case STANDARD_CONTRACT -> Family.WALES_STANDARD;
            case OTHER -> privateLandlord ? Family.INTRODUCTORY_DEMOTED_OTHER : Family.WALES_STANDARD;
        };
    }

    private static Family englandFamily(TenancyLicenceType type, boolean privateLandlord) {
        return switch (type) {
            case ASSURED_TENANCY -> privateLandlord ? Family.ASSURED_PRIVATE_LANDLORD : Family.ASSURED;
            case SECURE_TENANCY, FLEXIBLE_TENANCY -> Family.SECURE_OR_FLEXIBLE;
            case INTRODUCTORY_TENANCY, DEMOTED_TENANCY, OTHER -> Family.INTRODUCTORY_DEMOTED_OTHER;
        };
    }

    /**
     * Which family each country, tenancy type and kind of claimant uses, as "COUNTRY.TENANCY.CLAIMANT" where the
     * claimant is PRIVATE_LANDLORD or OTHER.
     */
    public static Map<String, String> familyKeys() {
        Map<String, String> keys = new LinkedHashMap<>();
        for (String claimant : List.of(ClaimantType.PRIVATE_LANDLORD.name(), "OTHER")) {
            for (TenancyLicenceType type : TenancyLicenceType.values()) {
                family(LegislativeCountry.ENGLAND.name(), type.name(), null, claimant).ifPresent(
                    family -> keys.put("ENGLAND.%s.%s".formatted(type.name(), claimant), family.name()));
            }
            for (OccupationLicenceTypeWales type : OccupationLicenceTypeWales.values()) {
                family(LegislativeCountry.WALES.name(), null, type.name(), claimant).ifPresent(
                    family -> keys.put("WALES.%s.%s".formatted(type.name(), claimant), family.name()));
            }
        }
        return keys;
    }

    public static Set<Ground> chosen(Family family, Collection<String> values) {
        Set<Ground> chosen = new LinkedHashSet<>();
        grounds(family).stream().filter(ground -> values.contains(ground.value())).forEach(chosen::add);
        return chosen;
    }

    /**
     * The grounds of the family that are chosen when the review starts: the ones an N5 tick means, and the ones the
     * N119's reasons name by number. A number that two grounds share, as the rent arrears and the breach of a secure
     * tenancy share ground 1, chooses neither when a tick has chosen one of them.
     */
    public static Set<String> preselected(Family family, Set<N5Ground> ticked, Collection<String> named) {
        Set<String> values = new LinkedHashSet<>(ticks(family, ticked));
        List<Ground> offered = grounds(family);
        for (String number : named == null ? List.<String>of() : named) {
            List<Ground> numbered = offered.stream()
                .filter(ground -> PaperGroundReasons.number(ground).filter(number::equalsIgnoreCase).isPresent())
                .toList();
            if (numbered.stream().noneMatch(ground -> values.contains(ground.value()))) {
                numbered.forEach(ground -> values.add(ground.value()));
            }
        }
        return values;
    }

    /**
     * The grounds of the family that an N5 tick means.
     */
    public static Set<String> ticks(Family family, Set<N5Ground> ticked) {
        Set<String> values = new LinkedHashSet<>();
        grounds(family).stream().filter(ground -> ground.n5Grounds().stream().anyMatch(ticked::contains))
            .forEach(ground -> values.add(ground.value()));
        return values;
    }

    public static boolean needsDescription(Family family, Collection<String> values) {
        return chosen(family, values).stream().anyMatch(Ground::needsDescription);
    }

    /**
     * The claim grounds a claim is saved with. A ground that two answers share, as the rent arrears and the breach
     * of a secure tenancy do, is one row that is a rent arrears ground if either is and has the reasons of both. A
     * Wales estate management
     * ground is saved with the section 160 ground the online claim saves it under.
     */
    public static List<ClaimGroundEntity> entities(Family family, Collection<String> values, String description) {
        return entities(family, values, description, Map.of());
    }

    /**
     * As {@link #entities(Family, Collection, String)}, with the reason for each ground, by the ground's value, that
     * the online claim keeps for it.
     */
    public static List<ClaimGroundEntity> entities(Family family, Collection<String> values, String description,
                                                   Map<String, String> reasons) {
        Map<String, ClaimGroundEntity> rows = new LinkedHashMap<>();
        Map<String, Set<String>> texts = new HashMap<>();
        boolean estateManagement = false;
        for (Ground ground : chosen(family, values)) {
            String rowKey = ground.category() + ground.code();
            ClaimGroundEntity row = rows.get(rowKey);
            if (row == null) {
                if (reasons.get(ground.value()) != null) {
                    texts.computeIfAbsent(rowKey, key -> new LinkedHashSet<>()).add(reasons.get(ground.value()));
                }
                rows.put(rowKey, ClaimGroundEntity.builder()
                    .category(ground.category())
                    .code(ground.code())
                    .reason(reasons.get(ground.value()))
                    .description(ground.needsDescription() ? description : null)
                    .isRentArrears(ground.rentArrears())
                    .build());
            } else {
                if (ground.rentArrears()) {
                    row.setIsRentArrears(true);
                }
                String reason = reasons.get(ground.value());
                if (reason != null && texts.computeIfAbsent(rowKey, key -> new LinkedHashSet<>()).add(reason)) {
                    row.setReason(row.getReason() == null ? reason : row.getReason() + "\n\n" + reason);
                }
            }
            estateManagement |= ESTATE_MANAGEMENT.equals(ground.group());
        }
        if (estateManagement) {
            ClaimGroundCategory category = family == Family.WALES_SECURE ? WALES_SECURE_DISCRETIONARY
                : WALES_STANDARD_OTHER_DISCRETIONARY;
            String code = DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160.name();
            rows.putIfAbsent(category + code, ClaimGroundEntity.builder()
                .category(category).code(code).isRentArrears(false).build());
        }
        return new ArrayList<>(rows.values());
    }

    /**
     * Whether the family asks, as the online claim does, if the claim is due to rent arrears.
     */
    public static boolean asksIfDueToRentArrears(Family family) {
        return family == Family.ASSURED || family == Family.ASSURED_PRIVATE_LANDLORD;
    }

    private static Map<Family, List<Ground>> catalogue() {
        Map<Family, List<Ground>> catalogue = new EnumMap<>(Family.class);
        catalogue.put(Family.ASSURED, assured());
        catalogue.put(Family.ASSURED_PRIVATE_LANDLORD, assuredPrivateLandlord());
        catalogue.put(Family.SECURE_OR_FLEXIBLE, secureOrFlexible());
        catalogue.put(Family.INTRODUCTORY_DEMOTED_OTHER, introductoryDemotedOther());
        catalogue.put(Family.WALES_STANDARD, walesStandard());
        catalogue.put(Family.WALES_SECURE, walesSecure());
        return catalogue;
    }

    private static List<Ground> assured() {
        List<Ground> grounds = new ArrayList<>();
        Map<String, N5Ground> ticks = Map.of(
            AssuredMandatoryGround.OWNER_OCCUPIER_GROUND1.name(), LANDLORD_OR_FAMILY_TO_MOVE_IN,
            AssuredMandatoryGround.DEATH_OF_TENANT_GROUND7.name(), FORMER_TENANT_DIED,
            AssuredDiscretionaryGround.BREACH_TENANCY_GROUND12.name(), OTHER_BREACH_OF_TENANCY,
            AssuredDiscretionaryGround.NUISANCE_ANNOYANCE_GROUND14.name(), UNLAWFUL_PURPOSES,
            OTHER_CODE, OTHER);
        for (AssuredMandatoryGround ground : AssuredMandatoryGround.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), MANDATORY, ASSURED_MANDATORY, ground.name(),
                               ground == AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8, false, ticks));
        }
        for (AssuredDiscretionaryGround ground : AssuredDiscretionaryGround.values()) {
            boolean rentArrears = ground == AssuredDiscretionaryGround.RENT_ARREARS_GROUND10
                || ground == AssuredDiscretionaryGround.PERSISTENT_DELAY_GROUND11;
            grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY, ASSURED_DISCRETIONARY, ground.name(),
                               rentArrears, false, ticks));
        }
        grounds.add(ground(OTHER_CODE, AssuredAdditionalOtherGround.OTHER.getLabel(), OTHER_GROUNDS, ASSURED_OTHER,
                           OTHER_CODE, false, true, ticks));
        return grounds;
    }

    private static List<Ground> assuredPrivateLandlord() {
        Map<String, N5Ground> ticks = Map.of(
            PrivateLandlordAssuredGround.GROUND_1.name(), LANDLORD_OR_FAMILY_TO_MOVE_IN,
            PrivateLandlordAssuredGround.GROUND_1A.name(), LANDLORD_TO_SELL,
            PrivateLandlordAssuredGround.GROUND_7.name(), FORMER_TENANT_DIED,
            PrivateLandlordAssuredGround.GROUND_12.name(), OTHER_BREACH_OF_TENANCY,
            PrivateLandlordAssuredGround.OTHER.name(), OTHER);
        List<Ground> grounds = new ArrayList<>();
        for (PrivateLandlordAssuredGround ground : PrivateLandlordAssuredGround.values()) {
            boolean other = ground == PrivateLandlordAssuredGround.OTHER;
            String group = other ? OTHER_GROUNDS
                : ground.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY
                ? MANDATORY : DISCRETIONARY;
            grounds.add(ground(ground.name(), ground.getLegalRepLabel(), group, ground.getCategory(), ground.name(),
                               ground.isRentArrears(), other, ticks));
        }
        return grounds;
    }

    private static List<Ground> secureOrFlexible() {
        Map<String, N5Ground> ticks = Map.of(
            SECURE_RENT_ARREARS, RENT_ARREARS,
            SECURE_BREACH_OF_TENANCY, OTHER_BREACH_OF_TENANCY,
            SecureOrFlexibleDiscretionaryGrounds.NUISANCE_OR_IMMORAL_USE.name(), UNLAWFUL_PURPOSES,
            OTHER_CODE, OTHER);
        List<Ground> grounds = new ArrayList<>();
        grounds.add(ground(SECURE_RENT_ARREARS, "Rent arrears (ground 1)", DISCRETIONARY,
                           SECURE_OR_FLEXIBLE_DISCRETIONARY, RENT_ARREARS_OR_BREACH_OF_TENANCY, true, false, ticks));
        grounds.add(ground(SECURE_BREACH_OF_TENANCY, "Breach of the tenancy (ground 1)", DISCRETIONARY,
                           SECURE_OR_FLEXIBLE_DISCRETIONARY, RENT_ARREARS_OR_BREACH_OF_TENANCY, false, false, ticks));
        for (SecureOrFlexibleDiscretionaryGrounds ground : SecureOrFlexibleDiscretionaryGrounds.values()) {
            if (ground != SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY) {
                grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY,
                                   SECURE_OR_FLEXIBLE_DISCRETIONARY, ground.name(), false, false, ticks));
            }
        }
        for (SecureAntisocialAdditionalGrounds ground : SecureAntisocialAdditionalGrounds.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), ANTISOCIAL, SECURE_OR_FLEXIBLE_ANTISOCIAL,
                               ground.name(), false, false, ticks));
        }
        for (SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm ground
            : SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY,
                               SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT, ground.name(), false, false, ticks));
        }
        for (SecureOrFlexibleMandatoryGroundsAlternativeAccomm ground
            : SecureOrFlexibleMandatoryGroundsAlternativeAccomm.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), MANDATORY, SECURE_OR_FLEXIBLE_MANDATORY_ALT,
                               ground.name(), false, false, ticks));
        }
        grounds.add(ground(OTHER_CODE, AssuredAdditionalOtherGround.OTHER.getLabel(), OTHER_GROUNDS,
                           SECURE_OR_FLEXIBLE_OTHER, OTHER_CODE, false, true, ticks));
        return grounds;
    }

    private static List<Ground> introductoryDemotedOther() {
        Map<String, N5Ground> ticks = Map.of(
            IntroductoryDemotedOrOtherGrounds.RENT_ARREARS.name(), RENT_ARREARS,
            IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY.name(), OTHER_BREACH_OF_TENANCY,
            IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL.name(), ANTISOCIAL_BEHAVIOUR,
            IntroductoryDemotedOrOtherGrounds.OTHER.name(), OTHER);
        List<Ground> grounds = new ArrayList<>();
        for (IntroductoryDemotedOrOtherGrounds ground : IntroductoryDemotedOrOtherGrounds.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY, INTRODUCTORY_DEMOTED_OTHER,
                               ground.name(), ground == IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                               ground == IntroductoryDemotedOrOtherGrounds.OTHER, ticks));
        }
        return grounds;
    }

    private static List<Ground> walesStandard() {
        Map<String, N5Ground> ticks = walesTicks();
        List<Ground> grounds = new ArrayList<>();
        for (MandatoryGroundWales ground : MandatoryGroundWales.values()) {
            boolean rentArrears = ground == MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181
                || ground == MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187;
            grounds.add(ground(ground.name(), ground.getLabel(), MANDATORY, WALES_STANDARD_OTHER_MANDATORY,
                               ground.name(), rentArrears, false, ticks));
        }
        for (DiscretionaryGroundWales ground : DiscretionaryGroundWales.values()) {
            if (ground != DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160) {
                grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY,
                                   WALES_STANDARD_OTHER_DISCRETIONARY, ground.name(),
                                   ground == DiscretionaryGroundWales.RENT_ARREARS_S157, false, ticks));
            }
        }
        for (EstateManagementGroundsWales ground : EstateManagementGroundsWales.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), ESTATE_MANAGEMENT,
                               WALES_STANDARD_OTHER_ESTATE_MANAGEMENT, ground.name(), false, false, ticks));
        }
        return grounds;
    }

    private static List<Ground> walesSecure() {
        Map<String, N5Ground> ticks = walesTicks();
        List<Ground> grounds = new ArrayList<>();
        for (SecureContractMandatoryGroundsWales ground : SecureContractMandatoryGroundsWales.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), MANDATORY, WALES_SECURE_MANDATORY, ground.name(),
                               false, false, ticks));
        }
        for (SecureContractDiscretionaryGroundsWales ground : SecureContractDiscretionaryGroundsWales.values()) {
            if (ground != SecureContractDiscretionaryGroundsWales.ESTATE_MANAGEMENT_GROUNDS_S160) {
                grounds.add(ground(ground.name(), ground.getLabel(), DISCRETIONARY, WALES_SECURE_DISCRETIONARY,
                                   ground.name(), ground == SecureContractDiscretionaryGroundsWales.RENT_ARREARS_S157,
                                   false, ticks));
            }
        }
        for (EstateManagementGroundsWales ground : EstateManagementGroundsWales.values()) {
            grounds.add(ground(ground.name(), ground.getLabel(), ESTATE_MANAGEMENT,
                               WALES_SECURE_ESTATE_MANAGEMENT, ground.name(), false, false, ticks));
        }
        return grounds;
    }

    private static Map<String, N5Ground> walesTicks() {
        return Map.of(
            DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157.name(), ANTISOCIAL_BEHAVIOUR,
            DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.name(), OTHER_BREACH_OF_TENANCY);
    }

    private static Ground ground(String value, String label, String group, ClaimGroundCategory category,
                                 String code, boolean rentArrears, boolean needsDescription,
                                 Map<String, N5Ground> ticks) {
        Set<N5Ground> n5 = ticks.containsKey(value) ? EnumSet.of(ticks.get(value)) : EnumSet.noneOf(N5Ground.class);
        return new Ground(value, label, group, category, code, rentArrears, needsDescription, n5);
    }
}
