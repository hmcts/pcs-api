package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.util.DailyRentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

/**
 * Puts what was read from a scan into the case data the review event shows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanPrefillService {

    private final EligibilityService eligibilityService;
    private final MoneyFormatter moneyFormatter;

    public void prefill(PCSCase caseData, PaperScanSnapshot scan) {
        caseData.setPaperScanDocument(scan.toDocument());

        scan.fields().stream()
            .filter(field -> field.outcome().hasUsableValue())
            .forEach(field -> applyField(caseData, field));

        resolveLegislativeCountry(caseData);
        showScannedDailyRateAsTheCalculatedChargeIs(caseData);
        carryTenancyStartDateToWales(caseData);
        DailyRentDetails.calculate(caseData.getRentDetails(), moneyFormatter);
    }

    private void showScannedDailyRateAsTheCalculatedChargeIs(PCSCase caseData) {
        if (caseData.getRentDetails() != null) {
            caseData.setPaperScanDailyRate(moneyFormatter.formatFee(caseData.getRentDetails().getDailyCharge()));
        }
    }

    private void carryTenancyStartDateToWales(PCSCase caseData) {
        if (caseData.getLegislativeCountry() != LegislativeCountry.WALES
            || caseData.getTenancyLicenceDetails() == null) {
            return;
        }
        caseData.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder()
            .licenceStartDate(caseData.getTenancyLicenceDetails().getTenancyLicenceDate())
            .build());
    }

    private void applyField(PCSCase caseData, ExtractedField field) {
        if (!field.field().applyTo(caseData, field.text())) {
            log.warn("Scan field {} could not be applied to the review pages", field.field().getKey());
        }
    }

    private void resolveLegislativeCountry(PCSCase caseData) {
        if (caseData.getPropertyAddress() == null || StringUtils.isBlank(caseData.getPropertyAddress().getPostCode())) {
            return;
        }
        try {
            EligibilityResult result = eligibilityService.checkEligibility(
                caseData.getPropertyAddress().getPostCode(), null);
            caseData.setLegislativeCountry(result.getLegislativeCountry());
        } catch (RuntimeException e) {
            log.debug("Could not work out the legislative country from the scanned postcode", e);
        }
    }
}
