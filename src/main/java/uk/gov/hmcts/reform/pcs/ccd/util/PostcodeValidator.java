package uk.gov.hmcts.reform.pcs.ccd.util;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.AddressRules;

/**
 * Utility class for validating postcodes.
 * - Postcode shall be alphanumeric only
 * - 1st character should always be an alphabet
 * - Minimum character length shall be 5
 * - Maximum character length shall be 7
 * - Spaces shall not be counted as a character
 * - Not case sensitive
 */
@Component
public class PostcodeValidator {

    /**
     * Validates a postcode string.
     * @param postcode the postcode to validate
     * @return true if valid, false otherwise
     */
    public boolean isValidPostcode(String postcode) {
        return AddressRules.isValidPostcode(postcode);
    }

}
