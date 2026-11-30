package uk.gov.hmcts.reform.pcs.feesandpay.service;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;

class ClaimIssueFeeRequestTest {

    @Test
    void shouldBuildTheClaimIssueFeeRequestForTheClaimant() {
        FeeDetails feeDetails = FeeDetails.builder().feeAmount(new BigDecimal("404.00")).build();
        UUID partyId = UUID.randomUUID();

        FeesAndPayTaskData taskData =
            ClaimIssueFeeRequest.taskData(feeDetails, 1234567890123456L, partyId, "Jane Landlord");

        assertThat(taskData.getFeeDetails()).isSameAs(feeDetails);
        assertThat(taskData.getCaseReference()).isEqualTo(1234567890123456L);
        assertThat(taskData.getCcdCaseNumber()).isEqualTo("1234567890123456");
        assertThat(taskData.getResponsiblePartyId()).isEqualTo(partyId);
        assertThat(taskData.getResponsiblePartyName()).isEqualTo("Jane Landlord");
        assertThat(taskData.getPaymentCallbackHandlerType()).isEqualTo(CLAIM);
        assertThat(taskData.getVolume()).isEqualTo(1);
        assertThat(taskData.getRelatedEntityId()).isNull();
    }
}
