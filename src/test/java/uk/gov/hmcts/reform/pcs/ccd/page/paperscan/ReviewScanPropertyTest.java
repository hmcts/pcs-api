package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewScanPropertyTest {

    private static final LocalDate START = LocalDate.of(2019, 3, 1);

    private final ReviewScanProperty underTest = new ReviewScanProperty();

    @Test
    void shouldCopyTheScannedStartDateToTheWalesFieldsWhenTheCountryIsCorrectedToWales() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder().tenancyLicenceDate(START).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getOccupationLicenceDetailsWales().getLicenceStartDate()).isEqualTo(START);
    }

    @Test
    void shouldNotReplaceAWalesStartDateThatIsAlreadySet() {
        // Given
        LocalDate chosen = LocalDate.of(2020, 1, 1);
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .tenancyLicenceDetails(TenancyLicenceDetails.builder().tenancyLicenceDate(START).build())
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder().licenceStartDate(chosen).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getOccupationLicenceDetailsWales().getLicenceStartDate()).isEqualTo(chosen);
    }

    @Test
    void shouldCopyTheWalesStartDateBackWhenTheCountryIsCorrectedToEngland() {
        // Given
        PCSCase caseData = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .occupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder().licenceStartDate(START).build())
            .build();

        // When
        PCSCase result = midEvent(caseData);

        // Then
        assertThat(result.getTenancyLicenceDetails().getTenancyLicenceDate()).isEqualTo(START);
    }

    private PCSCase midEvent(PCSCase caseData) {
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);
        return underTest.midEvent(details, null).getData();
    }
}
