package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureAntisocialAdditionalGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleGroundsReasons;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleMandatoryGroundsAlternativeAccomm;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexiblePossessionGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim.util.PossessionGroundsValidationUtil;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY;

@ExtendWith(MockitoExtension.class)
public class SecureOrFlexibleGroundsForPossessionTest extends BasePageTest {

    private static final String OTHER_GROUND_DESCRIPTION = "Other ground description";
    private static final String OTHER_GROUND_REASON = "Other ground reason";

    @Mock
    private PossessionGroundsValidationUtil possessionGroundsValidationUtil;

    @BeforeEach
    void setUp() {
        lenient().when(possessionGroundsValidationUtil.validateOtherGroundDescription(any(), any()))
            .thenAnswer(invocation -> AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(invocation.getArgument(0))
                .build());
        setPageUnderTest(new SecureOrFlexibleGroundsForPossession(possessionGroundsValidationUtil));
    }

    @Test
    void shouldShowReasonsPageWhenOnlyOtherGroundSelected() {
        // Given
        PCSCase caseData = caseDataWithOtherGround(Set.of());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        assertThat(response.getData().getShowReasonsForGroundsPage()).isEqualTo(YesOrNo.YES);
        assertThat(response.getData().getRentArrearsOrBreachOfTenancy()).isEmpty();
    }

    @Test
    void shouldShowReasonsPageWhenRentArrearsGroundAndOtherGroundSelected() {
        // Given
        PCSCase caseData = caseDataWithOtherGround(Set.of(RENT_ARREARS_OR_BREACH_OF_TENANCY));

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData().getShowReasonsForGroundsPage()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldNotErrorWhenOtherGroundSelectedAndOtherGroundSetsAreNull() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                .secureOrFlexibleOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .secureOrFlexibleOtherGroundDescription(OTHER_GROUND_DESCRIPTION)
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        assertThat(response.getData().getShowReasonsForGroundsPage()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldReturnOtherGroundDescriptionValidationResponse() {
        // Given
        PCSCase caseData = caseDataWithOtherGround(Set.of());
        AboutToStartOrSubmitResponse<PCSCase, State> validationResponse =
            AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errors(List.of("too long"))
                .build();
        when(possessionGroundsValidationUtil.validateOtherGroundDescription(caseData, OTHER_GROUND_DESCRIPTION))
            .thenReturn(validationResponse);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        verify(possessionGroundsValidationUtil).validateOtherGroundDescription(caseData, OTHER_GROUND_DESCRIPTION);
        assertThat(response.getErrors()).containsExactly("too long");
    }

    @Test
    void shouldClearOtherGroundDescriptionAndReasonWhenOtherGroundDeselected() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                .secureOrFlexibleDiscretionaryGrounds(Set.of(SecureOrFlexibleDiscretionaryGrounds.DOMESTIC_VIOLENCE))
                .secureOrFlexibleDiscretionaryGroundsAlt(Set.of())
                .secureOrFlexibleMandatoryGrounds(Set.of())
                .secureOrFlexibleMandatoryGroundsAlt(Set.of())
                .secureAntisocialAdditionalGrounds(Set.of())
                .secureOrFlexibleOtherGround(Set.of())
                .secureOrFlexibleOtherGroundDescription("a".repeat(501))
                .build())
            .secureOrFlexibleGroundsReasons(SecureOrFlexibleGroundsReasons.builder()
                .secureOrFlexibleOtherGroundReason(OTHER_GROUND_REASON)
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        verify(possessionGroundsValidationUtil).validateOtherGroundDescription(caseData, null);
        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData().getSecureOrFlexiblePossessionGrounds()
                       .getSecureOrFlexibleOtherGroundDescription()).isNull();
        assertThat(response.getData().getSecureOrFlexibleGroundsReasons()
                       .getSecureOrFlexibleOtherGroundReason()).isNull();
    }

    @Test
    void shouldKeepOtherGroundDescriptionAndReasonWhenOtherGroundSelected() {
        // Given
        PCSCase caseData = caseDataWithOtherGround(Set.of());
        caseData.setSecureOrFlexibleGroundsReasons(SecureOrFlexibleGroundsReasons.builder()
            .secureOrFlexibleOtherGroundReason(OTHER_GROUND_REASON)
            .build());

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData().getSecureOrFlexiblePossessionGrounds()
                       .getSecureOrFlexibleOtherGroundDescription()).isEqualTo(OTHER_GROUND_DESCRIPTION);
        assertThat(response.getData().getSecureOrFlexibleGroundsReasons()
                       .getSecureOrFlexibleOtherGroundReason()).isEqualTo(OTHER_GROUND_REASON);
    }

    private static PCSCase caseDataWithOtherGround(Set<SecureOrFlexibleDiscretionaryGrounds> discretionaryGrounds) {
        return PCSCase.builder()
            .secureOrFlexiblePossessionGrounds(SecureOrFlexiblePossessionGrounds.builder()
                .secureOrFlexibleDiscretionaryGrounds(discretionaryGrounds)
                .secureOrFlexibleDiscretionaryGroundsAlt(Set.of())
                .secureOrFlexibleMandatoryGrounds(Set.of())
                .secureOrFlexibleMandatoryGroundsAlt(Set.of())
                .secureAntisocialAdditionalGrounds(Set.of())
                .secureOrFlexibleOtherGround(Set.of(AssuredAdditionalOtherGround.OTHER))
                .secureOrFlexibleOtherGroundDescription(OTHER_GROUND_DESCRIPTION)
                .build())
            .build();
    }

    @ParameterizedTest
    @MethodSource("groundsScenarios")
    void shouldSetSelectedGroundsAndShowReasonsFlag(
            Set<SecureOrFlexibleDiscretionaryGrounds> discretionaryGrounds,
            Set<SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm> discretionaryGroundsAlt,
            Set<SecureOrFlexibleMandatoryGrounds> mandatoryGrounds,
            Set<SecureOrFlexibleMandatoryGroundsAlternativeAccomm> mandatoryGroundsAlt,
            Set<SecureAntisocialAdditionalGrounds> secureAntisocialAdditionalGrounds,
            boolean expectNoGroundsSelectedError,
            boolean expectAntisocialAdditionalGroundsError,
            YesOrNo expectedShowReasonsPage) {

        SecureOrFlexiblePossessionGrounds secureOrFlexibleGrounds = SecureOrFlexiblePossessionGrounds.builder()
                .secureOrFlexibleDiscretionaryGrounds(discretionaryGrounds)
                .secureOrFlexibleDiscretionaryGroundsAlt(discretionaryGroundsAlt)
                .secureOrFlexibleMandatoryGrounds(mandatoryGrounds)
                .secureOrFlexibleMandatoryGroundsAlt(mandatoryGroundsAlt)
                .secureAntisocialAdditionalGrounds(secureAntisocialAdditionalGrounds)
                .build();
        // Given
        PCSCase caseData = PCSCase.builder()
                .secureOrFlexiblePossessionGrounds(secureOrFlexibleGrounds)
                .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        PCSCase updatedCaseData = response.getData();

        // Then
        if (expectNoGroundsSelectedError) {
            assertThat(response.getErrorMessageOverride()).contains("Please select at least one ground");
        } else if (expectAntisocialAdditionalGroundsError) {
            assertThat(response.getErrorMessageOverride())
                    .contains("Please select at least one absolute ground for possession for antisocial");
        } else {
            assertThat(updatedCaseData.getShowReasonsForGroundsPage()).isEqualTo(expectedShowReasonsPage);

            if (!discretionaryGrounds.contains(RENT_ARREARS_OR_BREACH_OF_TENANCY)) {
                assertThat(updatedCaseData.getRentArrearsOrBreachOfTenancy()).isEmpty();
            }
        }
    }

    private static Stream<Arguments> groundsScenarios() {
        return Stream.of(
                //Discretionary ground
                arguments(
                        Set.of(SecureOrFlexibleDiscretionaryGrounds.RIOT_OFFENCE),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        false,
                        false,
                        YesOrNo.YES
                ),
                //Discretionary Alt ground
                arguments(
                        Set.of(),
                        Set.of(SecureOrFlexibleDiscretionaryGroundsAlternativeAccomm.ADAPTED_ACCOMMODATION),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        false,
                        false,
                        YesOrNo.YES
                ),
                //Mandatory Alt ground
                arguments(
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        Set.of(SecureOrFlexibleMandatoryGroundsAlternativeAccomm.CHARITABLE_LANDLORD),
                        Set.of(),
                        false,
                        false,
                        YesOrNo.YES
                ),
                // No grounds selected > expect error
                arguments(
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        true,
                        false,
                        null
                ),
                // Mixed discretionary and mandatory grounds
                arguments(
                        Set.of(SecureOrFlexibleDiscretionaryGrounds.NUISANCE_OR_IMMORAL_USE),
                        Set.of(SecureOrFlexibleMandatoryGroundsAlternativeAccomm.PROPERTY_SOLD),
                        Set.of(),
                        Set.of(SecureOrFlexibleMandatoryGroundsAlternativeAccomm.OVERCROWDING),
                        Set.of(),
                        false,
                        false,
                        YesOrNo.YES
                ),
                // Only mandatory grounds
                arguments(
                        Set.of(),
                        Set.of(),
                        Set.of(SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL),
                        Set.of(SecureOrFlexibleMandatoryGroundsAlternativeAccomm.CHARITABLE_LANDLORD),
                        Set.of(SecureAntisocialAdditionalGrounds.S84A_CONDITION_1),
                        false,
                        false,
                        YesOrNo.YES
                ),
                // Only mandatory grounds with no absolute additional ground
                arguments(
                        Set.of(),
                        Set.of(),
                        Set.of(SecureOrFlexibleMandatoryGrounds.ANTI_SOCIAL),
                        Set.of(SecureOrFlexibleMandatoryGroundsAlternativeAccomm.CHARITABLE_LANDLORD),
                        Set.of(),
                        false,
                        true,
                        YesOrNo.YES
                ),
                // Only RENT_ARREARS_OR_BREACH_OF_TENANCY > showReasonsForGroundsPage = NO
                arguments(
                        Set.of(RENT_ARREARS_OR_BREACH_OF_TENANCY),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        Set.of(),
                        false,
                        false,
                        YesOrNo.NO
                )
        );
    }

}
