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
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.lenient;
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
        lenient().when(featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM))
            .thenReturn(privateLandlordFlagEnabled);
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

    private static DynamicStringList createClaimantTypeSelection(ClaimantType claimantType) {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder().code(claimantType.name()).build())
            .build();
    }

}
