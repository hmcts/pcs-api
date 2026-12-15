package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;

import java.math.BigDecimal;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MoneyGBP;

/**
 * Read only: the claim fee and how it is being paid, set by pcs-api once the claim is submitted.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimSubmission {

    private String serviceRequestReference;

    @CCD(typeOverride = MoneyGBP)
    @JacksonMoneyGBP
    private BigDecimal feeAmount;

    private String paymentStatus;

    // Read only: set when the claim fee is covered by Help with Fees, in which case no fee is requested
    private String helpWithFeesReference;

}
