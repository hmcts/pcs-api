package uk.gov.hmcts.reform.pcs.paperscan.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScanPrefillServiceTest {

    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private MoneyFormatter moneyFormatter;

    @InjectMocks
    private ScanPrefillService underTest;

    @Test
    void shouldPutEachExtractedValueIntoTheExistingCaseField() {
        // Given
        when(eligibilityService.checkEligibility(eq("M14 5TB"), eq(null)))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.ENGLAND).build());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.PROPERTY_ADDRESS, "14 Acacia Avenue\nManchester\nM14 5TB", FieldOutcome.EXTRACTED),
            field(ScanField.CLAIMANT_NAME, "Greenfield Housing Association", FieldOutcome.EXTRACTED),
            field(ScanField.DEFENDANT_NAMES, "John Smith and Jane Smith", FieldOutcome.EXTRACTED),
            field(ScanField.TENANCY_START_DATE, "1 March 2019", FieldOutcome.LOW_CONFIDENCE),
            field(ScanField.RENT_AMOUNT, "£120.50", FieldOutcome.EXTRACTED),
            field(ScanField.RENT_FREQUENCY, "weekly", FieldOutcome.EXTRACTED),
            field(ScanField.TOTAL_ARREARS, "£1,445.00", FieldOutcome.EXTRACTED)));

        // Then
        assertThat(caseData.getPropertyAddress().getAddressLine1()).isEqualTo("14 Acacia Avenue");
        assertThat(caseData.getPropertyAddress().getPostTown()).isEqualTo("Manchester");
        assertThat(caseData.getPropertyAddress().getPostCode()).isEqualTo("M14 5TB");
        assertThat(caseData.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(caseData.getClaimantInformation().getFallbackClaimantName())
            .isEqualTo("Greenfield Housing Association");
        assertThat(caseData.getDefendant1().getFirstName()).isEqualTo("John");
        assertThat(caseData.getDefendant1().getLastName()).isEqualTo("Smith");
        assertThat(caseData.getDefendant1().getNameKnown()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAddAnotherDefendant()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAdditionalDefendants()).singleElement()
            .extracting(ListValue::getValue)
            .returns("Jane", DefendantDetails::getFirstName)
            .returns("Smith", DefendantDetails::getLastName);
        assertThat(caseData.getTenancyLicenceDetails().getTenancyLicenceDate()).isEqualTo(LocalDate.of(2019, 3, 1));
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo(new BigDecimal("120.50"));
        assertThat(caseData.getRentDetails().getFrequency()).isEqualTo(RentPaymentFrequency.WEEKLY);
        assertThat(caseData.getRentArrears().getTotal()).isEqualByComparingTo(new BigDecimal("1445.00"));
    }

    @Test
    void shouldReadWhatTheFormsBoxesGiveAndWorkOutTheDailyCharge() {
        // Given
        when(eligibilityService.checkEligibility(eq("M21 9TB"), eq(null)))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.ENGLAND).build());
        when(moneyFormatter.formatFee(any())).thenReturn("£17.21");
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.PROPERTY_ADDRESS, "14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM219TB",
                  FieldOutcome.LOW_CONFIDENCE),
            field(ScanField.CLAIMANT_NAME, "Priya\tRaman\nDev\tRaman", FieldOutcome.EXTRACTED),
            field(ScanField.TENANCY_START_DATE, "01032019", FieldOutcome.EXTRACTED),
            field(ScanField.RENT_AMOUNT, "£ 120.50", FieldOutcome.EXTRACTED),
            field(ScanField.RENT_FREQUENCY, "week", FieldOutcome.EXTRACTED),
            field(ScanField.DAILY_RENT, "£ 17.21\nper day.", FieldOutcome.EXTRACTED)));

        // Then
        assertThat(caseData.getPropertyAddress().getAddressLine2()).isEqualTo("Chorlton");
        assertThat(caseData.getPropertyAddress().getPostTown()).isEqualTo("Manchester");
        assertThat(caseData.getPropertyAddress().getCounty()).isEqualTo("Greater Manchester");
        assertThat(caseData.getPropertyAddress().getPostCode()).isEqualTo("M21 9TB");
        assertThat(caseData.getClaimantInformation().getFallbackClaimantName()).isEqualTo("Priya Raman and Dev Raman");
        assertThat(caseData.getTenancyLicenceDetails().getTenancyLicenceDate()).isEqualTo(LocalDate.of(2019, 3, 1));
        assertThat(caseData.getRentDetails().getFrequency()).isEqualTo(RentPaymentFrequency.WEEKLY);
        assertThat(caseData.getRentDetails().getDailyCharge()).isEqualByComparingTo("17.21");
        assertThat(caseData.getRentDetails().getAmendedDailyCharge()).isEqualByComparingTo("17.21");
        assertThat(caseData.getRentDetails().getCalculatedDailyCharge()).isEqualByComparingTo("17.21");
        assertThat(caseData.getRentDetails().getFormattedCalculatedDailyCharge()).isEqualTo("£17.21");
    }

    @Test
    void shouldLeaveMissingAndUnreadableValuesBlank() {
        // Given
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.RENT_AMOUNT, "see schedule", FieldOutcome.UNREADABLE),
            ExtractedField.missing(ScanField.TOTAL_ARREARS, null, null)));

        // Then
        assertThat(caseData.getRentDetails()).isNull();
        assertThat(caseData.getRentArrears()).isNull();
        assertThat(caseData.getPropertyAddress()).isNull();
        verifyNoInteractions(eligibilityService);
    }

    @Test
    void shouldLeaveTheCountryForTheCaseworkerWhenThePostcodeIsNotAClearMatch() {
        // Given
        when(eligibilityService.checkEligibility(any(), any()))
            .thenReturn(EligibilityResult.builder().build());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.PROPERTY_ADDRESS, "1 High Street, Chester, CH1 1AA", FieldOutcome.EXTRACTED)));

        // Then
        assertThat(caseData.getLegislativeCountry()).isNull();
    }

    @Test
    void shouldGiveTheCountryOfAnEnglishPostcodeWithoutAnyCourtOrRegion() {
        // Given
        when(eligibilityService.checkEligibility(eq("M21 9TB"), eq(null)))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.ENGLAND).build());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(field(ScanField.PROPERTY_ADDRESS,
            "14 Acacia Avenue\tChorlton\tManchester\tGreater Manchester\tM219TB", FieldOutcome.LOW_CONFIDENCE)));

        // Then
        assertThat(caseData.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(caseData.getCaseManagementLocationNumber()).isNull();
        assertThat(caseData.getRegionId()).isNull();
    }

    @Test
    void shouldLeaveTheCountryEmptyForAPostcodeOutsideEnglandAndWales() {
        // Given
        when(eligibilityService.checkEligibility(eq("EH1 1AA"), eq(null)))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.SCOTLAND).build());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.PROPERTY_ADDRESS, "1 Royal Mile, Edinburgh, EH1 1AA", FieldOutcome.EXTRACTED)));

        // Then
        assertThat(caseData.getLegislativeCountry()).isNull();
    }

    @Test
    void shouldCarryTheTenancyStartDateToTheOccupationContractForAWelshProperty() {
        // Given
        when(eligibilityService.checkEligibility(eq("CF10 1AA"), eq(null)))
            .thenReturn(EligibilityResult.builder().legislativeCountry(LegislativeCountry.WALES).build());
        PCSCase caseData = PCSCase.builder().build();

        // When
        underTest.prefill(caseData, snapshot(
            field(ScanField.PROPERTY_ADDRESS, "1 Bute Street, Cardiff, CF10 1AA", FieldOutcome.EXTRACTED),
            field(ScanField.TENANCY_START_DATE, "1 March 2019", FieldOutcome.EXTRACTED)));

        // Then
        assertThat(caseData.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(caseData.getOccupationLicenceDetailsWales().getLicenceStartDate())
            .isEqualTo(LocalDate.of(2019, 3, 1));
    }

    private static ExtractedField field(ScanField field, String text, FieldOutcome outcome) {
        return new ExtractedField(field, "label", text, 0.9, 1, outcome);
    }

    private static PaperScanSnapshot snapshot(ExtractedField... fields) {
        return PaperScanFixtures.snapshot(PaperScanStatus.EXTRACTED).fields(List.of(fields)).build();
    }
}
