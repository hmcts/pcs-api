package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The claimant's answers about paying the claim fee with Help with Fees, named as the general application's are.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimHelpWithFees {

    public static final int HWF_REFERENCE_MAX = 60;

    // For example HWF-A1B-23C; the hyphens are optional
    public static final Pattern HWF_REFERENCE =
        Pattern.compile("^HWF-?[A-Z0-9]{3}-?[A-Z0-9]{3}$", Pattern.CASE_INSENSITIVE);

    private VerticalYesNo needHwf;

    private VerticalYesNo appliedForHwf;

    private String hwfReference;

    /**
     * Whether the claimant needs help with the fee, has applied for it and has given the reference, so no
     * payment is taken when the claim is submitted.
     */
    @JsonIgnore
    public boolean isReferenceProvided() {
        return needHwf == VerticalYesNo.YES
            && appliedForHwf == VerticalYesNo.YES
            && hwfReference != null
            && !hwfReference.isBlank();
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
