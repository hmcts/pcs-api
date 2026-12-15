package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.config.MapperConfig;
import uk.gov.hmcts.reform.pcs.exception.UnsubmittedDataException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResumeClaimTest extends BasePageTest {

    @Mock(strictness = LENIENT)
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private ModelMapper modelMapper;
    @Mock(strictness = LENIENT)
    private FeatureToggleService featureToggleService;

    private final EventId eventId = EventId.resumePossessionClaim;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new ResumeClaim(draftCaseDataService, modelMapper, featureToggleService));
    }

    @ParameterizedTest
    @MethodSource("unsubmittedDataScenarios")
    void shouldMergeInUnsubmittedData(PCSCase unsubmittedCaseData, YesOrNo keepAnswers, boolean shouldMerge) {
        // Given
        PCSCase caseData = mock(PCSCase.class);

        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, eventId))
            .thenReturn(Optional.ofNullable(unsubmittedCaseData));

        when(caseData.getResumeClaimKeepAnswers()).thenReturn(keepAnswers);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData()).isSameAs(caseData);
        if (shouldMerge) {
            verify(modelMapper).map(unsubmittedCaseData, caseData);
        } else {
            verify(modelMapper, never()).map(any(), eq(caseData));
        }
    }

    private static Stream<Arguments> unsubmittedDataScenarios() {
        PCSCase unsubmittedCaseData = mock(PCSCase.class);

        return Stream.of(
            // Existing unsubmitted data, Keep answers selection, Should merge data
            arguments(null, YesOrNo.NO, false),
            arguments(unsubmittedCaseData, YesOrNo.YES, true),
            arguments(unsubmittedCaseData, YesOrNo.NO, false)
        );
    }

    @Test
    void shouldKeepTheFeatureFlagsReadWhenTheEventStarted() {
        // Given
        setPageUnderTest(resumeClaimWithRealMapper());
        PCSCase draft = PCSCase.builder()
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.YES).build())
            .build();
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, eventId))
            .thenReturn(Optional.of(draft));

        PCSCase caseData = PCSCase.builder()
            .resumeClaimKeepAnswers(YesOrNo.YES)
            .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(VerticalYesNo.NO).build())
            .build();

        // When
        PCSCase resumed = callMidEventHandler(caseData).getData();

        // Then
        assertThat(resumed.getFeatureFlags().getLrPrivateLandlordMakeAClaimEnabled()).isEqualTo(VerticalYesNo.NO);
    }

    @ParameterizedTest
    @MethodSource("claimMadeForFlagScenarios")
    void shouldKeepWhoTheClaimIsForOnlyWhenTheFlagIsOn(boolean flagOn, FeatureFlags payloadFlags,
                                                       ClaimMadeFor expectedClaimMadeFor,
                                                       boolean expectClientDetails) {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.LR_PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(flagOn);
        setPageUnderTest(resumeClaimWithRealMapper());
        PCSCase draft = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder()
                                       .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                                       .firstName("Jo")
                                       .lastName("Smith")
                                       .build()).build())
            .build();
        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, eventId))
            .thenReturn(Optional.of(draft));

        PCSCase caseData = PCSCase.builder().resumeClaimKeepAnswers(YesOrNo.YES).featureFlags(payloadFlags).build();

        // When
        PCSCase resumed = callMidEventHandler(caseData).getData();

        // Then
        assertThat(resumed.getClaimMadeFor()).isEqualTo(expectedClaimMadeFor);
        assertThat(resumed.privateLandlordClaim().getClientClaimantDetails() != null).isEqualTo(expectClientDetails);
    }

    private static FeatureFlags flags(VerticalYesNo lrPrivateLandlord) {
        return FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(lrPrivateLandlord).build();
    }

    private static Stream<Arguments> claimMadeForFlagScenarios() {
        return Stream.of(
            arguments(true, null, ClaimMadeFor.A_CLIENT, true),
            arguments(true, flags(VerticalYesNo.NO), ClaimMadeFor.A_CLIENT, true),
            arguments(false, flags(VerticalYesNo.YES), null, false),
            arguments(false, null, null, false)
        );
    }

    private ResumeClaim resumeClaimWithRealMapper() {
        return new ResumeClaim(draftCaseDataService, new MapperConfig().modelMapper(), featureToggleService);
    }

    @Test
    void shouldThrowAnExceptionResumingWhenNoUnsubmittedData() {
        // Given
        PCSCase caseData = mock(PCSCase.class);

        when(draftCaseDataService.getUnsubmittedCaseData(TEST_CASE_REFERENCE, eventId))
            .thenReturn(Optional.empty());

        when(caseData.getResumeClaimKeepAnswers()).thenReturn(YesOrNo.YES);

        // When
        Throwable throwable = catchThrowable(() -> callMidEventHandler(caseData));

        // Then
        assertThat(throwable)
            .isInstanceOf(UnsubmittedDataException.class)
            .hasMessage("No unsubmitted case data found for case %s", TEST_CASE_REFERENCE);
    }

}
