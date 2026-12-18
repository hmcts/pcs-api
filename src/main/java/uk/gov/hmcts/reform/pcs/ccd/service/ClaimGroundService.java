package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalMandatoryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.RentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsOrBreachOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesSecureClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.WalesStandardClaimGroundService;
import uk.gov.hmcts.reform.pcs.ccd.service.refdata.GroundsKeyMapper;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround.PERSISTENT_DELAY_GROUND11;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround.RENT_ARREARS_GROUND10;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds.RENT_ARREARS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherNoGrounds.NO_GROUNDS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsOrBreachOfTenancy.BREACH_OF_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY;

@Service
@AllArgsConstructor
@Slf4j
public class ClaimGroundService {

    private final WalesSecureClaimGroundService walesSecureClaimGroundService;
    private final WalesStandardClaimGroundService walesStandardClaimGroundService;
    private final PrivateLandlordClaimGroundService privateLandlordClaimGroundService;

    public List<ClaimGroundEntity> createClaimGroundEntities(PCSCase pcsCase) {
        List<ClaimGroundEntity> grounds = buildGrounds(pcsCase);
        CombinedLicenceType tenancyType = tenancyType(pcsCase);
        grounds.forEach(ground -> setGroundsKeys(ground, tenancyType));
        return grounds;
    }

    private List<ClaimGroundEntity> buildGrounds(PCSCase pcsCase) {

        if (LegislativeCountry.WALES.equals(pcsCase.getLegislativeCountry())) {
            OccupationLicenceDetailsWales licenceDetails = pcsCase.getOccupationLicenceDetailsWales();
            OccupationLicenceTypeWales licenceType = licenceDetails.getOccupationLicenceTypeWales();

            return switch (licenceType) {
                case SECURE_CONTRACT -> walesSecureClaimGroundService.createClaimGroundEntities(pcsCase);
                case STANDARD_CONTRACT, OTHER -> walesStandardClaimGroundService.createClaimGroundEntities(pcsCase);
            };
        }

        TenancyLicenceDetails tenancyDetails = pcsCase.getTenancyLicenceDetails();
        CombinedLicenceType tenancyLicenceType = tenancyDetails.combinedLicenceType();

        return switch (tenancyLicenceType) {
            case ASSURED_TENANCY -> pcsCase.isPrivateLandlordCase()
                ? privateLandlordClaimGroundService.assuredGrounds(pcsCase)
                : getAssuredTenancyGroundsWithReason(pcsCase);
            case REGULATED_TENANCY -> privateLandlordClaimGroundService.regulatedGrounds(pcsCase);
            case INTRODUCTORY_TENANCY, DEMOTED_TENANCY, EXCLUDED_TENANCY, OTHER ->
                getIntroductoryDemotedOtherTenancyGroundsWithReason(pcsCase);
            case SECURE_TENANCY, FLEXIBLE_TENANCY ->
                getSecureFlexibleTenancyGroundsWithReason(pcsCase);
            case SECURE_CONTRACT, STANDARD_CONTRACT -> throw new IllegalStateException(
                "Tenancy type " + tenancyLicenceType + " is for a property in Wales");
        };
    }

    private CombinedLicenceType tenancyType(PCSCase pcsCase) {
        if (LegislativeCountry.WALES.equals(pcsCase.getLegislativeCountry())) {
            return pcsCase.getOccupationLicenceDetailsWales().getOccupationLicenceTypeWales().getCombinedLicenceType();
        }
        return pcsCase.getTenancyLicenceDetails().combinedLicenceType();
    }

    /**
     * Saves the MRD grounds type key alongside the legacy code and category, and the sub-ground keys for
     * secure/flexible ground 1. Grounds with no mapping get no key until the full DA mapping is available.
     */
    private void setGroundsKeys(ClaimGroundEntity ground, CombinedLicenceType tenancyType) {
        GroundsKeyMapper.groundsTypeKey(ground.getCategory(), ground.getCode(), tenancyType)
            .ifPresent(ground::setGroundsTypeKey);

        boolean hasReason = ground.getReason() != null && !ground.getReason().isBlank();
        boolean isRentArrears = Boolean.TRUE.equals(ground.getIsRentArrears());
        ground.getGroundsSubtypeKeys().addAll(
            GroundsKeyMapper.subGroundKeys(ground.getCategory(), ground.getCode(), isRentArrears, hasReason));
    }

    private List<ClaimGroundEntity> getAssuredTenancyGroundsWithReason(PCSCase pcsCase) {

        if (pcsCase.getClaimDueToRentArrears() == YesOrNo.YES) {
            return assuredTenancyRentArrearsGroundsWithReason(pcsCase);
        } else {
            return assuredTenancyNoRentArrearsGroundsWithReason(pcsCase);
        }
    }

    private List<ClaimGroundEntity> assuredTenancyRentArrearsGroundsWithReason(PCSCase pcsCase) {

        AssuredRentArrearsPossessionGrounds groundsForPossession = pcsCase.getAssuredRentArrearsPossessionGrounds();

        Set<AssuredRentArrearsGround> rentArrearsGrounds = groundsForPossession.getRentArrearsGrounds();

        Set<AssuredAdditionalMandatoryGrounds> additionalMandatoryGrounds
            = groundsForPossession.getAdditionalMandatoryGrounds();
        Set<AssuredAdditionalDiscretionaryGrounds> additionalDiscretionaryGrounds
            = groundsForPossession.getAdditionalDiscretionaryGrounds();

        Set<AssuredMandatoryGround> combinedMandatoryGrounds = new HashSet<>();
        Set<AssuredDiscretionaryGround> combinedDiscretionaryGrounds = new HashSet<>();

        if (additionalMandatoryGrounds != null) {
            additionalMandatoryGrounds.forEach(
                additionalMandatoryGround -> combinedMandatoryGrounds.add(
                    AssuredMandatoryGround.valueOf(additionalMandatoryGround.name())
                )
            );
        }

        if (additionalDiscretionaryGrounds != null) {
            additionalDiscretionaryGrounds.forEach(
                additionalDiscretionaryGround -> combinedDiscretionaryGrounds.add(
                    AssuredDiscretionaryGround.valueOf(additionalDiscretionaryGround.name())
                )
            );
        }

        RentArrearsGroundsReasons reasons = pcsCase.getRentArrearsGroundsReasons();

        List<ClaimGroundEntity> claimGroundEntities = new ArrayList<>();

        for (AssuredRentArrearsGround rentArrearsGround : rentArrearsGrounds) {
            switch (rentArrearsGround) {
                case SERIOUS_RENT_ARREARS_GROUND8:
                    // Ground 8 is mandatory
                    combinedMandatoryGrounds.add(SERIOUS_RENT_ARREARS_GROUND8);
                    break;
                case RENT_ARREARS_GROUND10:
                    // Ground 10 is discretionary
                    combinedDiscretionaryGrounds.add(RENT_ARREARS_GROUND10);
                    break;
                case PERSISTENT_DELAY_GROUND11:
                    // Ground 11 is discretionary
                    combinedDiscretionaryGrounds.add(PERSISTENT_DELAY_GROUND11);
                    break;
            }
        }

        for (AssuredMandatoryGround ground : combinedMandatoryGrounds) {
            String reasonText = switch (ground) {
                case OWNER_OCCUPIER_GROUND1 -> reasons.getOwnerOccupierReason();
                case REPOSSESSION_GROUND2 -> reasons.getRepossessionByLenderReason();
                case HOLIDAY_LET_GROUND3 -> reasons.getHolidayLetReason();
                case STUDENT_LET_GROUND4 -> reasons.getStudentLetReason();
                case MINISTER_RELIGION_GROUND5 -> reasons.getMinisterOfReligionReason();
                case REDEVELOPMENT_GROUND6 -> reasons.getRedevelopmentReason();
                case DEATH_OF_TENANT_GROUND7 -> reasons.getDeathOfTenantReason();
                case ANTISOCIAL_BEHAVIOUR_GROUND7A -> reasons.getAntisocialBehaviourReason();
                case NO_RIGHT_TO_RENT_GROUND7B -> reasons.getNoRightToRentReason();
                case SERIOUS_RENT_ARREARS_GROUND8 -> null;
            };

            boolean isRentArrearsGround = (ground == SERIOUS_RENT_ARREARS_GROUND8);

            claimGroundEntities.add(ClaimGroundEntity.builder()
                                        .category(ClaimGroundCategory.ASSURED_MANDATORY)
                                        .code(ground.name())
                                        .reason(reasonText)
                                        .isRentArrears(isRentArrearsGround)
                                        .build());
        }

        for (AssuredDiscretionaryGround ground : combinedDiscretionaryGrounds) {
            String reasonText = switch (ground) {
                case ALTERNATIVE_ACCOMMODATION_GROUND9 -> reasons.getSuitableAltAccommodationReason();
                case RENT_ARREARS_GROUND10, PERSISTENT_DELAY_GROUND11 -> null;
                case BREACH_TENANCY_GROUND12 -> reasons.getBreachOfTenancyConditionsReason();
                case DETERIORATION_PROPERTY_GROUND13 -> reasons.getPropertyDeteriorationReason();
                case NUISANCE_ANNOYANCE_GROUND14 -> reasons.getNuisanceAnnoyanceReason();
                case DOMESTIC_VIOLENCE_GROUND14A -> reasons.getDomesticViolenceReason();
                case OFFENCE_RIOT_GROUND14ZA -> reasons.getOffenceDuringRiotReason();
                case DETERIORATION_FURNITURE_GROUND15 -> reasons.getFurnitureDeteriorationReason();
                case EMPLOYEE_LANDLORD_GROUND16 -> reasons.getEmployeeOfLandlordReason();
                case FALSE_STATEMENT_GROUND17 -> reasons.getTenancyByFalseStatementReason();
            };

            boolean isRentArrearsGround = (ground == RENT_ARREARS_GROUND10 || ground == PERSISTENT_DELAY_GROUND11);

            claimGroundEntities.add(ClaimGroundEntity.builder()
                                        .category(ClaimGroundCategory.ASSURED_DISCRETIONARY)
                                        .code(ground.name())
                                        .reason(reasonText)
                                        .isRentArrears(isRentArrearsGround)
                                        .build());
        }

        if (!CollectionUtils.isEmpty(groundsForPossession.getAdditionalOtherGround())) {
            addOtherGroundToClaimEntity(claimGroundEntities,
                    groundsForPossession.getAdditionalOtherGroundDescription(), reasons.getOtherGroundReason());
        }

        return claimGroundEntities;
    }

    private List<ClaimGroundEntity> assuredTenancyNoRentArrearsGroundsWithReason(PCSCase pcsCase) {

        AssuredNoArrearsPossessionGrounds groundsForPossession = pcsCase.getNoRentArrearsGroundsOptions();
        Set<AssuredMandatoryGround> mandatoryGrounds = groundsForPossession.getMandatoryGrounds();
        Set<AssuredDiscretionaryGround> discretionaryGrounds = groundsForPossession.getDiscretionaryGrounds();
        NoRentArrearsGroundsReasons reasons = pcsCase.getNoRentArrearsGroundsReasons();

        List<ClaimGroundEntity> entities = new ArrayList<>();

        if (mandatoryGrounds != null) {
            for (AssuredMandatoryGround ground : mandatoryGrounds) {
                String reasonText = switch (ground) {
                    case OWNER_OCCUPIER_GROUND1 -> reasons.getOwnerOccupier();
                    case REPOSSESSION_GROUND2 -> reasons.getRepossessionByLender();
                    case HOLIDAY_LET_GROUND3 -> reasons.getHolidayLet();
                    case STUDENT_LET_GROUND4 -> reasons.getStudentLet();
                    case MINISTER_RELIGION_GROUND5 -> reasons.getMinisterOfReligion();
                    case REDEVELOPMENT_GROUND6 -> reasons.getRedevelopment();
                    case DEATH_OF_TENANT_GROUND7 -> reasons.getDeathOfTenant();
                    case ANTISOCIAL_BEHAVIOUR_GROUND7A -> reasons.getAntisocialBehaviour();
                    case NO_RIGHT_TO_RENT_GROUND7B -> reasons.getNoRightToRent();
                    case SERIOUS_RENT_ARREARS_GROUND8 -> null;
                };

                boolean isRentArrearsGround = (ground == SERIOUS_RENT_ARREARS_GROUND8);

                entities.add(ClaimGroundEntity.builder()
                                 .category(ClaimGroundCategory.ASSURED_MANDATORY)
                                 .code(ground.name())
                                 .reason(reasonText)
                                 .isRentArrears(isRentArrearsGround)
                                 .build());
            }
        }

        if (discretionaryGrounds != null) {
            for (AssuredDiscretionaryGround ground : discretionaryGrounds) {
                String reasonText = switch (ground) {
                    case ALTERNATIVE_ACCOMMODATION_GROUND9 -> reasons.getSuitableAlternativeAccomodation();
                    case RENT_ARREARS_GROUND10, PERSISTENT_DELAY_GROUND11 -> null;
                    case BREACH_TENANCY_GROUND12 -> reasons.getBreachOfTenancyConditions();
                    case DETERIORATION_PROPERTY_GROUND13 -> reasons.getPropertyDeterioration();
                    case NUISANCE_ANNOYANCE_GROUND14 -> reasons.getNuisanceOrIllegalUse();
                    case DOMESTIC_VIOLENCE_GROUND14A -> reasons.getDomesticViolence();
                    case OFFENCE_RIOT_GROUND14ZA -> reasons.getOffenceDuringRiot();
                    case DETERIORATION_FURNITURE_GROUND15 -> reasons.getFurnitureDeterioration();
                    case EMPLOYEE_LANDLORD_GROUND16 -> reasons.getLandlordEmployee();
                    case FALSE_STATEMENT_GROUND17 -> reasons.getFalseStatement();
                };

                boolean isRentArrearsGround = (ground == RENT_ARREARS_GROUND10 || ground == PERSISTENT_DELAY_GROUND11);

                entities.add(ClaimGroundEntity.builder()
                                 .category(ClaimGroundCategory.ASSURED_DISCRETIONARY)
                                 .code(ground.name())
                                 .reason(reasonText)
                                 .isRentArrears(isRentArrearsGround)
                                 .build());
            }
        }

        if (!CollectionUtils.isEmpty(groundsForPossession.getOtherGround())) {
            addOtherGroundToClaimEntity(entities, groundsForPossession.getOtherGroundDescription(),
                    reasons.getOtherGround());
        }

        return entities;
    }

    private List<ClaimGroundEntity> getIntroductoryDemotedOtherTenancyGroundsWithReason(PCSCase pcsCase) {

        List<ClaimGroundEntity> entities = new ArrayList<>();

        VerticalYesNo hasGrounds = pcsCase.getIntroductoryDemotedOrOtherGroundsForPossession()
            .getHasIntroductoryDemotedOtherGroundsForPossession();

        if (hasGrounds == VerticalYesNo.YES) {
            Set<IntroductoryDemotedOrOtherGrounds> introductoryDemotedOrOtherGrounds =
                pcsCase.getIntroductoryDemotedOrOtherGroundsForPossession().getIntroductoryDemotedOrOtherGrounds();

            IntroductoryDemotedOtherGroundReason reasons = pcsCase.getIntroductoryDemotedOtherGroundReason();

            if (introductoryDemotedOrOtherGrounds != null) {
                for (IntroductoryDemotedOrOtherGrounds ground : introductoryDemotedOrOtherGrounds) {
                    String reasonText = switch (ground) {
                        case ABSOLUTE_GROUNDS -> reasons.getAbsoluteGrounds();
                        case ANTI_SOCIAL -> reasons.getAntiSocialBehaviourGround();
                        case BREACH_OF_THE_TENANCY -> reasons.getBreachOfTheTenancyGround();
                        case OTHER -> reasons.getOtherGround();
                        case RENT_ARREARS -> null;
                    };

                    String groundDescription = ground.equals(IntroductoryDemotedOrOtherGrounds.OTHER)
                        ? pcsCase.getIntroductoryDemotedOrOtherGroundsForPossession().getOtherGroundDescription()
                        : null;

                    boolean isRentArrearsGround = (ground == RENT_ARREARS);

                    entities.add(
                        ClaimGroundEntity.builder()
                            .category(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER)
                            .code(ground.name())
                            .reason(reasonText)
                            .description(groundDescription)
                            .isRentArrears(isRentArrearsGround)
                            .build());
                }
            }
        } else {
            entities.add(
                ClaimGroundEntity.builder()
                    .category(ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS)
                    .code(NO_GROUNDS.name())
                    .reason(pcsCase.getIntroductoryDemotedOtherGroundReason().getNoGrounds())
                    .isRentArrears(false)
                    .build());
        }

        return entities;
    }

    private List<ClaimGroundEntity> getSecureFlexibleTenancyGroundsWithReason(PCSCase pcsCase) {
        SecureOrFlexiblePossessionGrounds possessionGrounds = pcsCase.getSecureOrFlexiblePossessionGrounds();

        List<ClaimGroundEntity> claimGroundEntities = new ArrayList<>();

        SecureOrFlexibleGroundsReasons reasons = pcsCase.getSecureOrFlexibleGroundsReasons();

        Set<RentArrearsOrBreachOfTenancy> rentArrearsOrBreachOfTenancy
            = Objects.requireNonNullElse(pcsCase.getRentArrearsOrBreachOfTenancy(), Set.of());

        boolean breachOfTenancy = rentArrearsOrBreachOfTenancy.contains(BREACH_OF_TENANCY);

        possessionGrounds.getSecureOrFlexibleDiscretionaryGrounds().forEach(
            ground -> {
                String reasonText = switch (ground) {
                    case RENT_ARREARS_OR_BREACH_OF_TENANCY
                        -> breachOfTenancy ? reasons.getBreachOfTenancyGround() : null;
                    case NUISANCE_OR_IMMORAL_USE -> reasons.getNuisanceOrImmoralUseGround();
                    case DOMESTIC_VIOLENCE -> reasons.getDomesticViolenceGround();
                    case RIOT_OFFENCE -> reasons.getRiotOffenceGround();
                    case PROPERTY_DETERIORATION -> reasons.getPropertyDeteriorationGround();
                    case FURNITURE_DETERIORATION -> reasons.getFurnitureDeteriorationGround();
                    case TENANCY_OBTAINED_BY_FALSE_STATEMENT -> reasons.getTenancyByFalseStatementGround();
                    case PREMIUM_PAID_MUTUAL_EXCHANGE -> reasons.getPremiumMutualExchangeGround();
                    case UNREASONABLE_CONDUCT_TIED_ACCOMMODATION -> reasons.getUnreasonableConductGround();
                    case REFUSAL_TO_MOVE_BACK -> reasons.getRefusalToMoveBackGround();
                };

                boolean isRentArrearsGround = (ground == RENT_ARREARS_OR_BREACH_OF_TENANCY
                    && rentArrearsOrBreachOfTenancy.contains(RentArrearsOrBreachOfTenancy.RENT_ARREARS));

                claimGroundEntities.add(
                    ClaimGroundEntity.builder()
                        .category(ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY)
                        .code(ground.name())
                        .reason(reasonText)
                        .isRentArrears(isRentArrearsGround)
                        .build());
            }
        );

        if (!CollectionUtils.isEmpty(possessionGrounds.getSecureAntisocialAdditionalGrounds())) {
            possessionGrounds.getSecureAntisocialAdditionalGrounds().forEach(
                antisocialGround -> {
                    String reasonText = switch (antisocialGround) {
                        case S84A_CONDITION_1 -> reasons.getAntiSocialCondition1OfS84AGround();
                        case S84A_CONDITION_2 -> reasons.getAntiSocialCondition2OfS84AGround();
                        case S84A_CONDITION_3 -> reasons.getAntiSocialCondition3OfS84AGround();
                        case S84A_CONDITION_4 -> reasons.getAntiSocialCondition4OfS84AGround();
                        case S84A_CONDITION_5 -> reasons.getAntiSocialCondition5OfS84AGround();
                    };

                    claimGroundEntities.add(
                        ClaimGroundEntity.builder()
                            .category(ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL)
                            .code(antisocialGround.name())
                            .reason(reasonText)
                            .isRentArrears(false)
                            .build());
                }
            );
        }

        possessionGrounds.getSecureOrFlexibleDiscretionaryGroundsAlt().forEach(
            discretionaryGroundAlt -> {
                String reasonText = switch (discretionaryGroundAlt) {
                    case TIED_ACCOMMODATION_NEEDED_FOR_EMPLOYEE -> reasons.getTiedAccommodationGround();
                    case ADAPTED_ACCOMMODATION -> reasons.getAdaptedAccommodationGround();
                    case HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES -> reasons.getHousingAssocSpecialGround();
                    case SPECIAL_NEEDS_ACCOMMODATION -> reasons.getSpecialNeedsAccommodationGround();
                    case UNDER_OCCUPYING_AFTER_SUCCESSION -> reasons.getUnderOccupancySuccessionGround();
                };

                claimGroundEntities.add(
                    ClaimGroundEntity.builder()
                        .category(ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY_ALT)
                        .code(discretionaryGroundAlt.name())
                        .reason(reasonText)
                        .isRentArrears(false)
                        .build());
            }
        );

        possessionGrounds.getSecureOrFlexibleMandatoryGroundsAlt().forEach(
            mandatoryGroundAlt -> {
                String reasonText = switch (mandatoryGroundAlt) {
                    case OVERCROWDING -> reasons.getOvercrowdingGround();
                    case LANDLORD_WORKS -> reasons.getLandlordWorksGround();
                    case PROPERTY_SOLD -> reasons.getPropertySoldGround();
                    case CHARITABLE_LANDLORD -> reasons.getCharitableLandlordGround();
                };

                claimGroundEntities.add(
                    ClaimGroundEntity.builder()
                        .category(ClaimGroundCategory.SECURE_OR_FLEXIBLE_MANDATORY_ALT)
                        .code(mandatoryGroundAlt.name())
                        .reason(reasonText)
                        .isRentArrears(false)
                        .build());
            }
        );

        if (!CollectionUtils.isEmpty(possessionGrounds.getSecureOrFlexibleOtherGround())) {
            claimGroundEntities.add(
                ClaimGroundEntity.builder()
                    .category(ClaimGroundCategory.SECURE_OR_FLEXIBLE_OTHER)
                    .code(AssuredAdditionalOtherGround.OTHER.name())
                    .description(possessionGrounds.getSecureOrFlexibleOtherGroundDescription())
                    .reason(reasons.getSecureOrFlexibleOtherGroundReason())
                    .isRentArrears(false)
                    .build());
        }

        return claimGroundEntities;
    }

    private void addOtherGroundToClaimEntity(List<ClaimGroundEntity> entities, String otherGroundDescription,
                                             String reasonsTxt) {
        entities.add(ClaimGroundEntity.builder()
            .category(ClaimGroundCategory.ASSURED_OTHER)
            .code(AssuredAdditionalOtherGround.OTHER.name())
            .description(otherGroundDescription)
            .reason(reasonsTxt)
            .isRentArrears(false)
            .build());
    }
}
