package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordTenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalMandatoryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredNoArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsPossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.ClaimGroundSummary;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherNoGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.NoRentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.RentArrearsGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureAntisocialAdditionalGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsReasonsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.MandatoryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractMandatoryGroundsWales;

import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ClaimGroundSummaryBuilderTest {

    private ClaimGroundSummaryBuilder claimGroundSummaryBuilder;

    @BeforeEach
    void setUp() {
        claimGroundSummaryBuilder = new ClaimGroundSummaryBuilder(new PrivateLandlordClaimGroundService());
    }

    @Test
    void shouldBuildClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.YES)
            .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                                                    .rentArrearsGrounds(Set.of(
                                                        AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8,
                                                        AssuredRentArrearsGround.RENT_ARREARS_GROUND10
                                                    ))
                                                    .additionalMandatoryGrounds(Set.of(
                                                        AssuredAdditionalMandatoryGrounds.OWNER_OCCUPIER_GROUND1
                                                    ))
                                                    .additionalDiscretionaryGrounds(Set.of(
                                                        AssuredAdditionalDiscretionaryGrounds.BREACH_TENANCY_GROUND12
                                                    ))
                                                    .build())
            .noRentArrearsGroundsOptions(AssuredNoArrearsPossessionGrounds.builder()
                                            .mandatoryGrounds(Set.of(AssuredMandatoryGround.HOLIDAY_LET_GROUND3))
                                            .discretionaryGrounds(Set.of(
                                                AssuredDiscretionaryGround.DETERIORATION_PROPERTY_GROUND13
                                            ))
                                            .build())
            .introductoryDemotedOrOtherGroundsForPossession(
                IntroductoryDemotedOtherGroundsForPossession.builder()
                    .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
                    .build()
            )
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                                                   .secureOrFlexibleMandatoryGrounds(Set.of(
                                                       SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGrounds(Set.of(
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .RENT_ARREARS_OR_BREACH_OF_TENANCY
                                                   ))
                                                   .secureAntisocialAdditionalGrounds(Set.of(
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_1
                                                   ))
                                                   .secureOrFlexibleMandatoryGroundsAlt(Set.of(
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm.PROPERTY_SOLD
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGroundsAlt(Set.of(
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .ADAPTED_ACCOMMODATION
                                                       ))
                                                       .build())
            .rentArrearsGroundsReasons(RentArrearsGroundsReasons.builder()
                                           .ownerOccupierReason("Owner occupier reason")
                                           .breachOfTenancyConditionsReason("Breach reason")
                                           .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                                           .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
                                           .discretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157))
                                           .estateManagementGrounds(Set.of(
                                               EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES
                                           ))
                                           .build())
            .secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                                                        .mandatoryGrounds(Set.of(
                                                            SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186
                                                        ))
                                                        .discretionaryGrounds(Set.of(
                                                            SecureContractDiscretionaryGroundsWales
                                                                .OTHER_BREACH_OF_CONTRACT_S157
                                                        ))
                                                        .estateManagementGrounds(Set.of(
                                                            EstateManagementGroundsWales.RESERVE_SUCCESSORS
                                                        ))
                                                        .build())
            .groundsReasonsWales(GroundsReasonsWales.builder()
                                      .secureLandlordNoticeSection186Reason("secure section 186 reason")
                                      .secureOtherBreachOfContractReason("secure other breach reason")
                                      .secureReserveSuccessorsReason("secure reserve successors reason")
                                      .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                "Serious rent arrears (ground 8)",
                "Rent arrears (ground 10)",
                "Owner occupier (ground 1)",
                "Breach of tenancy conditions (ground 12)"
            );
        assertReason(summaries, "Owner occupier (ground 1)", "Owner occupier reason");
        assertReason(summaries, "Breach of tenancy conditions (ground 12)", "Breach reason");
        assertNoReason(summaries, "Serious rent arrears (ground 8)");
        assertNoReason(summaries, "Rent arrears (ground 10)");
        assertRentArrearsFlag(summaries, "Serious rent arrears (ground 8)", YesOrNo.YES);
        assertRentArrearsFlag(summaries, "Rent arrears (ground 10)", YesOrNo.YES);
        assertRentArrearsFlag(summaries, "Owner occupier (ground 1)", YesOrNo.NO);
    }

    @Test
    void shouldMapAllAssuredDraftGroundReasons() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.YES)
            .assuredRentArrearsPossessionGrounds(AssuredRentArrearsPossessionGrounds.builder()
                                                    .rentArrearsGrounds(Set.of(
                                                        AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8,
                                                        AssuredRentArrearsGround.RENT_ARREARS_GROUND10,
                                                        AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11
                                                    ))
                                                    .additionalMandatoryGrounds(Set.of(
                                                        AssuredAdditionalMandatoryGrounds.OWNER_OCCUPIER_GROUND1,
                                                        AssuredAdditionalMandatoryGrounds.REPOSSESSION_GROUND2,
                                                        AssuredAdditionalMandatoryGrounds.HOLIDAY_LET_GROUND3,
                                                        AssuredAdditionalMandatoryGrounds.STUDENT_LET_GROUND4,
                                                        AssuredAdditionalMandatoryGrounds.MINISTER_RELIGION_GROUND5,
                                                        AssuredAdditionalMandatoryGrounds.REDEVELOPMENT_GROUND6,
                                                        AssuredAdditionalMandatoryGrounds.DEATH_OF_TENANT_GROUND7,
                                                        AssuredAdditionalMandatoryGrounds.ANTISOCIAL_BEHAVIOUR_GROUND7A,
                                                        AssuredAdditionalMandatoryGrounds.NO_RIGHT_TO_RENT_GROUND7B
                                                    ))
                                                    .additionalDiscretionaryGrounds(Set.of(
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .ALTERNATIVE_ACCOMMODATION_GROUND9,
                                                        AssuredAdditionalDiscretionaryGrounds.BREACH_TENANCY_GROUND12,
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .DETERIORATION_PROPERTY_GROUND13,
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .NUISANCE_ANNOYANCE_GROUND14,
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .DOMESTIC_VIOLENCE_GROUND14A,
                                                        AssuredAdditionalDiscretionaryGrounds.OFFENCE_RIOT_GROUND14ZA,
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .DETERIORATION_FURNITURE_GROUND15,
                                                        AssuredAdditionalDiscretionaryGrounds
                                                            .EMPLOYEE_LANDLORD_GROUND16,
                                                        AssuredAdditionalDiscretionaryGrounds.FALSE_STATEMENT_GROUND17
                                                    ))
                                                    .additionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                                                    .build())
            .rentArrearsGroundsReasons(RentArrearsGroundsReasons.builder()
                                           .ownerOccupierReason("Owner reason")
                                           .repossessionByLenderReason("Lender reason")
                                           .holidayLetReason("Holiday reason")
                                           .studentLetReason("Student reason")
                                           .ministerOfReligionReason("Minister reason")
                                           .redevelopmentReason("Redevelopment reason")
                                           .deathOfTenantReason("Death reason")
                                           .antisocialBehaviourReason("ASB reason")
                                           .noRightToRentReason("No right reason")
                                           .suitableAltAccommodationReason("Alternative reason")
                                           .breachOfTenancyConditionsReason("Breach reason")
                                           .propertyDeteriorationReason("Property reason")
                                           .nuisanceAnnoyanceReason("Nuisance reason")
                                           .domesticViolenceReason("Domestic reason")
                                           .offenceDuringRiotReason("Riot reason")
                                           .furnitureDeteriorationReason("Furniture reason")
                                           .employeeOfLandlordReason("Employee reason")
                                           .tenancyByFalseStatementReason("False statement reason")
                                           .otherGroundReason("Other reason")
                                           .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertReason(summaries, AssuredMandatoryGround.OWNER_OCCUPIER_GROUND1.getLabel(), "Owner reason");
        assertReason(summaries, AssuredMandatoryGround.REPOSSESSION_GROUND2.getLabel(), "Lender reason");
        assertReason(summaries, AssuredMandatoryGround.HOLIDAY_LET_GROUND3.getLabel(), "Holiday reason");
        assertReason(summaries, AssuredMandatoryGround.STUDENT_LET_GROUND4.getLabel(), "Student reason");
        assertReason(summaries, AssuredMandatoryGround.MINISTER_RELIGION_GROUND5.getLabel(), "Minister reason");
        assertReason(summaries, AssuredMandatoryGround.REDEVELOPMENT_GROUND6.getLabel(), "Redevelopment reason");
        assertReason(summaries, AssuredMandatoryGround.DEATH_OF_TENANT_GROUND7.getLabel(), "Death reason");
        assertReason(summaries, AssuredMandatoryGround.ANTISOCIAL_BEHAVIOUR_GROUND7A.getLabel(), "ASB reason");
        assertReason(summaries, AssuredMandatoryGround.NO_RIGHT_TO_RENT_GROUND7B.getLabel(), "No right reason");
        assertReason(summaries, AssuredDiscretionaryGround.ALTERNATIVE_ACCOMMODATION_GROUND9.getLabel(),
                     "Alternative reason");
        assertReason(summaries, AssuredDiscretionaryGround.BREACH_TENANCY_GROUND12.getLabel(), "Breach reason");
        assertReason(summaries, AssuredDiscretionaryGround.DETERIORATION_PROPERTY_GROUND13.getLabel(),
                     "Property reason");
        assertReason(summaries, AssuredDiscretionaryGround.NUISANCE_ANNOYANCE_GROUND14.getLabel(), "Nuisance reason");
        assertReason(summaries, AssuredDiscretionaryGround.DOMESTIC_VIOLENCE_GROUND14A.getLabel(),
                     "Domestic reason");
        assertReason(summaries, AssuredDiscretionaryGround.OFFENCE_RIOT_GROUND14ZA.getLabel(), "Riot reason");
        assertReason(summaries, AssuredDiscretionaryGround.DETERIORATION_FURNITURE_GROUND15.getLabel(),
                     "Furniture reason");
        assertReason(summaries, AssuredDiscretionaryGround.EMPLOYEE_LANDLORD_GROUND16.getLabel(),
                     "Employee reason");
        assertReason(summaries, AssuredDiscretionaryGround.FALSE_STATEMENT_GROUND17.getLabel(),
                     "False statement reason");
        assertReason(summaries, AssuredAdditionalOtherGround.OTHER.getLabel(), "Other reason");
        assertNoReason(summaries, AssuredMandatoryGround.SERIOUS_RENT_ARREARS_GROUND8.getLabel());
        assertNoReason(summaries, AssuredDiscretionaryGround.RENT_ARREARS_GROUND10.getLabel());
        assertNoReason(summaries, AssuredDiscretionaryGround.PERSISTENT_DELAY_GROUND11.getLabel());
    }

    @Test
    void shouldReturnEmptyClaimGroundSummariesFromEmptyDraft() {
        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(PCSCase.builder().build());

        // Then
        assertThat(summaries).isEmpty();
    }

    @Test
    void shouldBuildSecureContractWalesClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(OccupationLicenceTypeWales.SECURE_CONTRACT)
                                               .build())
            .secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                                                        .mandatoryGrounds(Set.of(
                                                            SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186
                                                        ))
                                                        .discretionaryGrounds(Set.of(
                                                            SecureContractDiscretionaryGroundsWales
                                                                .OTHER_BREACH_OF_CONTRACT_S157
                                                        ))
                                                        .estateManagementGrounds(Set.of(
                                                            EstateManagementGroundsWales.RESERVE_SUCCESSORS
                                                        ))
                                                        .build())
            .groundsReasonsWales(GroundsReasonsWales.builder()
                                      .secureLandlordNoticeSection186Reason("secure section 186 reason")
                                      .secureOtherBreachOfContractReason("secure other breach reason")
                                      .secureReserveSuccessorsReason("secure reserve successors reason")
                                      .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186.getLabel(),
                SecureContractDiscretionaryGroundsWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                EstateManagementGroundsWales.RESERVE_SUCCESSORS.getLabel()
            );
        assertReason(summaries, SecureContractMandatoryGroundsWales.LANDLORD_NOTICE_S186.getLabel(),
                     "secure section 186 reason");
        assertReason(summaries, SecureContractDiscretionaryGroundsWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                     "secure other breach reason");
        assertReason(summaries, EstateManagementGroundsWales.RESERVE_SUCCESSORS.getLabel(),
                     "secure reserve successors reason");
    }

    @Test
    void shouldBuildStandardContractWalesClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(OccupationLicenceTypeWales.STANDARD_CONTRACT)
                                               .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                                           .mandatoryGrounds(Set.of(
                                               MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181,
                                               MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199
                                           ))
                                           .discretionaryGrounds(Set.of(
                                               DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157
                                           ))
                                           .estateManagementGrounds(Set.of(
                                               EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES
                                           ))
                                           .build())
            .groundsReasonsWales(GroundsReasonsWales.builder()
                                      .landlordBreakClauseS199Reason("section 199 reason")
                                      .seriousArrearsPeriodicS181Reason("section 181 reason")
                                      .otherBreachSection157Reason("other breach reason")
                                      .redevelopmentSchemesReason("redevelopment schemes reason")
                                      .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181.getLabel(),
                MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199.getLabel(),
                DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES.getLabel()
            );
        assertReason(summaries, MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181.getLabel(), "section 181 reason");
        assertReason(summaries, MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199.getLabel(), "section 199 reason");
        assertReason(summaries, DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                     "other breach reason");
        assertReason(summaries, EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES.getLabel(),
                     "redevelopment schemes reason");
        assertRentArrearsFlag(summaries, MandatoryGroundWales.SERIOUS_ARREARS_PERIODIC_S181.getLabel(), YesOrNo.YES);
        assertRentArrearsFlag(summaries, MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199.getLabel(), YesOrNo.NO);
    }

    @Test
    void shouldBuildOtherOccupationLicenceWalesClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
                                               .occupationLicenceTypeWales(OccupationLicenceTypeWales.OTHER)
                                               .build())
            .groundsForPossessionWales(GroundsForPossessionWales.builder()
                                           .mandatoryGrounds(Set.of(MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199))
                                           .discretionaryGrounds(Set.of(
                                               DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157
                                           ))
                                           .estateManagementGrounds(Set.of(
                                               EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES
                                           ))
                                           .build())
            .groundsReasonsWales(GroundsReasonsWales.builder()
                                      .landlordBreakClauseS199Reason("other occupation section 199 reason")
                                      .otherBreachSection157Reason("other occupation breach reason")
                                      .redevelopmentSchemesReason("other occupation redevelopment reason")
                                      .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199.getLabel(),
                DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES.getLabel()
            );
        assertReason(summaries, MandatoryGroundWales.LANDLORD_BREAK_CLAUSE_S199.getLabel(),
                     "other occupation section 199 reason");
        assertReason(summaries, DiscretionaryGroundWales.OTHER_BREACH_OF_CONTRACT_S157.getLabel(),
                     "other occupation breach reason");
        assertReason(summaries, EstateManagementGroundsWales.REDEVELOPMENT_SCHEMES.getLabel(),
                     "other occupation redevelopment reason");
    }

    @Test
    void shouldBuildAssuredNoRentArrearsClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.NO)
            .noRentArrearsGroundsOptions(AssuredNoArrearsPossessionGrounds.builder()
                                            .mandatoryGrounds(Set.of(AssuredMandatoryGround.HOLIDAY_LET_GROUND3))
                                            .discretionaryGrounds(Set.of(
                                                AssuredDiscretionaryGround.DETERIORATION_PROPERTY_GROUND13
                                            ))
                                            .otherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                                            .build())
            .rentArrearsGroundsReasons(RentArrearsGroundsReasons.builder()
                                           .holidayLetReason("Holiday reason")
                                           .propertyDeteriorationReason("Deterioration reason")
                                           .build())
            .noRentArrearsGroundsReasons(NoRentArrearsGroundsReasons.builder()
                                             .otherGround("Other reason")
                                             .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                AssuredMandatoryGround.HOLIDAY_LET_GROUND3.getLabel(),
                AssuredDiscretionaryGround.DETERIORATION_PROPERTY_GROUND13.getLabel(),
                AssuredAdditionalOtherGround.OTHER.getLabel()
            );
        assertReason(summaries, AssuredMandatoryGround.HOLIDAY_LET_GROUND3.getLabel(), "Holiday reason");
        assertReason(summaries, AssuredDiscretionaryGround.DETERIORATION_PROPERTY_GROUND13.getLabel(),
                     "Deterioration reason");
        assertReason(summaries, AssuredAdditionalOtherGround.OTHER.getLabel(), "Other reason");
    }

    @Test
    void shouldBuildSecureOrFlexibleClaimGroundSummariesFromDraft() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.SECURE_TENANCY)
                                       .build())
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                                                   .secureOrFlexibleMandatoryGrounds(Set.of(
                                                       SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGrounds(Set.of(
                                                       SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE,
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .PREMIUM_PAID_MUTUAL_EXCHANGE
                                                   ))
                                                   .secureAntisocialAdditionalGrounds(Set.of(
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_1
                                                   ))
                                                   .secureOrFlexibleMandatoryGroundsAlt(Set.of(
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm.LANDLORD_WORKS
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGroundsAlt(Set.of(
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES
                                                   ))
                                                   .build())
            .secureOrFlexibleGroundsReasons(SecureOrFlexibleGroundsReasons.builder()
                                                .riotOffenceGround("Riot reason")
                                                .premiumMutualExchangeGround("Premium reason")
                                                .antiSocialCondition1OfS84AGround("Condition 1 reason")
                                                .landlordWorksGround("Landlord works reason")
                                                .housingAssocSpecialGround("Housing association reason")
                                                .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrder(
                SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL.getLabel(),
                SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE.getLabel(),
                SecureOrFlexibleDiscretionaryGrounds.PREMIUM_PAID_MUTUAL_EXCHANGE.getLabel(),
                SecureAntisocialAdditionalGrounds.S84A_CONDITION_1.getLabel(),
                SecureOrFlexibleMandatoryGroundsAlternativeAccomm.LANDLORD_WORKS.getLabel(),
                SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES
                    .getLabel()
            );
        assertNoReason(summaries, SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL.getLabel());
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE.getLabel(), "Riot reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.PREMIUM_PAID_MUTUAL_EXCHANGE.getLabel(),
                     "Premium reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_1.getLabel(),
                     "Condition 1 reason");
        assertReason(summaries, SecureOrFlexibleMandatoryGroundsAlternativeAccomm.LANDLORD_WORKS.getLabel(),
                     "Landlord works reason");
        assertReason(summaries,
                     SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                         .HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES.getLabel(),
                     "Housing association reason");
    }

    @Test
    void shouldMapAllSecureAndFlexibleDraftGroundReasons() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.FLEXIBLE_TENANCY)
                                       .build())
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                                                   .secureOrFlexibleMandatoryGrounds(Set.of(
                                                       SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGrounds(Set.of(
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .RENT_ARREARS_OR_BREACH_OF_TENANCY,
                                                       SecureOrFlexibleDiscretionaryGrounds.NUISANCE_OR_IMMORAL_USE,
                                                       SecureOrFlexibleDiscretionaryGrounds.DOMESTIC_VIOLENCE,
                                                       SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE,
                                                       SecureOrFlexibleDiscretionaryGrounds.PROPERTY_DETERIORATION,
                                                       SecureOrFlexibleDiscretionaryGrounds.FURNITURE_DETERIORATION,
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .TENANCY_OBTAINED_BY_FALSE_STATEMENT,
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .PREMIUM_PAID_MUTUAL_EXCHANGE,
                                                       SecureOrFlexibleDiscretionaryGrounds
                                                           .UNREASONABLE_CONDUCT_TIED_ACCOMMODATION,
                                                       SecureOrFlexibleDiscretionaryGrounds.REFUSAL_TO_MOVE_BACK
                                                   ))
                                                   .secureAntisocialAdditionalGrounds(Set.of(
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_1,
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_2,
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_3,
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_4,
                                                       SecureAntisocialAdditionalGrounds.S84A_CONDITION_5
                                                   ))
                                                   .secureOrFlexibleMandatoryGroundsAlt(Set.of(
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm.OVERCROWDING,
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm.LANDLORD_WORKS,
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm.PROPERTY_SOLD,
                                                       SecureOrFlexibleMandatoryGroundsAlternativeAccomm
                                                           .CHARITABLE_LANDLORD
                                                   ))
                                                   .secureOrFlexibleDiscretionaryGroundsAlt(Set.of(
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .TIED_ACCOMMODATION_NEEDED_FOR_EMPLOYEE,
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .ADAPTED_ACCOMMODATION,
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES,
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .SPECIAL_NEEDS_ACCOMMODATION,
                                                       SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                                                           .UNDER_OCCUPYING_AFTER_SUCCESSION
                                                   ))
                                                   .build())
            .secureOrFlexibleGroundsReasons(SecureOrFlexibleGroundsReasons.builder()
                                                .breachOfTenancyGround("Breach reason")
                                                .nuisanceOrImmoralUseGround("Nuisance reason")
                                                .domesticViolenceGround("Domestic reason")
                                                .riotOffenceGround("Riot reason")
                                                .propertyDeteriorationGround("Property reason")
                                                .furnitureDeteriorationGround("Furniture reason")
                                                .tenancyByFalseStatementGround("False statement reason")
                                                .premiumMutualExchangeGround("Premium reason")
                                                .unreasonableConductGround("Unreasonable reason")
                                                .refusalToMoveBackGround("Refusal reason")
                                                .antiSocialCondition1OfS84AGround("Condition 1 reason")
                                                .antiSocialCondition2OfS84AGround("Condition 2 reason")
                                                .antiSocialCondition3OfS84AGround("Condition 3 reason")
                                                .antiSocialCondition4OfS84AGround("Condition 4 reason")
                                                .antiSocialCondition5OfS84AGround("Condition 5 reason")
                                                .overcrowdingGround("Overcrowding reason")
                                                .landlordWorksGround("Works reason")
                                                .propertySoldGround("Sold reason")
                                                .charitableLandlordGround("Charitable reason")
                                                .tiedAccommodationGround("Tied reason")
                                                .adaptedAccommodationGround("Adapted reason")
                                                .housingAssocSpecialGround("Housing reason")
                                                .specialNeedsAccommodationGround("Special needs reason")
                                                .underOccupancySuccessionGround("Under occupation reason")
                                                .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertNoReason(summaries, SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL.getLabel());
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY.getLabel(),
                     "Breach reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.NUISANCE_OR_IMMORAL_USE.getLabel(),
                     "Nuisance reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.DOMESTIC_VIOLENCE.getLabel(),
                     "Domestic reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE.getLabel(), "Riot reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.PROPERTY_DETERIORATION.getLabel(),
                     "Property reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.FURNITURE_DETERIORATION.getLabel(),
                     "Furniture reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.TENANCY_OBTAINED_BY_FALSE_STATEMENT.getLabel(),
                     "False statement reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.PREMIUM_PAID_MUTUAL_EXCHANGE.getLabel(),
                     "Premium reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.UNREASONABLE_CONDUCT_TIED_ACCOMMODATION
                     .getLabel(), "Unreasonable reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGrounds.REFUSAL_TO_MOVE_BACK.getLabel(),
                     "Refusal reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_1.getLabel(),
                     "Condition 1 reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_2.getLabel(),
                     "Condition 2 reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_3.getLabel(),
                     "Condition 3 reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_4.getLabel(),
                     "Condition 4 reason");
        assertReason(summaries, SecureAntisocialAdditionalGrounds.S84A_CONDITION_5.getLabel(),
                     "Condition 5 reason");
        assertReason(summaries, SecureOrFlexibleMandatoryGroundsAlternativeAccomm.OVERCROWDING.getLabel(),
                     "Overcrowding reason");
        assertReason(summaries, SecureOrFlexibleMandatoryGroundsAlternativeAccomm.LANDLORD_WORKS.getLabel(),
                     "Works reason");
        assertReason(summaries, SecureOrFlexibleMandatoryGroundsAlternativeAccomm.PROPERTY_SOLD.getLabel(),
                     "Sold reason");
        assertReason(summaries, SecureOrFlexibleMandatoryGroundsAlternativeAccomm.CHARITABLE_LANDLORD.getLabel(),
                     "Charitable reason");
        assertReason(summaries,
                     SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                         .TIED_ACCOMMODATION_NEEDED_FOR_EMPLOYEE.getLabel(),
                     "Tied reason");
        assertReason(summaries, SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.ADAPTED_ACCOMMODATION.getLabel(),
                     "Adapted reason");
        assertReason(summaries,
                     SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm
                         .HOUSING_ASSOCIATION_SPECIAL_CIRCUMSTANCES.getLabel(),
                     "Housing reason");
        assertReason(summaries,
                     SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.SPECIAL_NEEDS_ACCOMMODATION.getLabel(),
                     "Special needs reason");
        assertReason(summaries,
                     SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.UNDER_OCCUPYING_AFTER_SUCCESSION.getLabel(),
                     "Under occupation reason");
    }

    @ParameterizedTest
    @MethodSource("introductoryDemotedOrOtherTenancyDrafts")
    void shouldBuildIntroductoryDemotedOrOtherClaimGroundSummariesFromDraft(
        TenancyLicenceType tenancyType,
        IntroductoryDemotedOtherGroundsForPossession groundsForPossession,
        IntroductoryDemotedOtherGroundReason groundsReason,
        List<String> expectedLabels,
        Map<String, String> expectedReasons,
        Set<String> expectedLabelsWithNoReason
    ) {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(tenancyType)
                                       .build())
            .introductoryDemotedOrOtherGroundsForPossession(groundsForPossession)
            .introductoryDemotedOtherGroundReason(groundsReason)
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries)
            .map(ListValue::getValue)
            .map(ClaimGroundSummary::getLabel)
            .containsExactlyInAnyOrderElementsOf(expectedLabels);
        expectedReasons.forEach((label, reason) -> assertReason(summaries, label, reason));
        expectedLabelsWithNoReason.forEach(label -> assertNoReason(summaries, label));
    }

    @Test
    void shouldReturnEmptyClaimGroundSummariesForIntroductoryDraftWithoutSelectedGrounds() {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .typeOfTenancyLicence(TenancyLicenceType.OTHER)
                                       .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries).isEmpty();
    }

    @Test
    void shouldAddDescriptionForIntroductoryDemotedOrOtherGrounds() {
        // Given
        String description = "Other description";
        Set<IntroductoryDemotedOrOtherGrounds> introductoryDemotedOrOtherGrounds = new HashSet<>();
        introductoryDemotedOrOtherGrounds.add(IntroductoryDemotedOrOtherGrounds.OTHER);
        IntroductoryDemotedOtherGroundsForPossession introductoryDemotedOtherGroundsForPossession =
            IntroductoryDemotedOtherGroundsForPossession.builder()
                .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                .introductoryDemotedOrOtherGrounds(introductoryDemotedOrOtherGrounds)
                .otherGroundDescription(description)
                .build();

        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(
                TenancyLicenceDetails.builder()
                   .typeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY)
                   .build())
            .introductoryDemotedOrOtherGroundsForPossession(introductoryDemotedOtherGroundsForPossession)
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries.size()).isEqualTo(1);
        ClaimGroundSummary claimGroundSummary = summaries.getFirst().getValue();
        assertThat(claimGroundSummary.getDescription()).isEqualTo(description);
    }

    @Test
    void shouldAddDescriptionForAssuredAdditionalOtherGroundWithRentArrears() {
        // Given
        String description = "Other description";
        Set<AssuredAdditionalOtherGround> additionalOtherGround = new HashSet<>();
        additionalOtherGround.add(AssuredAdditionalOtherGround.OTHER);

        AssuredRentArrearsPossessionGrounds assuredRentArrearsPossessionGrounds =
            AssuredRentArrearsPossessionGrounds.builder()
                .additionalOtherGround(additionalOtherGround)
                .additionalOtherGroundDescription(description)
                .build();

        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(
                TenancyLicenceDetails.builder()
                    .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                    .build())
            .assuredRentArrearsPossessionGrounds(assuredRentArrearsPossessionGrounds)
            .claimDueToRentArrears(YesOrNo.YES)
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries.size()).isEqualTo(1);
        ClaimGroundSummary claimGroundSummary = summaries.getFirst().getValue();
        assertThat(claimGroundSummary.getDescription()).isEqualTo(description);
    }

    @ParameterizedTest
    @EnumSource(value = TenancyLicenceType.class, names = {"SECURE_TENANCY", "FLEXIBLE_TENANCY"})
    void shouldAddDescriptionAndReasonForSecureOrFlexibleOtherGround(TenancyLicenceType tenancyType) {
        // Given
        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(
                TenancyLicenceDetails.builder()
                    .typeOfTenancyLicence(tenancyType)
                    .build())
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                .secureOrFlexibleOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .secureOrFlexibleOtherGroundDescription("Secure or flexible description")
                .build())
            .secureOrFlexibleGroundsReasons(SecureOrFlexibleGroundsReasons.builder()
                .secureOrFlexibleOtherGroundReason("Secure or flexible reason")
                .build())
            .noRentArrearsGroundsOptions(AssuredNoArrearsPossessionGrounds.builder()
                .otherGroundDescription("Assured description")
                .build())
            .noRentArrearsGroundsReasons(NoRentArrearsGroundsReasons.builder()
                .otherGround("Assured reason")
                .build())
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries).hasSize(1);
        ClaimGroundSummary claimGroundSummary = summaries.getFirst().getValue();
        assertThat(claimGroundSummary.getCode()).isEqualTo(AssuredAdditionalOtherGround.OTHER.name());
        assertThat(claimGroundSummary.getLabel()).isEqualTo(AssuredAdditionalOtherGround.OTHER.getLabel());
        assertThat(claimGroundSummary.getDescription()).isEqualTo("Secure or flexible description");
        assertThat(claimGroundSummary.getReason()).isEqualTo("Secure or flexible reason");
        assertThat(claimGroundSummary.getIsRentArrears()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldAddDescriptionForAssuredAdditionalOtherGroundWithNoRentArrears() {
        // Given
        String description = "Other description";
        Set<AssuredAdditionalOtherGround> additionalOtherGround = new HashSet<>();
        additionalOtherGround.add(AssuredAdditionalOtherGround.OTHER);

        AssuredNoArrearsPossessionGrounds assuredNoRentArrearsPossessionGrounds =
            AssuredNoArrearsPossessionGrounds.builder()
                .otherGround(additionalOtherGround)
                .otherGroundDescription(description)
                .build();

        PCSCase draftCaseData = PCSCase.builder()
            .tenancyLicenceDetails(
                TenancyLicenceDetails.builder()
                    .typeOfTenancyLicence(TenancyLicenceType.ASSURED_TENANCY)
                    .build())
            .noRentArrearsGroundsOptions(assuredNoRentArrearsPossessionGrounds)
            .claimDueToRentArrears(YesOrNo.NO)
            .build();

        // When
        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        // Then
        assertThat(summaries.size()).isEqualTo(1);
        ClaimGroundSummary claimGroundSummary = summaries.getFirst().getValue();
        assertThat(claimGroundSummary.getDescription()).isEqualTo(description);
    }

    private static Stream<Arguments> introductoryDemotedOrOtherTenancyDrafts() {
        return Stream.of(
            Arguments.of(
                TenancyLicenceType.INTRODUCTORY_TENANCY,
                IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                    .introductoryDemotedOrOtherGrounds(Set.of(
                        IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL,
                        IntroductoryDemotedOrOtherGrounds.RENT_ARREARS
                    ))
                    .build(),
                IntroductoryDemotedOtherGroundReason.builder()
                    .antiSocialBehaviourGround("Intro antisocial reason")
                    .build(),
                List.of(
                    IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL.getLabel(),
                    IntroductoryDemotedOrOtherGrounds.RENT_ARREARS.getLabel()
                ),
                Map.of(
                    IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL.getLabel(),
                    "Intro antisocial reason"
                ),
                Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS.getLabel())
            ),
            Arguments.of(
                TenancyLicenceType.DEMOTED_TENANCY,
                IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.NO)
                    .build(),
                IntroductoryDemotedOtherGroundReason.builder()
                    .noGrounds("No grounds reason")
                    .build(),
                List.of(IntroductoryDemotedOrOtherNoGrounds.NO_GROUNDS.getLabel()),
                Map.of(IntroductoryDemotedOrOtherNoGrounds.NO_GROUNDS.getLabel(), "No grounds reason"),
                Set.of()
            ),
            Arguments.of(
                TenancyLicenceType.OTHER,
                IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                    .introductoryDemotedOrOtherGrounds(Set.of(
                        IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY,
                        IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS,
                        IntroductoryDemotedOrOtherGrounds.OTHER
                    ))
                    .build(),
                IntroductoryDemotedOtherGroundReason.builder()
                    .breachOfTheTenancyGround("Breach reason")
                    .absoluteGrounds("Absolute reason")
                    .otherGround("Other reason")
                    .build(),
                List.of(
                    IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY.getLabel(),
                    IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS.getLabel(),
                    IntroductoryDemotedOrOtherGrounds.OTHER.getLabel()
                ),
                Map.of(
                    IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY.getLabel(),
                    "Breach reason",
                    IntroductoryDemotedOrOtherGrounds.ABSOLUTE_GROUNDS.getLabel(),
                    "Absolute reason",
                    IntroductoryDemotedOrOtherGrounds.OTHER.getLabel(),
                    "Other reason"
                ),
                Set.of()
            )
        );
    }

    private static void assertReason(List<ListValue<ClaimGroundSummary>> summaries,
                                     String label,
                                     String reason) {
        assertThat(summaries)
            .map(ListValue::getValue)
            .filteredOn(summary -> label.equals(summary.getLabel()))
            .singleElement()
            .extracting(ClaimGroundSummary::getReason)
            .isEqualTo(reason);
    }

    private static void assertNoReason(List<ListValue<ClaimGroundSummary>> summaries, String label) {
        assertThat(summaries)
            .map(ListValue::getValue)
            .filteredOn(summary -> label.equals(summary.getLabel()))
            .singleElement()
            .extracting(ClaimGroundSummary::getReason)
            .isNull();
    }

    private static void assertRentArrearsFlag(List<ListValue<ClaimGroundSummary>> summaries,
                                              String label,
                                              YesOrNo expected) {
        assertThat(summaries)
            .map(ListValue::getValue)
            .filteredOn(summary -> label.equals(summary.getLabel()))
            .singleElement()
            .extracting(ClaimGroundSummary::getIsRentArrears)
            .isEqualTo(expected);
    }

    @Test
    void shouldBuildTheDraftSummaryOfALegalRepPrivateLandlordsAssuredClaim() {
        PCSCase draftCaseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.ASSURED_TENANCY)
                                       .build())
            .claimDueToRentArrears(YesOrNo.NO)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                    .build())
                .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder().ground6("Planning").build())
                .build())
            .build();

        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        assertThat(summaries).extracting(summary -> summary.getValue().getCode(),
                                         summary -> summary.getValue().getReason())
            .containsExactly(tuple("GROUND_6", "Planning"));
        assertThat(summaries.getFirst().getValue().getLabel())
            .isEqualTo(PrivateLandlordAssuredGround.GROUND_6.getLabel());
    }

    @Test
    void shouldBuildTheDraftSummaryOfALegalRepPrivateLandlordsRegulatedClaim() {
        PCSCase draftCaseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.REGULATED_TENANCY)
                                       .build())
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .groundsForPossession(PrivateLandlordGroundsForPossession.builder()
                    .regulatedDiscretionaryGrounds(Set.of(
                        PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
                    .regulatedOwedRent(VerticalYesNo.YES)
                    .build())
                .build())
            .build();

        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        assertThat(summaries).extracting(summary -> summary.getValue().getCode(),
                                         summary -> summary.getValue().getIsRentArrears())
            .containsExactly(tuple("REGULATED_GROUND_1", YesOrNo.YES));
    }

    @Test
    void shouldBuildTheDraftSummaryOfALegalRepPrivateLandlordsExcludedClaim() {
        PCSCase draftCaseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .privateLandlordTypeOfTenancyLicence(
                                           PrivateLandlordTenancyLicenceType.EXCLUDED_TENANCY)
                                       .build())
            .introductoryDemotedOrOtherGroundsForPossession(
                IntroductoryDemotedOtherGroundsForPossession.builder()
                    .hasIntroductoryDemotedOtherGroundsForPossession(VerticalYesNo.YES)
                    .introductoryDemotedOrOtherGrounds(Set.of(IntroductoryDemotedOrOtherGrounds.ANTI_SOCIAL))
                    .build())
            .build();

        List<ListValue<ClaimGroundSummary>> summaries =
            claimGroundSummaryBuilder.buildClaimGroundSummariesFromDraft(draftCaseData);

        assertThat(summaries).extracting(summary -> summary.getValue().getCode())
            .containsExactly("ANTI_SOCIAL");
    }

}
