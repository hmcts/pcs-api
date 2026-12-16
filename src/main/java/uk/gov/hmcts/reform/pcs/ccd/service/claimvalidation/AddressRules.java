package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation.FieldChecks.maxLength;

/**
 * The rules for an address in a claim. Fields are named as AddressUK's JSON properties; a missing address is a
 * problem with a {@code null} field.
 */
public final class AddressRules {

    public static final String ADDRESS_LINE_1 = "AddressLine1";
    public static final String POST_TOWN = "PostTown";
    public static final String POST_CODE = "PostCode";

    // 5 to 7 characters without spaces, a letter first and the rest letters or digits, in any case
    private static final Pattern POSTCODE = Pattern.compile("^[A-Za-z][A-Za-z0-9]{4,6}$");

    private AddressRules() {
    }

    /**
     * A town and a postcode, and, when asked for, the first line and a postcode in the postcode format.
     */
    public static List<FieldProblem> requiredParts(AddressUK address, boolean requireFirstLine,
                                                   boolean checkPostcodeFormat) {
        List<FieldProblem> problems = new ArrayList<>();
        if (address == null) {
            problems.add(FieldProblem.required(null));
            return problems;
        }
        if (requireFirstLine && StringUtils.isBlank(address.getAddressLine1())) {
            problems.add(FieldProblem.required(ADDRESS_LINE_1));
        }
        if (StringUtils.isBlank(address.getPostTown())) {
            problems.add(FieldProblem.required(POST_TOWN));
        }
        if (StringUtils.isBlank(address.getPostCode())) {
            problems.add(FieldProblem.required(POST_CODE));
        } else if (checkPostcodeFormat && !isValidPostcode(address.getPostCode())) {
            problems.add(FieldProblem.invalidFormat(POST_CODE));
        }
        return problems;
    }

    /**
     * Address fields longer than the address table's columns.
     */
    public static List<FieldProblem> lengths(AddressUK address) {
        List<FieldProblem> problems = new ArrayList<>();
        if (address == null) {
            return problems;
        }
        maxLength(problems, ADDRESS_LINE_1, address.getAddressLine1(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, "AddressLine2", address.getAddressLine2(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, "AddressLine3", address.getAddressLine3(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, POST_TOWN, address.getPostTown(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, "County", address.getCounty(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, "Country", address.getCountry(), ClaimFieldLimits.ADDRESS_LINE);
        maxLength(problems, POST_CODE, address.getPostCode(), ClaimFieldLimits.POSTCODE);
        return problems;
    }

    public static boolean isValidPostcode(String postcode) {
        return StringUtils.isNotBlank(postcode) && POSTCODE.matcher(postcode.replaceAll("\\s", "")).matches();
    }
}
