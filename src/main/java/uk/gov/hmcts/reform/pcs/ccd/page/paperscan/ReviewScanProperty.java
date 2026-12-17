package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.AddressValidator;
import uk.gov.hmcts.reform.pcs.ccd.util.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ReviewScanProperty implements CcdPageConfiguration {

    static final String PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES = "The property must be located in England or Wales";
    static final String NO_COURT_FOR_POSTCODE =
        "Based on the postcode, we cannot determine which court the claim should be assigned to,"
            + " so it cannot be made through this service";
    private static final Set<LegislativeCountry> SUPPORTED_COUNTRIES =
        EnumSet.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

    private final AddressValidator addressValidator;
    private final EligibilityService eligibilityService;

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
        List<String> validationErrors = validate(caseData);
        if (!validationErrors.isEmpty()) {
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .errorMessageOverride(StringUtils.joinIfNotEmpty("\n", validationErrors))
                .build();
        }

        caseData.setClaimantType(ClaimantTypeOptions.forCountry(caseData.getLegislativeCountry(),
                                                                caseData.getClaimantType()));
        carryTenancyStartDate(caseData);
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .data(caseData)
            .build();
    }

    // The address is validated as on the online property page. Only England and Wales are handled, as there. A border
    // postcode is where the online flow asks which country the property is in, so the country chosen must be one of
    // those the postcode covers; any other postcode must be in the country chosen.
    private List<String> validate(PCSCase caseData) {
        AddressUK propertyAddress = caseData.getPropertyAddress();
        List<String> errors = new ArrayList<>(addressValidator.validateAddressFields(propertyAddress));
        if (!errors.isEmpty() || propertyAddress == null || caseData.getLegislativeCountry() == null) {
            return errors;
        }

        LegislativeCountry chosen = caseData.getLegislativeCountry();
        if (!SUPPORTED_COUNTRIES.contains(chosen)) {
            errors.add(PROPERTY_MUST_BE_IN_ENGLAND_OR_WALES);
            return errors;
        }

        EligibilityResult eligibility = eligibilityService.checkEligibility(propertyAddress.getPostCode(), null);
        if (hasNoCourt(eligibility)) {
            errors.add(NO_COURT_FOR_POSTCODE);
            return errors;
        }

        List<LegislativeCountry> borderCountries = eligibility.getLegislativeCountries();
        if (eligibility.getStatus() == EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED) {
            if (borderCountries != null && !borderCountries.contains(chosen)) {
                errors.add("The postcode is on the border of %s. Choose one of those countries."
                               .formatted(borderCountries.stream().map(LegislativeCountry::getLabel)
                                              .collect(Collectors.joining(" and "))));
            } else if (hasNoCourt(eligibilityService.checkEligibility(propertyAddress.getPostCode(), chosen))) {
                errors.add(NO_COURT_FOR_POSTCODE);
            }
        } else if (eligibility.getLegislativeCountry() != null && eligibility.getLegislativeCountry() != chosen) {
            errors.add("This postcode is in %s".formatted(eligibility.getLegislativeCountry().getLabel()));
        }
        return errors;
    }

    private static boolean hasNoCourt(EligibilityResult eligibility) {
        return eligibility.getStatus() == EligibilityStatus.NO_MATCH_FOUND
            || eligibility.getStatus() == EligibilityStatus.MULTIPLE_MATCHES_FOUND;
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
