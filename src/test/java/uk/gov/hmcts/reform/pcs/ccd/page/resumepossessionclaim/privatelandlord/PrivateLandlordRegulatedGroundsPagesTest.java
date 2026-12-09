package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.privatelandlord;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordGroundsForPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedDiscretionaryGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedMandatoryGround;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordRegulatedGroundsPagesTest {

    private static final TextAreaValidationService TEXT_AREA_VALIDATION = new TextAreaValidationService();
    private static final String PRIVATE_LANDLORD_REGULATED =
        "claimantTypePrivateLandlord=\"Yes\" AND tenancy_PrivateLandlordTypeOfTenancyLicence=\"REGULATED_TENANCY\"";

    private static PCSCase caseWith(PrivateLandlordGroundsForPossession grounds) {
        return PCSCase.builder()
            .privateLandlordClaim(PrivateLandlordClaim.builder().groundsForPossession(grounds).build())
            .build();
    }

    @Nested
    class Grounds extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordRegulatedGroundsPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldShowOnlyForAPrivateLandlordsRegulatedTenancy() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordRegulatedGroundsPage.PAGE_ID,
                               PRIVATE_LANDLORD_REGULATED + " AND legislativeCountry=\"England\"");
        }

        @Test
        void shouldOfferTheRentAct1977GroundsWithOthersInEachGroupInTheManageCaseStyle() {
            assertThat(PrivateLandlordRegulatedMandatoryGround.values())
                .extracting(PrivateLandlordRegulatedMandatoryGround::getLabel)
                .containsExactly("Returning owner occupier (ground 11)", "Landlord’s retirement home (ground 12)",
                                 "Holiday let (ground 13)", "Student let (ground 14)",
                                 "Minister of religion (ground 15)", "Agricultural employee (ground 16)",
                                 "Letting by armed forces personnel (ground 20)", "Others");
            assertThat(PrivateLandlordRegulatedDiscretionaryGround.values())
                .extracting(PrivateLandlordRegulatedDiscretionaryGround::getLabel)
                .startsWith("Rent arrears or breach of the tenancy (ground 1)")
                .endsWith("No right to rent (ground 10A)", "Others")
                .hasSize(11);
        }

        @Test
        void shouldRequireAGround() {
            assertThat(callMidEventHandler(caseWith(new PrivateLandlordGroundsForPossession()))
                           .getErrorMessageOverride())
                .isEqualTo("Please select at least one ground");
        }

        @Test
        void shouldRefuseOthersDetailsOver500Characters() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .regulatedMandatoryGrounds(Set.of(PrivateLandlordRegulatedMandatoryGround.OTHERS))
                .regulatedOtherGroundDescription("x".repeat(501))
                .build();

            assertThat(callMidEventHandler(caseWith(grounds)).getErrorMessageOverride())
                .contains("Give details of your other grounds for possession");
        }

        @Test
        void shouldNotAskForReasonsForOthersAlone() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.OTHERS))
                .regulatedOtherGroundDescription("Another reason")
                .build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseWith(grounds));

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(grounds.getShowRegulatedReasonsPage()).isEqualTo(YesOrNo.NO);
            assertThat(grounds.getRegulatedOtherGroundDescription()).isEqualTo("Another reason");
        }

        @Test
        void shouldDropTheOwedRentAndRentAnswersAndOthersDetailsWhenNoLongerAsked() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .regulatedMandatoryGrounds(Set.of(PrivateLandlordRegulatedMandatoryGround.REGULATED_GROUND_13))
                .regulatedOtherGroundDescription("Left over")
                .regulatedOwedRent(VerticalYesNo.YES)
                .build();
            PCSCase caseData = caseWith(grounds);
            caseData.setRentDetails(RentDetails.builder().currentRent(BigDecimal.TEN).build());

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(grounds.getRegulatedOwedRent()).isNull();
            assertThat(grounds.getRegulatedOtherGroundDescription()).isNull();
            assertThat(response.getData().getRentDetails().getCurrentRent()).isNull();
            assertThat(grounds.getShowRegulatedReasonsPage()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldKeepTheOwedRentAnswerWithGround1() {
            PrivateLandlordGroundsForPossession grounds = PrivateLandlordGroundsForPossession.builder()
                .regulatedDiscretionaryGrounds(Set.of(PrivateLandlordRegulatedDiscretionaryGround.REGULATED_GROUND_1))
                .regulatedOwedRent(VerticalYesNo.YES)
                .build();

            callMidEventHandler(caseWith(grounds));

            assertThat(grounds.getRegulatedOwedRent()).isEqualTo(VerticalYesNo.YES);
        }
    }

    @Nested
    class OwedRent extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordRegulatedOwedRentPage());
        }

        @Test
        void shouldShowOnlyWithGround1() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordRegulatedOwedRentPage.PAGE_ID,
                               PRIVATE_LANDLORD_REGULATED
                                   + " AND plGrounds_RegulatedDiscretionaryGroundsCONTAINS\"REGULATED_GROUND_1\""
                                   + " AND legislativeCountry=\"England\"");
        }
    }

    @Nested
    class Reasons extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordRegulatedGroundsReasonsPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldShowWhenAGroundOtherThanOthersIsChosen() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordRegulatedGroundsReasonsPage.PAGE_ID,
                               PRIVATE_LANDLORD_REGULATED + " AND plGrounds_ShowRegulatedReasonsPage=\"Yes\""
                                   + " AND legislativeCountry=\"England\"");
        }

        @Test
        void shouldShowEachReasonForItsGroupsGround() {
            assertThat(PrivateLandlordRegulatedGroundsReasonsPage.chosen(
                PrivateLandlordRegulatedGround.REGULATED_GROUND_13))
                .isEqualTo("plGrounds_RegulatedMandatoryGroundsCONTAINS\"REGULATED_GROUND_13\"");
            assertThat(PrivateLandlordRegulatedGroundsReasonsPage.chosen(
                PrivateLandlordRegulatedGround.REGULATED_GROUND_1))
                .isEqualTo("plGrounds_RegulatedDiscretionaryGroundsCONTAINS\"REGULATED_GROUND_1\"");
        }

        @Test
        void shouldListTheReasonsMandatoryGroundsFirst() {
            assertThat(PrivateLandlordRegulatedGroundReasons.REASON_FIELDS.keySet())
                .startsWith(PrivateLandlordRegulatedGround.REGULATED_GROUND_11)
                .endsWith(PrivateLandlordRegulatedGround.REGULATED_GROUND_10A)
                .hasSize(PrivateLandlordRegulatedGround.values().length);
        }

        @Test
        void shouldRefuseAReasonOver500Characters() {
            PCSCase caseData = PCSCase.builder()
                .privateLandlordClaim(PrivateLandlordClaim.builder()
                    .regulatedGroundReasons(PrivateLandlordRegulatedGroundReasons.builder()
                                                .ground13("x".repeat(501))
                                                .build())
                    .build())
                .build();

            assertThat(callMidEventHandler(caseData).getErrorMessageOverride())
                .contains("Holiday let (ground 13)");
        }
    }

}
