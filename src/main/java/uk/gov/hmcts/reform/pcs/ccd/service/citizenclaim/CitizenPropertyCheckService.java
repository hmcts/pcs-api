package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityStatus;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Checks a property postcode for the citizen journey, both before the case is created and when it is.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CitizenPropertyCheckService {

    public static final String PROPERTY_NOT_IN_ENGLAND_OR_WALES = "PROPERTY_NOT_IN_ENGLAND_OR_WALES";
    public static final String LEGISLATIVE_COUNTRY_REQUIRED = "LEGISLATIVE_COUNTRY_REQUIRED";
    public static final String POSTCODE_NOT_ASSIGNED_TO_COURT = "POSTCODE_NOT_ASSIGNED_TO_COURT";

    private static final int INWARD_CODE_LENGTH = 3;

    private static final Set<LegislativeCountry> CLAIMABLE_COUNTRIES =
        Set.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES);

    private final EligibilityService eligibilityService;

    /**
     * Checks the property is in England or Wales, from the country its postcode's court mapping gives. Whether
     * that court takes claims through the service yet is not checked: citizen claims are not limited to it.
     *
     * @param chosenCountry the country the claimant chose for a cross-border postcode, if they were asked
     */
    public CitizenPropertyCheck checkPostcode(String postcode, LegislativeCountry chosenCountry) {
        EligibilityResult result = eligibilityService.checkEligibility(postcode, null);

        if (result.getStatus() == EligibilityStatus.LEGISLATIVE_COUNTRY_REQUIRED) {
            List<LegislativeCountry> countries = Optional.ofNullable(result.getLegislativeCountries())
                .orElse(List.of());
            if (countries.stream().noneMatch(CLAIMABLE_COUNTRIES::contains)) {
                return CitizenPropertyCheck.refused(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
            }
            if (chosenCountry == null) {
                return CitizenPropertyCheck.countryRequired(LEGISLATIVE_COUNTRY_REQUIRED, countries);
            }
            if (!CLAIMABLE_COUNTRIES.contains(chosenCountry) || !countries.contains(chosenCountry)) {
                return CitizenPropertyCheck.refused(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
            }
            result = eligibilityService.checkEligibility(postcode, chosenCountry);
        }

        return switch (result.getStatus()) {
            case ELIGIBLE, NOT_ELIGIBLE -> CLAIMABLE_COUNTRIES.contains(result.getLegislativeCountry())
                ? CitizenPropertyCheck.accepted(result.getLegislativeCountry())
                : CitizenPropertyCheck.refused(PROPERTY_NOT_IN_ENGLAND_OR_WALES);
            // Without a court mapping there is no court to issue at, and no country to say the property is in
            case NO_MATCH_FOUND, MULTIPLE_MATCHES_FOUND -> {
                logPostcodeWithoutCourt(postcode, result.getStatus());
                yield CitizenPropertyCheck.refused(POSTCODE_NOT_ASSIGNED_TO_COURT);
            }
            case LEGISLATIVE_COUNTRY_REQUIRED -> CitizenPropertyCheck.refused(LEGISLATIVE_COUNTRY_REQUIRED);
        };
    }

    private static void logPostcodeWithoutCourt(String postcode, EligibilityStatus status) {
        log.warn("Citizen property check found no court for postcode area {}: {}", outwardCode(postcode), status);
    }

    static String outwardCode(String postcode) {
        String trimmed = StringUtils.deleteWhitespace(postcode);
        if (trimmed.length() <= INWARD_CODE_LENGTH) {
            return trimmed.toUpperCase(Locale.UK);
        }
        return trimmed.substring(0, trimmed.length() - INWARD_CODE_LENGTH).toUpperCase(Locale.UK);
    }
}
