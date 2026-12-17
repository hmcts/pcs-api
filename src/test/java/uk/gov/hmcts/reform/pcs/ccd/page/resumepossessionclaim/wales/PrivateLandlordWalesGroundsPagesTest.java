package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.wales;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOtherGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.EstateManagementGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.GroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PrivateLandlordDiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractDiscretionaryGroundsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.SecureContractGroundsForPossessionWales;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordWalesGroundsPagesTest {

    private static final TextAreaValidationService TEXT_AREA_VALIDATION = new TextAreaValidationService();

    private static Map<String, Field<?, ?, ?, ?>> fieldsOf(Event<PCSCase, UserRole, State> event) {
        return event.getFields().getFields().stream()
            .map(fieldBuilder -> (Field<?, ?, ?, ?>) fieldBuilder.build())
            .collect(Collectors.toMap(Field::getId, Function.identity(), (first, second) -> first));
    }

    @Nested
    class StandardContract extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new GroundsForPossessionWalesPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldGiveAPrivateLandlordTheListWithOthersAndKeepTheSocialListHiddenButHeld() {
            Map<String, Field<?, ?, ?, ?>> fields = fieldsOf(event);

            assertThat(fields.get("possessionGroundsWales_DiscretionaryGrounds").getShowCondition())
                .isEqualTo("claimantTypePrivateLandlord!=\"Yes\"");
            assertThat(fields.get("possessionGroundsWales_DiscretionaryGrounds").isRetainHiddenValue()).isTrue();
            assertThat(fields.get("possessionGroundsWales_PrivateLandlordDiscretionaryGrounds").getShowCondition())
                .isEqualTo("claimantTypePrivateLandlord=\"Yes\"");
            assertThat(fields.get("possessionGroundsWales_PrivateLandlordOtherGroundsDetails").getShowCondition())
                .isEqualTo("possessionGroundsWales_PrivateLandlordDiscretionaryGroundsCONTAINS\"OTHERS\"");
            assertThat(PrivateLandlordDiscretionaryGroundWales.values())
                .extracting(PrivateLandlordDiscretionaryGroundWales::getLabel)
                .containsExactly("Rent arrears (breach of contract) (section 157)",
                                 "Antisocial behaviour (breach of contract) (section 157)",
                                 "Other breach of contract (section 157)",
                                 "Estate management grounds (section 160)", "Others");
        }

        @Test
        void shouldNotOfferTheFiveGroundListToASocialLandlordsOtherContract() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry("groundsForPossessionWales",
                               "legislativeCountry=\"Wales\" AND (occupationLicenceTypeWales=\"STANDARD_CONTRACT\""
                                   + " OR occupationLicenceTypeWales=\"OTHER\")"
                                   + " AND showPrivateLandlordOtherContractGroundsWales!=\"Yes\"");
        }

        @Test
        void shouldCopyAPrivateLandlordsGroundsToTheSocialListAndSkipTheReasonsForOthersAlone() {
            GroundsForPossessionWales grounds = GroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.OTHERS))
                .privateLandlordOtherGroundsDetails("Company let")
                .build();
            PCSCase caseData = PCSCase.builder()
                .claimantTypePrivateLandlord(YesOrNo.YES)
                .groundsForPossessionWales(grounds)
                .showReasonsForGroundsPageWales(YesOrNo.YES)
                .build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(grounds.getDiscretionaryGrounds()).isEmpty();
            assertThat(response.getData().getShowReasonsForGroundsPageWales()).isEqualTo(YesOrNo.NO);
            assertThat(response.getData().getShowASBQuestionsPageWales()).isEqualTo(YesOrNo.NO);
        }

        @Test
        void shouldAskForReasonsForAPrivateLandlordsEstateManagementGrounds() {
            GroundsForPossessionWales grounds = GroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(Set.of(
                    PrivateLandlordDiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160))
                .estateManagementGrounds(Set.of(EstateManagementGroundsWales.BUILDING_WORKS))
                .privateLandlordOtherGroundsDetails("Not asked for")
                .build();
            PCSCase caseData = PCSCase.builder().claimantTypePrivateLandlord(YesOrNo.YES)
                .groundsForPossessionWales(grounds).build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(grounds.getDiscretionaryGrounds())
                .containsExactly(DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160);
            assertThat(grounds.getPrivateLandlordOtherGroundsDetails()).isNull();
            assertThat(response.getData().getShowReasonsForGroundsPageWales()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldRefuseOthersDetailsOver500Characters() {
            PCSCase caseData = PCSCase.builder()
                .claimantTypePrivateLandlord(YesOrNo.YES)
                .groundsForPossessionWales(GroundsForPossessionWales.builder()
                    .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.OTHERS))
                    .privateLandlordOtherGroundsDetails("x".repeat(501))
                    .build())
                .build();

            assertThat(callMidEventHandler(caseData).getErrorMessageOverride())
                .contains("Give details of your other grounds for possession");
        }

        @Test
        void shouldLeaveASocialLandlordsGroundsAsTheyAre() {
            GroundsForPossessionWales grounds = GroundsForPossessionWales.builder()
                .discretionaryGrounds(Set.of(DiscretionaryGroundWales.RENT_ARREARS_S157))
                .build();
            PCSCase caseData = PCSCase.builder().claimantTypePrivateLandlord(YesOrNo.NO)
                .groundsForPossessionWales(grounds).build();

            callMidEventHandler(caseData);

            assertThat(grounds.getDiscretionaryGrounds()).containsExactly(DiscretionaryGroundWales.RENT_ARREARS_S157);
        }
    }

    @Nested
    class SecureContract extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new SecureContractGroundsForPossessionWalesPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldGiveAPrivateLandlordTheListWithOthers() {
            Map<String, Field<?, ?, ?, ?>> fields = fieldsOf(event);

            assertThat(fields.get("secureGroundsWales_DiscretionaryGrounds").getShowCondition())
                .isEqualTo("claimantTypePrivateLandlord!=\"Yes\"");
            assertThat(fields.get("secureGroundsWales_PrivateLandlordDiscretionaryGrounds").getShowCondition())
                .isEqualTo("claimantTypePrivateLandlord=\"Yes\"");
        }

        @Test
        void shouldCopyAPrivateLandlordsGroundsToTheSecureContractList() {
            SecureContractGroundsForPossessionWales grounds = SecureContractGroundsForPossessionWales.builder()
                .privateLandlordDiscretionaryGrounds(Set.of(
                    PrivateLandlordDiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157,
                    PrivateLandlordDiscretionaryGroundWales.OTHERS))
                .privateLandlordOtherGroundsDetails("Company let")
                .build();
            PCSCase caseData = PCSCase.builder().claimantTypePrivateLandlord(YesOrNo.YES)
                .secureContractGroundsForPossessionWales(grounds).build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(grounds.getDiscretionaryGrounds())
                .containsExactly(SecureContractDiscretionaryGroundsWales.ANTISOCIAL_BEHAVIOUR_S157);
            assertThat(response.getData().getShowASBQuestionsPageWales()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldAcceptOthersAlone() {
            PCSCase caseData = PCSCase.builder()
                .claimantTypePrivateLandlord(YesOrNo.YES)
                .secureContractGroundsForPossessionWales(SecureContractGroundsForPossessionWales.builder()
                    .privateLandlordDiscretionaryGrounds(Set.of(PrivateLandlordDiscretionaryGroundWales.OTHERS))
                    .privateLandlordOtherGroundsDetails("Company let")
                    .build())
                .build();

            AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(response.getData().getShowReasonsForGroundsPageWales()).isEqualTo(YesOrNo.NO);
        }
    }

    @Nested
    class OtherContractGrounds extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordOtherContractGroundsWalesPage());
        }

        @Test
        void shouldShowOnlyForAPrivateLandlordsOtherContract() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordOtherContractGroundsWalesPage.PAGE_ID,
                               "legislativeCountry=\"Wales\" AND showPrivateLandlordOtherContractGroundsWales=\"Yes\"");
        }

        @Test
        void shouldRequireAGround() {
            assertThat(callMidEventHandler(PCSCase.builder().build()).getErrorMessageOverride())
                .isEqualTo("Please select at least one ground");
        }

        @Test
        void shouldAskForReasonsForEveryGroundButRentArrearsAndSkipTheStandardContractPages() {
            PCSCase rentArrearsOnly = otherContract(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS));
            PCSCase withBreach = otherContract(Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS,
                                                      IntroductoryDemotedOrOtherGrounds.BREACH_OF_THE_TENANCY));

            PCSCase rentArrearsResult = callMidEventHandler(rentArrearsOnly).getData();
            PCSCase breachResult = callMidEventHandler(withBreach).getData();

            assertThat(rentArrearsResult.privateLandlordClaim().getShowPrivateLandlordOtherContractReasonsWales())
                .isEqualTo(YesOrNo.NO);
            assertThat(breachResult.privateLandlordClaim().getShowPrivateLandlordOtherContractReasonsWales())
                .isEqualTo(YesOrNo.YES);
            assertThat(breachResult.getShowReasonsForGroundsPageWales()).isEqualTo(YesOrNo.NO);
            assertThat(breachResult.getShowASBQuestionsPageWales()).isEqualTo(YesOrNo.NO);
        }

        private static PCSCase otherContract(Set<IntroductoryDemotedOrOtherGrounds> grounds) {
            return PCSCase.builder()
                .privateLandlordClaim(PrivateLandlordClaim.builder()
                                          .privateLandlordOtherContractGroundsWales(grounds).build())
                .showReasonsForGroundsPageWales(YesOrNo.YES)
                .build();
        }
    }

    @Nested
    class OtherContractReasons extends BasePageTest {

        @BeforeEach
        void setUp() {
            setPageUnderTest(new PrivateLandlordOtherContractReasonsWalesPage(TEXT_AREA_VALIDATION));
        }

        @Test
        void shouldShowWhenAGroundNeedsAReason() {
            assertThat(event.getFields().getPageShowConditions())
                .containsEntry(PrivateLandlordOtherContractReasonsWalesPage.PAGE_ID,
                               "legislativeCountry=\"Wales\" AND showPrivateLandlordOtherContractGroundsWales=\"Yes\""
                                   + " AND showPrivateLandlordOtherContractReasonsWales=\"Yes\"");
        }

        @Test
        void shouldShowNoReasonForRentArrears() {
            assertThat(fieldsOf(event).values())
                .extracting(Field::getShowCondition)
                .noneMatch(condition -> condition != null && condition.contains("RENT_ARREARS"));
        }

        @Test
        void shouldRefuseAReasonOver500Characters() {
            PCSCase caseData = PCSCase.builder()
                .privateLandlordClaim(PrivateLandlordClaim.builder()
                    .privateLandlordOtherContractReasonsWales(IntroductoryDemotedOtherGroundReason.builder()
                                                                  .breachOfTheTenancyGround("x".repeat(501))
                                                                  .build())
                    .build())
                .build();

            assertThat(callMidEventHandler(caseData).getErrorMessageOverride()).contains("Breach of the tenancy");
        }
    }

}
