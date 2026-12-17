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

    REGULATED_GROUND_11("Returning owner occupier (Ground 11)",
        "Returning owner occupier (ground 11)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_12("Landlord’s retirement home (Ground 12)",
        "Landlord’s retirement home (ground 12)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_13("Holiday let (Ground 13)",
        "Holiday let (ground 13)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_14("Student let (Ground 14)",
        "Student let (ground 14)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_15("Minister of religion (Ground 15)",
        "Minister of religion (ground 15)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_16("Agricultural employee (Ground 16)",
        "Agricultural employee (ground 16)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_20("Letting by armed forces personnel (Ground 20)",
        "Letting by armed forces personnel (ground 20)",
        PRIVATE_LANDLORD_REGULATED_MANDATORY),
    REGULATED_GROUND_1("Rent arrears or breach of the tenancy (Ground 1)",
        "Rent arrears or breach of the tenancy (ground 1)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_2("Nuisance, annoyance, illegal or immoral use of the property (Ground 2)",
        "Nuisance, annoyance, illegal or immoral use of the property (ground 2)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_3("Deterioration in the condition of the property (Ground 3)",
        "Deterioration in the condition of the property (ground 3)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_4("Deterioration of furniture (Ground 4)",
        "Deterioration of furniture (ground 4)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_5("Tenant’s notice to quit (Ground 5)",
        "Tenant’s notice to quit (ground 5)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_6("Assignment or sublet without consent (Ground 6)",
        "Assignment or sublet without consent (ground 6)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_8("Former employee of the landlord (Ground 8)",
        "Former employee of the landlord (ground 8)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_9("Occupation by landlord or family member (Ground 9)",
        "Occupation by landlord or family member (ground 9)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_10("Tenant has overcharged subtenant (Ground 10)",
        "Tenant has overcharged subtenant (ground 10)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY),
    REGULATED_GROUND_10A("No right to rent (Ground 10A)",
        "No right to rent (ground 10A)",
        PRIVATE_LANDLORD_REGULATED_DISCRETIONARY);

    private final String label;
    /**
     * The label Manage Case shows a legal representative, in its "Name (ground N)" style.
     */
    private final String legalRepLabel;
    private final ClaimGroundCategory category;

    @Override
    public int getRank() {
        return this.ordinal();
    }

}
