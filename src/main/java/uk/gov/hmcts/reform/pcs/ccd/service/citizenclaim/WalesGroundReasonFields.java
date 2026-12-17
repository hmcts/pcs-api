package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;

import org.springframework.beans.PropertyAccessorFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * The field of GroundsReasonsWales that holds the reason for each Wales ground, on a standard contract and on a
 * secure contract. Rent arrears, section 160 itself and "Others" have none.
 */
final class WalesGroundReasonFields {

    record Field(String name, Function<GroundsReasonsWales, String> getter,
                 BiConsumer<GroundsReasonsWales, String> setter) {
    }

    private static final Map<Enum<?>, String> STANDARD = new HashMap<>();
    private static final Map<Enum<?>, String> SECURE = new HashMap<>();

    static {
        STANDARD.put(MandatoryGroundWales.FAILURE_TO_GIVE_UP_POSSESSION_S170, "failToGiveUpS170Reason");
        STANDARD.put(MandatoryGroundWales.LANDLORD_NOTICE_PERIODIC_S178, "landlordNoticePeriodicS178Reason");
        STANDARD.put(MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181, "seriousArrearsPeriodicS181Reason");
        STANDARD.put(MandatoryGroundWales.LANDLORD_NOTICE_FT_END_S186, "landlordNoticeFtEndS186Reason");
        STANDARD.put(MandatoryGroundWales.SERIOUS_ARREARS_FIXED_TERM_S187, "seriousArrearsFixedTermS187Reason");
        STANDARD.put(MandatoryGroundWales.FAIL_TO_GIVE_UP_BREAK_NOTICE_S191, "failToGiveUpBreakNoticeS191Reason");
        STANDARD.put(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199, "landlordBreakClauseS199Reason");
        STANDARD.put(MandatoryGroundWales.CONVERTED_FIXED_TERM_SCH12_25B2, "convertedFixedTermSch1225B2Reason");
        STANDARD.put(PrivateLandlordDiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157,
            "otherBreachSection157Reason");
        STANDARD.put(PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157,
            "antisocialBehaviourSection157Reason");
        STANDARD.put(EstateManagementGroundsWales.BUILDING_WORKS, "buildingWorksReason");
        STANDARD.put(EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES, "redevelopmentSchemesReason");
        STANDARD.put(EstateManagementGroundsWales.CHARITIES, "charitiesReason");
        STANDARD.put(EstateManagementGroundsWales.DISABLED_SUITABLE_DWELLING, "disabledSuitableDwellingReason");
        STANDARD.put(EstateManagementGroundsWales.HOUSING_ASSOCIATIONS_AND_TRUSTS,
            "housingAssociationsAndTrustsReason");
        STANDARD.put(EstateManagementGroundsWales.SPECIAL_NEEDS_DWELLINGS, "specialNeedsDwellingsReason");
        STANDARD.put(EstateManagementGroundsWales.RESERVE_SUCCESSORS, "reserveSuccessorsReason");
        STANDARD.put(EstateManagementGroundsWales.JOINT_CONTRACT_HOLDERS, "jointContractHoldersReason");
        STANDARD.put(EstateManagementGroundsWales.OTHER_ESTATE_MANAGEMENT_REASONS,
            "otherEstateManagementReasonsReason");
        SECURE.put(SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S170,
            "secureFailureToGiveUpPossessionSection170Reason");
        SECURE.put(SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186, "secureLandlordNoticeSection186Reason");
        SECURE.put(SecureContractMandatoryGroundsWales.FAILURE_TO_GIVE_UP_POSSESSION_S191,
            "secureFailureToGiveUpPossessionSection191Reason");
        SECURE.put(SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S199, "secureLandlordNoticeSection199Reason");
        SECURE.put(PrivateLandlordDiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157,
            "secureOtherBreachOfContractReason");
        SECURE.put(PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157,
            "secureAntisocialBehaviourSection157Reason");
        SECURE.put(EstateManagementGroundsWales.BUILDING_WORKS, "secureBuildingWorksReason");
        SECURE.put(EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES, "secureRedevelopmentSchemesReason");
        SECURE.put(EstateManagementGroundsWales.CHARITIES, "secureCharitiesReason");
        SECURE.put(EstateManagementGroundsWales.DISABLED_SUITABLE_DWELLING, "secureDisabledSuitableDwellingReason");
        SECURE.put(EstateManagementGroundsWales.HOUSING_ASSOCIATIONS_AND_TRUSTS,
            "secureHousingAssociationsAndTrustsReason");
        SECURE.put(EstateManagementGroundsWales.SPECIAL_NEEDS_DWELLINGS, "secureSpecialNeedsDwellingsReason");
        SECURE.put(EstateManagementGroundsWales.RESERVE_SUCCESSORS, "secureReserveSuccessorsReason");
        SECURE.put(EstateManagementGroundsWales.JOINT_CONTRACT_HOLDERS, "secureJointContractHoldersReason");
        SECURE.put(EstateManagementGroundsWales.OTHER_ESTATE_MANAGEMENT_REASONS,
            "secureOtherEstateManagementReasonsReason");
    }

    private WalesGroundReasonFields() {
    }

    static Optional<Field> forGround(Enum<?> ground, boolean secureContract) {
        return Optional.ofNullable((secureContract ? SECURE : STANDARD).get(ground))
            .map(WalesGroundReasonFields::field);
    }

    private static Field field(String name) {
        return new Field(name,
                         reasons -> (String) PropertyAccessorFactory.forBeanPropertyAccess(reasons)
                             .getPropertyValue(name),
                         (reasons, reason) -> PropertyAccessorFactory.forBeanPropertyAccess(reasons)
                             .setPropertyValue(name, reason));
    }
}
