package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;

import java.math.BigDecimal;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MoneyGBP;

/**
 * Read only: the fee for the main claim and how it is being paid, from its latest claim fee payment.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimFee {

    @CCD(label = "Service request reference")
    private String serviceRequestReference;

    @CCD(label = "Fee amount", typeOverride = MoneyGBP)
    @JacksonMoneyGBP
    private BigDecimal feeAmount;

    @CCD(label = "Payment status")
    private String paymentStatus;

    // Set when the fee is covered by Help with Fees, in which case no fee is requested
    @CCD(label = "Help with Fees reference")
    private String helpWithFeesReference;
}
