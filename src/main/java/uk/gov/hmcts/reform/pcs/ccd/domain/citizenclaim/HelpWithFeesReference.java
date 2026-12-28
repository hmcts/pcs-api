package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import org.apache.commons.lang3.StringUtils;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The shape of a Help with Fees reference, kept off {@link CitizenClaimHelpWithFees} because the CCD definition is
 * generated from that class's fields.
 */
public final class HelpWithFeesReference {

    // For example HWF-A1B-23C; the hyphens are optional
    public static final Pattern HWF_REFERENCE =
        Pattern.compile("^HWF-?[A-Z0-9]{3}-?[A-Z0-9]{3}$", Pattern.CASE_INSENSITIVE);

    private HelpWithFeesReference() {
    }

    /**
     * The reference as HWF-XXX-XXX, uppercase, whatever spacing, case and hyphens the claimant typed. A reference
     * not in that shape, which the validator refuses, is kept trimmed.
     */
    public static String canonicalReference(String reference) {
        String compact = StringUtils.remove(StringUtils.deleteWhitespace(reference), '-').toUpperCase(Locale.ROOT);
        if (compact.length() != 9 || !compact.startsWith("HWF")) {
            return reference.trim();
        }
        return "HWF-" + compact.substring(3, 6) + "-" + compact.substring(6);
    }
}
