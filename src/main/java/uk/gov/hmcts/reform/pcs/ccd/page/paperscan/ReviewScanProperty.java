package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;

public class ReviewScanProperty implements CcdPageConfiguration {

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder
            .page("reviewScanProperty", this::midEvent)
            .pageLabel("Check the property address")
            .label("reviewScanProperty-lineSeparator", "---")
            .readonly(PCSCase::getPaperScanDocument)
            .complex(PCSCase::getPropertyAddress)
                .mandatory(AddressUK::getAddressLine1)
                .optional(AddressUK::getAddressLine2)
                .optional(AddressUK::getAddressLine3)
                .mandatory(AddressUK::getPostTown)
                .optional(AddressUK::getCounty)
                .optional(AddressUK::getCountry)
                .mandatoryWithLabel(AddressUK::getPostCode, "Postcode")
            .done()
            .mandatoryWithLabel(PCSCase::getLegislativeCountry, "Which country is the property in?");
    }

    AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        PCSCase caseData = details.getData();
        caseData.setClaimantType(ClaimantTypeOptions.forCountry(caseData.getLegislativeCountry(),
                                                                caseData.getClaimantType()));
        carryTenancyStartDate(caseData);
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    // The scan fills the start date for the country read from its postcode; a caseworker who corrects the country
    // should find the date on the pages for the new one.
    private static void carryTenancyStartDate(PCSCase caseData) {
        LocalDate walesStart = caseData.getOccupationLicenceDetailsWales() == null
            ? null : caseData.getOccupationLicenceDetailsWales().getLicenceStartDate();
        LocalDate tenancyStart = caseData.getTenancyLicenceDetails() == null
            ? null : caseData.getTenancyLicenceDetails().getTenancyLicenceDate();

        if (caseData.getLegislativeCountry() == LegislativeCountry.WALES) {
            if (walesStart == null && tenancyStart != null) {
                if (caseData.getOccupationLicenceDetailsWales() == null) {
                    caseData.setOccupationLicenceDetailsWales(OccupationLicenceDetailsWales.builder().build());
                }
                caseData.getOccupationLicenceDetailsWales().setLicenceStartDate(tenancyStart);
            }
        } else if (tenancyStart == null && walesStart != null) {
            if (caseData.getTenancyLicenceDetails() == null) {
                caseData.setTenancyLicenceDetails(TenancyLicenceDetails.builder().build());
            }
            caseData.getTenancyLicenceDetails().setTenancyLicenceDate(walesStart);
        }
    }
}
