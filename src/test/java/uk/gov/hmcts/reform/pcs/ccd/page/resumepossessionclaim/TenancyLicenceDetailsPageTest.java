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
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.DISALLOWED_FILE_TYPE_ERROR;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.TENANCY_LICENCE_DOCUMENT_REQUIRED;
import static uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData.documentsWithFilenames;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

@ExtendWith(MockitoExtension.class)

class TenancyLicenceDetailsPageTest extends BasePageTest {


    private static final LocalDate FIXED_CURRENT_DATE = LocalDate.of(2025, 8, 27);

    @Mock
    private Clock ukClock;
    @Mock
    private TextAreaValidationService textAreaValidationService;

    @BeforeEach
    void setUp() {
        when(ukClock.instant()).thenReturn(FIXED_CURRENT_DATE.atTime(10, 20).atZone(UK_ZONE_ID).toInstant());
        when(ukClock.getZone()).thenReturn(UK_ZONE_ID);

        lenient().doAnswer(invocation -> {
            Object caseData = invocation.getArgument(0);
            List<String> errors = invocation.getArgument(1);
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data((PCSCase) caseData)
                .errorMessageOverride(errors.isEmpty() ? null : String.join("\n", errors))
                .build();
        }).when(textAreaValidationService).createValidationResponse(any(), anyList());

        setPageUnderTest(new TenancyLicenceDetailsPage(
            ukClock, textAreaValidationService,
            DocumentTestData.restrictionEnabledFileUploadValidationService(),
            new PrivateLandlordTenancyAnswersCleaner()));
    }

    @ParameterizedTest
    @MethodSource("tenancyDateScenarios")
    void shouldThrowErrorWhenDateIsTodayOrInTheFuture(LocalDate date,
                                                      Boolean isValid,
                                                      TenancyLicenceType  tenancyLicence) {
        // Given
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .tenancyLicenceDate(date)
                .typeOfTenancyLicence(tenancyLicence)
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        if (!isValid) {
            assertThat(response.getErrorMessageOverride())
                .isEqualTo("Date the tenancy or licence began must be in the past");
        } else {
            assertThat(response.getErrorMessageOverride()).isNull();
            assertThat(response.getData().getTenancyLicenceDetails() != null
                    ? response.getData().getTenancyLicenceDetails().getTenancyLicenceDate() : null)
                .isEqualTo(date);
        }

    }

    @Test
    void shouldValidateDetailsOfOtherTypeOfTenancyLicenceInput() {
        // Given
        String detailsOfOtherTypeOfTenancyLicence = "no documents details";
        String label = "Give details of the type of tenancy or licence agreement that’s in place";
        Integer characterLimit = 500;
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                                       .typeOfTenancyLicence(TenancyLicenceType.OTHER)
                                       .detailsOfOtherTypeOfTenancyLicence(detailsOfOtherTypeOfTenancyLicence)
                                       .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        verify(textAreaValidationService, times(1))
            .validateSingleTextArea(eq(detailsOfOtherTypeOfTenancyLicence), eq(label), eq(characterLimit));
    }

    @Test
    void shouldValidateReasonsForNoTenancyLicenceDocumentsInput() {
        // Given
        String reasonsForNoTenancyLicenceDocuments = "no documents details";
        String label = "Explain why you do not have a copy of the tenancy or licence agreement";
        Integer characterLimit = 500;
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                                       .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                                       .typeOfTenancyLicence(TenancyLicenceType.OTHER)
                                       .reasonsForNoTenancyLicenceDocuments(reasonsForNoTenancyLicenceDocuments)
                                       .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
        verify(textAreaValidationService, times(1))
            .validateSingleTextArea(eq(reasonsForNoTenancyLicenceDocuments), eq(label), eq(characterLimit));
    }

    @Test
    void shouldReturnErrorWhenTenancyLicenceDocumentIsDisallowedFileType() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                .typeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY)
                .hasCopyOfTenancyLicence(VerticalYesNo.YES)
                .tenancyLicenceDocuments(documentsWithFilenames("tenancy.mp3"))
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride())
            .isNotNull()
            .contains(DISALLOWED_FILE_TYPE_ERROR);
    }

    @Test
    void shouldNotReturnErrorWhenTenancyLicenceDocumentIsAllowedFileType() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                .typeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY)
                .hasCopyOfTenancyLicence(VerticalYesNo.YES)
                .tenancyLicenceDocuments(documentsWithFilenames("tenancy.pdf"))
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
    }

    @Test
    void shouldReturnRequiredErrorWhenCopyHeldButNoDocumentUploaded() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                .typeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY)
                .hasCopyOfTenancyLicence(VerticalYesNo.YES)
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride())
            .isEqualTo(TENANCY_LICENCE_DOCUMENT_REQUIRED);
    }

    @Test
    void shouldNotRequireDocumentWhenNoCopyOfTenancyLicenceHeld() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .tenancyLicenceDetails(TenancyLicenceDetails.builder()
                .tenancyLicenceDate(FIXED_CURRENT_DATE.minusDays(1))
                .typeOfTenancyLicence(TenancyLicenceType.INTRODUCTORY_TENANCY)
                .hasCopyOfTenancyLicence(VerticalYesNo.NO)
                .build())
            .build();

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrorMessageOverride()).isNull();
    }

    private static Stream<Arguments> tenancyDateScenarios() {
        return Stream.of(
            arguments(FIXED_CURRENT_DATE.plusDays(1), false, TenancyLicenceType.ASSURED_TENANCY),
            arguments(FIXED_CURRENT_DATE, false, null, TenancyLicenceType.DEMOTED_TENANCY),
            arguments(FIXED_CURRENT_DATE.minusDays(1), true, TenancyLicenceType.INTRODUCTORY_TENANCY),
            arguments(FIXED_CURRENT_DATE.minusYears(5), true, TenancyLicenceType.OTHER)
        );
    }
}
