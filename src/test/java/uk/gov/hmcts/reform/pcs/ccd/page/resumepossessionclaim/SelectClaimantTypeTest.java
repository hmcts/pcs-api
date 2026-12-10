package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CanUploadNoticeServedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuy;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyDemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.UnderlesseeMortgageeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.ASBQuestionsDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PeriodicContractTermsWales;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.NO;
import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.YES;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.COMMUNITY_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.MORTGAGE_LENDER;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PRIVATE_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PROVIDER_OF_SOCIAL_HOUSING;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.WALES;

@ExtendWith(MockitoExtension.class)
class SelectClaimantTypeTest extends BasePageTest {

    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private FeatureToggleService featureToggleService;

    private final EventId eventId = EventId.resumePossessionClaim;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new SelectClaimantType(draftCaseDataService, featureToggleService));
    }

    @ParameterizedTest
    @MethodSource("claimantTypeScenarios")
    void shouldSetDisplayFlagsInMidEventCallback(LegislativeCountry legislativeCountry,
                                                 ClaimantType claimantType,
                                                 boolean privateLandlordFlagEnabled,
                                                 YesOrNo showNotEligibleEngland,
                                                 YesOrNo showNotEligibleWales,
                                                 YesOrNo privateLandlord) {
        // Given
        givenPrivateLandlordFlag(privateLandlordFlagEnabled);
        DynamicStringList claimantTypeSelection = createClaimantTypeSelection(claimantType);

        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(legislativeCountry)
            .claimantType(claimantTypeSelection)
            .build();

        // When
        callMidEventHandler(caseData);

        // Then
        assertThat(caseData.getShowClaimantTypeNotEligibleEngland()).isEqualTo(showNotEligibleEngland);
        assertThat(caseData.getShowClaimantTypeNotEligibleWales()).isEqualTo(showNotEligibleWales);
        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(privateLandlord);
    }

    @Test
    void shouldClearAnswersForHiddenPagesForAPrivateLandlord() {
        givenPrivateLandlordFlag(true);
        PCSCase caseData = caseDataWithAnswers(PRIVATE_LANDLORD);

        callMidEventHandler(caseData);

        assertThat(caseData.getPreActionProtocolCompleted()).isNull();
        assertThat(caseData.getPreActionProtocolIncompleteExplanation()).isNull();
        assertThat(caseData.getAlternativesToPossession()).isNull();
        assertThat(caseData.getSuspensionOfRightToBuy()).isNull();
        assertThat(caseData.getDemotionOfTenancy()).isNull();
        assertThat(caseData.getSuspensionOfRightToBuyDemotionOfTenancy()).isNull();
        assertThat(caseData.getProhibitedConductWalesClaim()).isNull();
        assertThat(caseData.getProhibitedConductWalesClaimDetails()).isNull();
        assertThat(caseData.getPeriodicContractTermsWales()).isNull();
        assertThat(caseData.getAsbQuestionsWales()).isNotNull();
    }

    @Test
    void shouldClearTheUnderlesseeOrMortgageeAnswersForAPrivateLandlord() {
        givenPrivateLandlordFlag(true);
        PCSCase caseData = caseDataWithAnswers(PRIVATE_LANDLORD);

        callMidEventHandler(caseData);

        assertThat(caseData.getHasUnderlesseeOrMortgagee()).isNull();
        assertThat(caseData.getUnderlesseeOrMortgagee1()).isNull();
        assertThat(caseData.getAddAdditionalUnderlesseeOrMortgagee()).isNull();
        assertThat(caseData.getAdditionalUnderlesseeOrMortgagee()).isNull();
    }

    @Test
    void shouldClearTheSingleSelectNoticeAnswersForAPrivateLandlord() {
        givenPrivateLandlordFlag(true);
        PCSCase caseData = caseDataWithAnswers(PRIVATE_LANDLORD);

        callMidEventHandler(caseData);

        NoticeServedDetails details = caseData.getNoticeServedDetails();
        assertThat(details.getServiceMethod()).isNull();
        assertThat(details.getHandedOverDateTime()).isNull();
        assertThat(details.getEmailSentDateTime()).isNull();
        assertThat(details.getOtherElectronicDateTime()).isNull();
        assertThat(details.getOtherDateTime()).isNull();
        assertThat(details.getAbleToUploadDocument()).isNull();
        assertThat(details.getServiceMethods()).containsExactly(NoticeServiceMethod.EMAIL);
        assertThat(details.getEmailSentDate()).isNotNull();
        assertThat(details.getPersonName()).isEqualTo("J Smith");
        assertThat(caseData.getNoticeNotServedReason()).isEqualTo("reason");
    }

    @ParameterizedTest
    @EnumSource(value = ClaimantType.class, names = "PRIVATE_LANDLORD", mode = EnumSource.Mode.EXCLUDE)
    void shouldClearThePrivateLandlordNoticeAnswersForAnyoneElse(ClaimantType claimantType) {
        givenPrivateLandlordFlag(true);
        PCSCase caseData = caseDataWithAnswers(claimantType);

        callMidEventHandler(caseData);

        NoticeServedDetails details = caseData.getNoticeServedDetails();
        assertThat(details.getServiceMethods()).isNull();
        assertThat(details.getEmailSentDate()).isNull();
        assertThat(details.getHandedOverDate()).isNull();
        assertThat(details.getOtherElectronicDate()).isNull();
        assertThat(details.getOtherDate()).isNull();
        assertThat(details.getPrivateLandlordAbleToUploadDocument()).isNull();
        assertThat(caseData.getNoticeNotServedReason()).isNull();
        assertThat(details.getServiceMethod()).isEqualTo(NoticeServiceMethod.EMAIL);
        assertThat(details.getEmailSentDateTime()).isNotNull();
        assertThat(details.getAbleToUploadDocument()).isEqualTo(CanUploadNoticeServedDocument.Yes);
        assertThat(details.getPersonName()).isEqualTo("J Smith");
    }

    @ParameterizedTest
    @MethodSource("answersKeptScenarios")
    void shouldKeepAnswersWhenNotAPrivateLandlordRoute(ClaimantType claimantType, boolean flagEnabled) {
        givenPrivateLandlordFlag(flagEnabled);
        PCSCase caseData = caseDataWithAnswers(claimantType);

        callMidEventHandler(caseData);

        assertThat(caseData.getPreActionProtocolCompleted()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAlternativesToPossession()).isNotEmpty();
        assertThat(caseData.getSuspensionOfRightToBuy()).isNotNull();
        assertThat(caseData.getDemotionOfTenancy()).isNotNull();
        assertThat(caseData.getProhibitedConductWalesClaim()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getPeriodicContractTermsWales()).isNotNull();
        assertThat(caseData.getHasUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getUnderlesseeOrMortgagee1()).isNotNull();
        assertThat(caseData.getAddAdditionalUnderlesseeOrMortgagee()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAdditionalUnderlesseeOrMortgagee()).hasSize(1);
    }

    @Test
    void shouldRetainDerivedFieldsAcrossPages() {
        List<Field> fields = event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .toList();

        // featureFlags belongs to one page per event, and that page's show condition goes with it
        assertThat(fields).noneMatch(field -> "featureFlags".equals(field.getId()));
        assertThat(fields)
            .filteredOn(field -> "claimantTypePrivateLandlord".equals(field.getId()))
            .hasSize(1)
            .allSatisfy(field -> {
                assertThat(field.getShowCondition()).isEqualTo(NEVER_SHOW);
                assertThat(field.getContext()).isEqualTo(DisplayContext.ReadOnly);
                assertThat(field.isRetainHiddenValue()).isTrue();
            });
    }

    @Test
    void shouldRemoveDraftDataIfUserChoseNotToResume() {
        // Given
        DynamicStringList claimantTypeSelection = createClaimantTypeSelection(PROVIDER_OF_SOCIAL_HOUSING);

        PCSCase caseData = PCSCase.builder()
            .claimantType(claimantTypeSelection)
            .hasUnsubmittedCaseData(YES)
            .resumeClaimKeepAnswers(NO)
            .build();

        // When
        callMidEventHandler(caseData);

        // Then
        verify(draftCaseDataService).deleteUnsubmittedCaseData(TEST_CASE_REFERENCE, eventId);
        assertThat(caseData.getHasUnsubmittedCaseData()).isEqualTo(NO);
    }

    private static Stream<Arguments> claimantTypeScenarios() {

        return Stream.of(
            // Country, claimant type, flag on, show England ineligible page, show Wales ineligible page,
            // private landlord
            arguments(ENGLAND, PROVIDER_OF_SOCIAL_HOUSING, false, NO, NO, NO),
            arguments(ENGLAND, PROVIDER_OF_SOCIAL_HOUSING, true, NO, NO, NO),
            arguments(WALES, COMMUNITY_LANDLORD, false, NO, NO, NO),
            arguments(WALES, COMMUNITY_LANDLORD, true, NO, NO, NO),

            arguments(ENGLAND, PRIVATE_LANDLORD, false, YES, NO, NO),
            arguments(ENGLAND, PRIVATE_LANDLORD, true, NO, NO, YES),
            arguments(WALES, PRIVATE_LANDLORD, false, NO, YES, NO),
            arguments(WALES, PRIVATE_LANDLORD, true, NO, NO, YES),

            arguments(ENGLAND, MORTGAGE_LENDER, false, YES, NO, NO),
            arguments(ENGLAND, MORTGAGE_LENDER, true, YES, NO, NO),
            arguments(ENGLAND, OTHER, false, YES, NO, NO),
            arguments(ENGLAND, OTHER, true, YES, NO, NO),
            arguments(WALES, MORTGAGE_LENDER, false, NO, YES, NO),
            arguments(WALES, MORTGAGE_LENDER, true, NO, YES, NO),
            arguments(WALES, OTHER, false, NO, YES, NO),
            arguments(WALES, OTHER, true, NO, YES, NO)
        );

    }

    private static Stream<Arguments> answersKeptScenarios() {
        return Stream.of(
            arguments(PROVIDER_OF_SOCIAL_HOUSING, true),
            arguments(COMMUNITY_LANDLORD, true),
            arguments(PRIVATE_LANDLORD, false)
        );
    }

    private void givenPrivateLandlordFlag(boolean enabled) {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM))
            .thenReturn(enabled);
    }

    private static PCSCase caseDataWithAnswers(ClaimantType claimantType) {
        return PCSCase.builder()
            .legislativeCountry(ENGLAND)
            .claimantType(createClaimantTypeSelection(claimantType))
            .preActionProtocolCompleted(VerticalYesNo.YES)
            .preActionProtocolIncompleteExplanation("explanation")
            .alternativesToPossession(Set.of(AlternativesToPossession.DEMOTION_OF_TENANCY))
            .suspensionOfRightToBuy(SuspensionOfRightToBuy.builder().reason("reason").build())
            .demotionOfTenancy(DemotionOfTenancy.builder().reason("reason").build())
            .suspensionOfRightToBuyDemotionOfTenancy(
                SuspensionOfRightToBuyDemotionOfTenancy.builder().suspensionOrderReason("reason").build())
            .prohibitedConductWalesClaim(VerticalYesNo.YES)
            .prohibitedConductWalesClaimDetails("details")
            .periodicContractTermsWales(PeriodicContractTermsWales.builder().detailsOfTerms("terms").build())
            .asbQuestionsWales(ASBQuestionsDetailsWales.builder().antisocialBehaviour(VerticalYesNo.YES).build())
            .hasUnderlesseeOrMortgagee(VerticalYesNo.YES)
            .underlesseeOrMortgagee1(UnderlesseeMortgageeDetails.builder().name("Bank").build())
            .addAdditionalUnderlesseeOrMortgagee(VerticalYesNo.YES)
            .additionalUnderlesseeOrMortgagee(List.of(ListValue.<UnderlesseeMortgageeDetails>builder()
                .value(UnderlesseeMortgageeDetails.builder().name("Lender").build()).build()))
            .noticeNotServedReason("reason")
            .noticeServedDetails(NoticeServedDetails.builder()
                .serviceMethod(NoticeServiceMethod.EMAIL)
                .emailSentDateTime(LocalDateTime.of(2026, 3, 1, 10, 0))
                .ableToUploadDocument(CanUploadNoticeServedDocument.Yes)
                .serviceMethods(Set.of(NoticeServiceMethod.EMAIL))
                .emailSentDate(LocalDate.of(2026, 3, 1))
                .privateLandlordAbleToUploadDocument(VerticalYesNo.YES)
                .personName("J Smith")
                .build())
            .build();
    }

    private static DynamicStringList createClaimantTypeSelection(ClaimantType claimantType) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(claimantType.name()).build())
            .build();
    }

}
