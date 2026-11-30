package uk.gov.hmcts.reform.pcs.feesandpay.service;

import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;

import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;

/**
 * Builds the fee request for the claim-issue fee, shared by the legal representative claim, which schedules it
 * as a task, and the citizen claim, which sends it to Payments directly.
 */
public final class ClaimIssueFeeRequest {

    private ClaimIssueFeeRequest() {
    }

    public static FeesAndPayTaskData taskData(FeeDetails feeDetails,
                                              long caseReference,
                                              UUID claimantPartyId,
                                              String claimantName) {
        return FeesAndPayTaskData.builder()
            .feeDetails(feeDetails)
            .ccdCaseNumber(String.valueOf(caseReference))
            .caseReference(caseReference)
            .responsiblePartyId(claimantPartyId)
            .responsiblePartyName(claimantName)
            .paymentCallbackHandlerType(CLAIM)
            .build();
    }
}
