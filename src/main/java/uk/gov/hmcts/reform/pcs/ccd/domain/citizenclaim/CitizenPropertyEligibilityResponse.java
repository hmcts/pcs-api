package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonInclude;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;

/**
 * The property's eligibility, the country it is in when it is eligible, and the countries a cross-border
 * postcode covers when one must be chosen.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CitizenPropertyEligibilityResponse(CitizenPropertyEligibility status,
                                                 LegislativeCountry legislativeCountry,
                                                 List<String> legislativeCountries) {
}
