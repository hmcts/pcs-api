package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuy;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyDemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.ASBQuestionsDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PeriodicContractTermsWales;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.verify;
import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.NO;
import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.YES;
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

    private final EventId eventId = EventId.resumePossessionClaim;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new SelectClaimantType(draftCaseDataService));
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
        DynamicStringList claimantTypeSelection = createClaimantTypeSelection(claimantType);

        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(legislativeCountry)
            .claimantType(claimantTypeSelection)
            .featureFlags(flags(privateLandlordFlagEnabled))
            .build();

        // When
        callMidEventHandler(caseData);

        // Then
        assertThat(caseData.getShowClaimantTypeNotEligibleEngland()).isEqualTo(showNotEligibleEngland);
        assertThat(caseData.getShowClaimantTypeNotEligibleWales()).isEqualTo(showNotEligibleWales);
        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(privateLandlord);
    }

    @Test
    void shouldTreatMissingFeatureFlagsAsOff() {
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(ENGLAND)
            .claimantType(createClaimantTypeSelection(PRIVATE_LANDLORD))
            .build();

        callMidEventHandler(caseData);

        assertThat(caseData.getShowClaimantTypeNotEligibleEngland()).isEqualTo(YES);
        assertThat(caseData.getClaimantTypePrivateLandlord()).isEqualTo(NO);
    }

    @Test
    void shouldClearAnswersForHiddenPagesForAPrivateLandlord() {
        PCSCase caseData = caseDataWithAnswers(PRIVATE_LANDLORD, true);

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

    @ParameterizedTest
    @MethodSource("answersKeptScenarios")
    void shouldKeepAnswersWhenNotAPrivateLandlordRoute(ClaimantType claimantType, boolean flagEnabled) {
        PCSCase caseData = caseDataWithAnswers(claimantType, flagEnabled);

        callMidEventHandler(caseData);

        assertThat(caseData.getPreActionProtocolCompleted()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAlternativesToPossession()).isNotEmpty();
        assertThat(caseData.getSuspensionOfRightToBuy()).isNotNull();
        assertThat(caseData.getDemotionOfTenancy()).isNotNull();
        assertThat(caseData.getProhibitedConductWalesClaim()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getPeriodicContractTermsWales()).isNotNull();
    }

    @Test
    void shouldRetainDerivedFieldsAcrossPages() {
        List<Field> fields = event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .toList();

        assertThat(fields)
            .filteredOn(field -> "claimantTypePrivateLandlord".equals(field.getId())
                || "featureFlags".equals(field.getId()))
            .hasSize(2)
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

    private static PCSCase caseDataWithAnswers(ClaimantType claimantType, boolean flagEnabled) {
        return PCSCase.builder()
            .legislativeCountry(ENGLAND)
            .claimantType(createClaimantTypeSelection(claimantType))
            .featureFlags(flags(flagEnabled))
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
            .build();
    }

    private static FeatureFlags flags(boolean privateLandlordFlagEnabled) {
        return FeatureFlags.builder()
            .lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.from(privateLandlordFlagEnabled))
            .build();
    }

    private static DynamicStringList createClaimantTypeSelection(ClaimantType claimantType) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(claimantType.name()).build())
            .build();
    }

}
