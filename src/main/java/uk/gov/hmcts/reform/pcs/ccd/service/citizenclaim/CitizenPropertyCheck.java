package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;

/**
 * The outcome of checking a property for the citizen journey: the country it is in, or why it cannot be claimed for.
 * A cross-border postcode that needs a country chosen also carries the countries it covers.
 */
public record CitizenPropertyCheck(String refusal, LegislativeCountry legislativeCountry,
                                   List<LegislativeCountry> postcodeCountries) {

    public static CitizenPropertyCheck refused(String refusal) {
        return new CitizenPropertyCheck(refusal, null, null);
    }

    public static CitizenPropertyCheck countryRequired(String refusal, List<LegislativeCountry> postcodeCountries) {
        return new CitizenPropertyCheck(refusal, null, postcodeCountries);
    }

    public static CitizenPropertyCheck accepted(LegislativeCountry legislativeCountry) {
        return new CitizenPropertyCheck(null, legislativeCountry, null);
    }

    public boolean isRefused() {
        return refusal != null;
    }

}
