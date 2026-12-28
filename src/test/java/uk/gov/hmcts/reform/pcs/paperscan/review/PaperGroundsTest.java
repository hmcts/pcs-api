package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGrounds.Family;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class PaperGroundsTest {

    @Test
    void shouldChooseTheGroundsOfTheCountryTenancyAndClaimant() {
        assertThat(PaperGrounds.family("ENGLAND", "ASSURED_TENANCY", null, "PRIVATE_LANDLORD"))
            .contains(Family.ASSURED_PRIVATE_LANDLORD);
        assertThat(PaperGrounds.family("ENGLAND", "ASSURED_TENANCY", null, "PROVIDER_OF_SOCIAL_HOUSING"))
            .contains(Family.ASSURED);
        assertThat(PaperGrounds.family("ENGLAND", "FLEXIBLE_TENANCY", null, "OTHER"))
            .contains(Family.SECURE_OR_FLEXIBLE);
        assertThat(PaperGrounds.family("ENGLAND", "DEMOTED_TENANCY", null, null))
            .contains(Family.INTRODUCTORY_DEMOTED_OTHER);
        assertThat(PaperGrounds.family("WALES", null, "SECURE_CONTRACT", "COMMUNITY_LANDLORD"))
            .contains(Family.WALES_SECURE);
        assertThat(PaperGrounds.family("WALES", null, "OTHER", "PRIVATE_LANDLORD"))
            .contains(Family.INTRODUCTORY_DEMOTED_OTHER);
        assertThat(PaperGrounds.family("WALES", null, "OTHER", "COMMUNITY_LANDLORD")).contains(Family.WALES_STANDARD);
    }

    @Test
    void shouldChooseNoGroundsUntilTheTenancyIsKnown() {
        assertThat(PaperGrounds.family("ENGLAND", null, null, "OTHER")).isEmpty();
        assertThat(PaperGrounds.family("WALES", "ASSURED_TENANCY", null, "OTHER")).isEmpty();
        assertThat(PaperGrounds.family("SCOTLAND", "ASSURED_TENANCY", null, "OTHER")).isEqualTo(Optional.empty());
        assertThat(PaperGrounds.family(null, "ASSURED_TENANCY", null, "OTHER")).isEmpty();
    }

    @Test
    void shouldGiveTheFamilyOfEveryCountryTenancyAndKindOfClaimant() {
        assertThat(PaperGrounds.familyKeys())
            .containsEntry("ENGLAND.ASSURED_TENANCY.PRIVATE_LANDLORD", "ASSURED_PRIVATE_LANDLORD")
            .containsEntry("ENGLAND.ASSURED_TENANCY.OTHER", "ASSURED")
            .containsEntry("WALES.OTHER.PRIVATE_LANDLORD", "INTRODUCTORY_DEMOTED_OTHER")
            .containsEntry("WALES.OTHER.OTHER", "WALES_STANDARD")
            .hasSize(18);
    }

    @Test
    void shouldFileAGroundUnderTheCategoryAndCodeTheOnlineClaimFilesItUnder() {
        List<ClaimGroundEntity> rows = PaperGrounds.entities(Family.ASSURED,
            List.of("SERIOUS_RENT_ARREARS_GROUND8", "BREACH_TENANCY_GROUND12", "OTHER"), "A nuisance");

        assertThat(rows)
            .extracting(row -> row.getCategory() + ":" + row.getCode() + ":" + row.getIsRentArrears() + ":"
                + row.getDescription() + ":" + row.getReason())
            .containsExactlyInAnyOrder("ASSURED_MANDATORY:SERIOUS_RENT_ARREARS_GROUND8:true:null:null",
                                       "ASSURED_DISCRETIONARY:BREACH_TENANCY_GROUND12:false:null:null",
                                       "ASSURED_OTHER:OTHER:false:A nuisance:null");
    }

    @Test
    void shouldSaveRentArrearsAndBreachOfASecureTenancyAsTheOneGroundTheOnlineClaimHas() {
        assertThat(PaperGrounds.entities(Family.SECURE_OR_FLEXIBLE,
                                         List.of("SECURE_BREACH_OF_TENANCY", "SECURE_RENT_ARREARS"), null))
            .singleElement().satisfies(row -> {
                assertThat(row.getCode()).isEqualTo("RENT_ARREARS_OR_BREACH_OF_TENANCY");
                assertThat(row.getIsRentArrears()).isTrue();
            });
        assertThat(PaperGrounds.entities(Family.SECURE_OR_FLEXIBLE, List.of("SECURE_BREACH_OF_TENANCY"), null))
            .singleElement().satisfies(row -> assertThat(row.getIsRentArrears()).isFalse());
    }

    @Test
    void shouldSaveAnEstateManagementGroundWithTheSection160GroundItIsChosenUnder() {
        assertThat(PaperGrounds.entities(Family.WALES_STANDARD, List.of("BUILDING_WORKS", "REDEVELOPMENT_SCHEMES"),
                                         null))
            .extracting(row -> row.getCategory() + ":" + row.getCode())
            .containsExactlyInAnyOrder("WALES_STANDARD_OTHER_ESTATE_MANAGEMENT:BUILDING_WORKS",
                                       "WALES_STANDARD_OTHER_ESTATE_MANAGEMENT:REDEVELOPMENT_SCHEMES",
                                       "WALES_STANDARD_OTHER_DISCRETIONARY:ESTATE_MANAGEMENT_GROUNDS_S160");
        assertThat(PaperGrounds.entities(Family.WALES_SECURE, List.of("CHARITIES"), null))
            .extracting(row -> row.getCategory() + ":" + row.getCode())
            .containsExactlyInAnyOrder("WALES_SECURE_ESTATE_MANAGEMENT:CHARITIES",
                                       "WALES_SECURE_DISCRETIONARY:ESTATE_MANAGEMENT_GROUNDS_S160");
    }

    @Test
    void shouldGiveEveryGroundOfAFamilyAValueThatIsUniqueInIt() {
        for (Family family : Family.values()) {
            assertThat(PaperGrounds.grounds(family)).extracting(PaperGrounds.Ground::value).doesNotHaveDuplicates();
        }
    }

    @Test
    void shouldPairATickOnlyWithGroundsItUnambiguouslyMeans() {
        assertThat(PaperGrounds.grounds(Family.ASSURED)).filteredOn(ground -> !ground.n5Grounds().isEmpty())
            .extracting(PaperGrounds.Ground::value, ground -> ground.n5Grounds().iterator().next())
            .containsExactlyInAnyOrder(
                tuple("OWNER_OCCUPIER_GROUND1", N5Ground.LANDLORD_OR_FAMILY_TO_MOVE_IN),
                tuple("DEATH_OF_TENANT_GROUND7", N5Ground.FORMER_TENANT_DIED),
                tuple("BREACH_TENANCY_GROUND12", N5Ground.OTHER_BREACH_OF_TENANCY),
                tuple("NUISANCE_ANNOYANCE_GROUND14", N5Ground.UNLAWFUL_PURPOSES),
                tuple("OTHER", N5Ground.OTHER));
        assertThat(PaperGrounds.grounds(Family.ASSURED_PRIVATE_LANDLORD))
            .filteredOn(ground -> ground.n5Grounds().contains(N5Ground.LANDLORD_TO_SELL))
            .extracting(PaperGrounds.Ground::value).containsExactly("GROUND_1A");
        assertThat(PaperGrounds.grounds(Family.ASSURED)).filteredOn(PaperGrounds.Ground::rentArrears)
            .noneMatch(ground -> ground.n5Grounds().contains(N5Ground.RENT_ARREARS));
    }

    @Test
    void shouldSaveTheSameReasonOfASharedRowOnlyOnce() {
        assertThat(PaperGrounds.entities(Family.SECURE_OR_FLEXIBLE,
                                         List.of("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY"), null,
                                         java.util.Map.of("SECURE_RENT_ARREARS", "Rent is owed.",
                                                          "SECURE_BREACH_OF_TENANCY", "Rent is owed.")))
            .singleElement().satisfies(row -> assertThat(row.getReason()).isEqualTo("Rent is owed."));
        assertThat(PaperGrounds.entities(Family.SECURE_OR_FLEXIBLE,
                                         List.of("SECURE_RENT_ARREARS", "SECURE_BREACH_OF_TENANCY"), null,
                                         java.util.Map.of("SECURE_RENT_ARREARS", "Rent is owed.",
                                                          "SECURE_BREACH_OF_TENANCY", "A pet was kept.")))
            .singleElement()
            .satisfies(row -> assertThat(row.getReason()).isEqualTo("Rent is owed.\n\nA pet was kept."));
    }
}
