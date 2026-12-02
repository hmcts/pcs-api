package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimEligibility;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimWhoIsClaiming;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks for a citizen claim. Errors are stable codes the frontend routes on.
 */
@Component
public class CitizenPossessionClaimValidator {

    public static final String CLAIMANT_TYPE_NOT_ELIGIBLE = "CLAIMANT_TYPE_NOT_ELIGIBLE";
    public static final String CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE = "CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE";
    public static final String WHO_IS_CLAIMING_NOT_ELIGIBLE = "WHO_IS_CLAIMING_NOT_ELIGIBLE";

    private static final int ADDRESS_LINE_MAX = 100;
    private static final int POSTCODE_MAX = 14;

    public List<String> validateEligibility(CitizenClaimEligibility eligibility) {
        List<String> errors = new ArrayList<>();
        if (eligibility == null || eligibility.getClaimantType() != ClaimantType.PRIVATE_LANDLORD) {
            errors.add(CLAIMANT_TYPE_NOT_ELIGIBLE);
        }
        if (eligibility != null && eligibility.getIsTrespass() == VerticalYesNo.YES) {
            errors.add(CLAIM_AGAINST_TRESPASSERS_NOT_ELIGIBLE);
        }
        if (eligibility != null && eligibility.getWhoIsClaiming() != null
            && eligibility.getWhoIsClaiming() != CitizenClaimWhoIsClaiming.MYSELF) {
            errors.add(WHO_IS_CLAIMING_NOT_ELIGIBLE);
        }
        return errors;
    }

    private static void maxLength(List<String> errors, String path, String value, int max) {
        if (value != null && value.length() > max) {
            errors.add("TOO_LONG:" + path);
        }
    }

    /**
     * Address fields longer than the address table's columns, as TOO_LONG errors.
     */
    public static List<String> validateAddressLengths(String path, AddressUK address) {
        List<String> errors = new ArrayList<>();
        if (address == null) {
            return errors;
        }
        maxLength(errors, path + ".AddressLine1", address.getAddressLine1(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".AddressLine2", address.getAddressLine2(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".AddressLine3", address.getAddressLine3(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".PostTown", address.getPostTown(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".County", address.getCounty(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".Country", address.getCountry(), ADDRESS_LINE_MAX);
        maxLength(errors, path + ".PostCode", address.getPostCode(), POSTCODE_MAX);
        return errors;
    }

    /**
     * REQUIRED errors for a missing address, or for its first line or postcode.
     */
    public static List<String> requireAddress(String path, AddressUK address) {
        List<String> errors = new ArrayList<>();
        if (address == null) {
            errors.add(required(path));
            return errors;
        }
        if (StringUtils.isBlank(address.getAddressLine1())) {
            errors.add(required(path + ".AddressLine1"));
        }
        if (StringUtils.isBlank(address.getPostCode())) {
            errors.add(required(path + ".PostCode"));
        }
        return errors;
    }

    private static String required(String path) {
        return "REQUIRED:" + path;
    }

}
