package uk.gov.hmcts.reform.pcs.ccd.domain.grounds;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.reform.pcs.ccd.domain.PossessionGroundEnum;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;

import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY;
import static uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY;

/**
 * Regulated tenancy grounds offered to self-represented private landlords in England, mandatory before
 * discretionary, each in the order the grounds page lists them.
 */
@AllArgsConstructor
@Getter
public enum PrivateLandlordRegulatedGround implements PossessionGroundEnum {

    REGULATED_GROUND_11("Returning owner occupier (Ground 11)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_12("Landlord’s retirement home (Ground 12)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_13("Holiday let (Ground 13)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_14("Student let (Ground 14)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_15("Minister of religion (Ground 15)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_16("Agricultural employee (Ground 16)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_20("Letting by armed forces personnel (Ground 20)", PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_1("Rent arrears or breach of the tenancy (Ground 1)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_2("Nuisance, annoyance, illegal or immoral use of the property (Ground 2)",
                       PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_3("Deterioration in the condition of the property (Ground 3)",
                       PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_4("Deterioration of furniture (Ground 4)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_5("Tenant’s notice to quit (Ground 5)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_6("Assignment or sublet without consent (Ground 6)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_8("Former employee of the landlord (Ground 8)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_9("Occupation by landlord or family member (Ground 9)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_10("Tenant has overcharged subtenant (Ground 10)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_10A("No right to rent (Ground 10A)", PRIVATE_LANDLORD_REGULATED_DISCRETIONARY);

    private final String label;
    private final ClaimGroundCategory category;

    @Override
    public int getRank() {
        return this.ordinal();
    }

}
