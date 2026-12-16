package uk.gov.hmcts.reform.pcs.ccd.view;

import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimFee;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;

import java.util.Optional;

/**
 * The fee for the main claim, from its latest claim fee payment once a fee is requested or Help with Fees covers it.
 */
@Component
public class ClaimFeeView {

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        Optional.ofNullable(pcsCaseEntity.getMainClaim())
            .flatMap(ClaimEntity::latestClaimFeePayment)
            .filter(payment -> payment.getServiceRequestReference() != null || payment.getHelpWithFees() != null)
            .map(payment -> ClaimFee.builder()
                .serviceRequestReference(payment.getServiceRequestReference())
                .feeAmount(payment.getAmount())
                .paymentStatus(payment.getPaymentStatus() != null ? payment.getPaymentStatus().name() : null)
                .helpWithFeesReference(payment.getHelpWithFees() != null
                                           ? payment.getHelpWithFees().getHwfReference() : null)
                .build())
            .ifPresent(claimFee -> pcsCase.privateLandlordClaim().setClaimFee(claimFee));
    }
}
