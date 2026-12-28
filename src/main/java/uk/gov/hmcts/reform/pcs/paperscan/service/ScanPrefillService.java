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
        scan.fields().stream()
            .filter(field -> field.outcome().hasUsableValue())
            .forEach(field -> applyField(caseData, field));

        resolveLegislativeCountry(caseData);
        carryTenancyStartDateToWales(caseData);
        DailyRentDetails.calculate(caseData.getRentDetails(), moneyFormatter);
    }

    private void carryTenancyStartDateToWales(PCSCase caseData) {
        if (caseData.getLegislativeCountry() != LegislativeCountry.WALES
            || caseData.getTenancyLicenceDetails() == null) {
            return;
        }
        OccupationLicenceDetailsWales wales = caseData.getOccupationLicenceDetailsWales() != null
            ? caseData.getOccupationLicenceDetailsWales() : new OccupationLicenceDetailsWales();
        wales.setLicenceStartDate(caseData.getTenancyLicenceDetails().getTenancyLicenceDate());
        caseData.setOccupationLicenceDetailsWales(wales);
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
            LegislativeCountry country = result.getLegislativeCountry();
            if (country == LegislativeCountry.ENGLAND || country == LegislativeCountry.WALES) {
                caseData.setLegislativeCountry(country);
            }
        } catch (RuntimeException e) {
            log.debug("Could not work out the legislative country from the scanned postcode", e);
        }
    }
}
