package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimFee;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;

class ClaimFeeViewTest {

    private final ClaimFeeView underTest = new ClaimFeeView();

    @Test
    void shouldShowTheLatestClaimFeePaymentOfTheMainClaim() {
        PcsCaseEntity pcsCase = caseWith(
            payment(1, "2026-1111111111111", new BigDecimal("404.00"), PaymentStatus.NOT_PAID),
            payment(2, "2026-2222222222222", new BigDecimal("404.00"), PaymentStatus.PAID));

        PCSCase viewed = view(pcsCase);

        assertThat(viewed.privateLandlordClaim().getClaimFee()).isEqualTo(ClaimFee.builder()
                                                       .serviceRequestReference("2026-2222222222222")
                                                       .feeAmount(new BigDecimal("404.00"))
                                                       .paymentStatus("PAID")
                                                       .build());
    }

    @Test
    void shouldShowTheHelpWithFeesReferenceThatCoversTheFee() {
        FeePaymentEntity helpWithFees = payment(1, null, null, null);
        HelpWithFeesEntity reference = new HelpWithFeesEntity();
        reference.setHwfReference("HWF-A1B-23C");
        helpWithFees.setHelpWithFees(reference);

        assertThat(view(caseWith(helpWithFees)).privateLandlordClaim().getClaimFee())
            .isEqualTo(ClaimFee.builder().helpWithFeesReference("HWF-A1B-23C").build());
    }

    @Test
    void shouldShowNoClaimFeeWithoutAClaimFeePaymentWithAServiceRequestOrHelpWithFees() {
        assertThat(view(caseWith()).privateLandlordClaim().getClaimFee()).isNull();
        assertThat(view(caseWith(payment(1, null, BigDecimal.TEN,
                null))).privateLandlordClaim().getClaimFee()).isNull();
        assertThat(view(new PcsCaseEntity()).privateLandlordClaim().getClaimFee()).isNull();
    }

    private PCSCase view(PcsCaseEntity pcsCase) {
        PCSCase viewed = PCSCase.builder().build();
        underTest.setCaseFields(viewed, pcsCase);
        return viewed;
    }

    private static PcsCaseEntity caseWith(FeePaymentEntity... payments) {
        ClaimEntity claim = new ClaimEntity();
        claim.setFeePayments(new ArrayList<>(List.of(payments)));
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.addClaim(claim);
        return pcsCase;
    }

    private static FeePaymentEntity payment(int id, String serviceRequestReference, BigDecimal amount,
                                            PaymentStatus status) {
        return FeePaymentEntity.builder()
            .id(id)
            .serviceRequestReference(serviceRequestReference)
            .amount(amount)
            .paymentStatus(status)
            .paymentCallbackHandlerType(CLAIM)
            .build();
    }
}
