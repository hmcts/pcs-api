package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.SuspendedOrderService;

import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.enforceTheOrder;

@Component
@RequiredArgsConstructor
public class EnforcementOrderView {

    private final DraftCaseDataService draftCaseDataService;
    private final SuspendedOrderService suspendedOrderService;

    public void setCaseFields(PCSCase pcsCase, long caseReference, UUID caseId, State state) {
        if (State.CASE_ISSUED == state) {
            setHasEnforcementDraftData(caseReference, pcsCase);
            setIsSuspendedOrder(caseId, pcsCase);
        }
    }

    private void setHasEnforcementDraftData(long caseReference, PCSCase pcsCase) {
        boolean hasUnsubmittedCaseData = draftCaseDataService
            .hasUnsubmittedCaseData(caseReference, enforceTheOrder);
        if (hasUnsubmittedCaseData) {
            Optional<PCSCase> unsubmittedCaseData = draftCaseDataService
                .getUnsubmittedCaseData(caseReference, enforceTheOrder);
            unsubmittedCaseData.ifPresent(inflated ->
                                              pcsCase.setEnforcementOrder(inflated.getEnforcementOrder()));
            pcsCase.setHasUnsubmittedEnforcementData(YesOrNo.YES);
        } else {
            pcsCase.setHasUnsubmittedEnforcementData(YesOrNo.NO);
        }
    }

    /**
     * Worked out each time the case is read, so a draft resumed after a later order is issued follows that order.
     */
    private void setIsSuspendedOrder(UUID caseId, PCSCase pcsCase) {
        if (pcsCase.getEnforcementOrder() == null) {
            pcsCase.setEnforcementOrder(new EnforcementOrder());
        }
        pcsCase.getEnforcementOrder()
            .setEnforcementIsSuspendedOrder(YesOrNo.from(suspendedOrderService.isSuspendedOrder(caseId)));
    }
}
