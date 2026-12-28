package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredRentArrearsGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredAdditionalMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.Arrays;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordAssuredGroundsPagesTest {

    private static final TextAreaValidationService TEXT_AREA_VALIDATION = new TextAreaValidationService();
    private static final String PRIVATE_LANDLORD_ASSURED =
        "claimantTypePrivateLandlord=\"Yes\" AND tenancy_PrivateLandlordTypeOfTenancyLicence=\"ASSURED_TENANCY\"";

    private static PCSCase caseWith(PrivateLandlordGroundsForPossession grounds) {
        return PCSCase.builder()
            .privateLandlordClaim(PrivateLandlordClaim.builder().groundsForPossession(grounds).build())
            .build();
    }

    @Nested
    class AdditionalGrounds extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordAssuredAdditionalGroundsPage(
                new PossessionGroundsValidationUtil(TEXT_AREA_VALIDATION)));
        }

        @Test
        void shouldShowOnlyForAPrivateLandlordsAssuredTenancyWithAdditionalGrounds() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordAssuredAdditionalGroundsPage.PAGE_ID,
                               "hasOtherAdditionalGrounds=\"Yes\" AND claimDueToRentArrears=\"Yes\" AND "
                                   + PRIVATE_LANDLORD_ASSURED + " AND legislativeCountry=\"England\"");
        }

        @Test
        void shouldOfferThePrivateLandlordListWithoutTheRentArrearsGroundsOrTheRepealedGrounds() {
            assertThat(PrivateLandlordAssuredAdditionalMandatoryGround.values())
                .extracting(PrivateLandlordAssuredAdditionalMandatoryGround::getLabel)
                .startsWith("Owner occupier (ground 1)", "Sale of dwelling house (ground 1A)")
                .doesNotContain("Serious rent arrears (ground 8)", "Holiday let (ground 3)");
            assertThat(PrivateLandlordAssuredAdditionalDiscretionaryGround.values())
                .extracting(PrivateLandlordAssuredAdditionalDiscretionaryGround::getLabel)
                .doesNotContain("Rent arrears (ground 10)", "Persistent delay in paying rent (ground 11)",
                                "Employee of the landlord (ground 16)")
                .endsWith("Supported accommodation (ground 18)");
        }

        @Test
        void shouldRequireAGround() {
            AboutToStartOrSubmitResponse<PCSCase, State> response =
                callMidEventHandler(caseWith(new PrivateLandlordGroundsForPossession()));

            assertThat(response.getErrorMessageOverride()).isEqualTo("Please select at least one ground");
        }

        @Test
        void shouldAskForReasonsAndAcceptOtherDetails() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .additionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .additionalOtherGroundDescription("Unlicensed")
                .build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(grounds));

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldRefuseOtherDetailsOver500Characters() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .additionalOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .additionalOtherGroundDescription("x".repeat(501))
                .build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(grounds));

            assertThat(response.getErrorMessageOverride()).contains("Enter your grounds for possession");
        }
    }

    @Nested
    class NoRentArrearsGrounds extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordAssuredNoArrearsGroundsPage(
                new PossessionGroundsValidationUtil(TEXT_AREA_VALIDATION)));
        }

        @Test
        void shouldShowOnlyForAPrivateLandlordsAssuredTenancyWithoutRentArrears() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordAssuredNoArrearsGroundsPage.PAGE_ID,
                               "claimDueToRentArrears=\"No\" AND " + PRIVATE_LANDLORD_ASSURED
                                   + " AND legislativeCountry=\"England\"");
        }

        @Test
        void shouldOfferTheRentArrearsGroundsAsWell() {
            assertThat(PrivateLandlordAssuredMandatoryGround.values()).hasSize(26)
                .extracting(PrivateLandlordAssuredMandatoryGround::getLabel)
                .contains("Serious rent arrears (ground 8)")
                .doesNotContain("Holiday let (ground 3)");
            assertThat(PrivateLandlordAssuredDiscretionaryGround.values()).hasSize(11)
                .extracting(PrivateLandlordAssuredDiscretionaryGround::getLabel)
                .contains("Rent arrears (ground 10)", "Persistent delay in paying rent (ground 11)")
                .doesNotContain("Employee of the landlord (ground 16)");
        }

        @Test
        void shouldNotAskForReasonsWhenOnlyRentArrearsGroundsAreChosen() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_8))
                .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_10,
                                                      PrivateLandlordAssuredDiscretionaryGround.GROUND_11))
                .build();

            callMidEventHandler(caseWith(grounds));

            assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.NO);
        }

        @Test
        void shouldMakeTheClaimOneForRentArrearsWithTheOtherGroundsAsAdditionalGrounds() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_1,
                                                  PrivateLandlordAssuredMandatoryGround.GROUND_8))
                .noArrearsDiscretionaryGrounds(Set.of(PrivateLandlordAssuredDiscretionaryGround.GROUND_11,
                                                      PrivateLandlordAssuredDiscretionaryGround.GROUND_14))
                .noArrearsOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .noArrearsOtherGroundDescription("Unlicensed")
                .build();
            PCSCase caseData = caseWith(grounds);
            caseData.setClaimDueToRentArrears(YesOrNo.NO);

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
            assertThat(caseData.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds())
                .containsExactlyInAnyOrder(AssuredRentArrearsGround.SERIOUS_RENT_ARREARS_GROUND8,
                                           AssuredRentArrearsGround.PERSISTENT_DELAY_GROUND11);
            assertThat(caseData.getHasOtherAdditionalGrounds()).isEqualTo(YesOrNo.YES);
            assertThat(grounds.getAdditionalMandatoryGrounds())
                .containsExactly(PrivateLandlordAssuredAdditionalMandatoryGround.GROUND_1);
            assertThat(grounds.getAdditionalDiscretionaryGrounds())
                .containsExactly(PrivateLandlordAssuredAdditionalDiscretionaryGround.GROUND_14);
            assertThat(grounds.getAdditionalOtherGround()).containsExactly(AssuredAdditionalOtherGround.OTHER);
            assertThat(grounds.getAdditionalOtherGroundDescription()).isEqualTo("Unlicensed");
            assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.YES);
            assertThat(grounds.getNoArrearsMandatoryGrounds()).isEmpty();
            assertThat(grounds.getNoArrearsDiscretionaryGrounds()).isEmpty();
            assertThat(grounds.getNoArrearsOtherGround()).isEmpty();
            assertThat(grounds.getNoArrearsOtherGroundDescription()).isNull();
        }

        @Test
        void shouldKeepTheClaimNotForRentArrearsWhenNoRentArrearsGroundIsChosen() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                .build();
            PCSCase caseData = caseWith(grounds);
            caseData.setClaimDueToRentArrears(YesOrNo.NO);

            callMidEventHandler(caseData);

            assertThat(caseData.getClaimDueToRentArrears()).isEqualTo(YesOrNo.NO);
            assertThat(caseData.getAssuredRentArrearsPossessionGrounds()).isNull();
            assertThat(grounds.getNoArrearsMandatoryGrounds())
                .containsExactly(PrivateLandlordAssuredMandatoryGround.GROUND_6);
        }

        @Test
        void shouldAskForReasonsForAGroundThatNeedsOne() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .noArrearsMandatoryGrounds(Set.of(PrivateLandlordAssuredMandatoryGround.GROUND_6))
                .build();

            callMidEventHandler(caseWith(grounds));

            assertThat(grounds.getShowAssuredReasonsPage()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldRequireAGround() {
            assertThat(callMidEventHandler(caseWith(new PrivateLandlordGroundsForPossession()))
                           .getErrorMessageOverride())
                .isEqualTo("Please select at least one ground");
        }
    }

    @Nested
    class Reasons extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordAssuredGroundsReasonsPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldShowWhenAChosenGroundNeedsAReasonOnTheRouteTaken() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordAssuredGroundsReasonsPage.PAGE_ID,
                               PRIVATE_LANDLORD_ASSURED + " AND plGrounds_ShowAssuredReasonsPage=\"Yes\""
                                   + " AND (claimDueToRentArrears=\"No\" OR hasOtherAdditionalGrounds=\"Yes\")"
                                   + " AND legislativeCountry=\"England\"");
        }

        @Test
        void shouldShowAReasonForAGroundTickedOnEitherGroundsPage() {
            assertThat(PrivateLandlordAssuredGroundsReasonsPage.chosen(PrivateLandlordAssuredGround.GROUND_1A))
                .isEqualTo("plGrounds_AdditionalMandatoryGroundsCONTAINS\"GROUND_1A\""
                               + " OR plGrounds_NoArrearsMandatoryGroundsCONTAINS\"GROUND_1A\"");
            assertThat(PrivateLandlordAssuredGroundsReasonsPage.chosen(PrivateLandlordAssuredGround.GROUND_14))
                .isEqualTo("plGrounds_AdditionalDiscretionaryGroundsCONTAINS\"GROUND_14\""
                               + " OR plGrounds_NoArrearsDiscretionaryGroundsCONTAINS\"GROUND_14\"");
            assertThat(PrivateLandlordAssuredGroundsReasonsPage.chosen(PrivateLandlordAssuredGround.OTHER))
                .isEqualTo("plGrounds_AdditionalOtherGroundCONTAINS\"OTHER\""
                               + " OR plGrounds_NoArrearsOtherGroundCONTAINS\"OTHER\"");
        }

        @Test
        void shouldAskNoReasonForTheRentArrearsGroundsAndListTheRestInTheGroundsPagesOrder() {
            assertThat(PrivateLandlordAssuredGroundReasonsFields.REASON_FIELDS.keySet())
                .doesNotContain(PrivateLandlordAssuredGround.GROUND_8, PrivateLandlordAssuredGround.GROUND_10,
                                PrivateLandlordAssuredGround.GROUND_11)
                .containsExactlyElementsOf(Arrays.stream(PrivateLandlordAssuredGround.values())
                                               .filter(ground -> !ground.isRentArrears())
                                               .toList());
        }

        @Test
        void shouldRefuseAReasonOver500CharactersNamingTheGround() {
            PCSCase caseData = PCSCase.builder()
                .privateLandlordClaim(PrivateLandlordClaim.builder()
                    .assuredGroundReasons(PrivateLandlordAssuredGroundReasons.builder()
                                              .ground6("x".repeat(501))
                                              .build())
                    .build())
                .build();

            assertThat(callMidEventHandler(caseData).getErrorMessageOverride())
                .contains("Property required for redevelopment (ground 6)");
        }
    }

}
