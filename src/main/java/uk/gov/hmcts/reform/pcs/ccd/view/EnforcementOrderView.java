package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementApplicationService;

@Component
@RequiredArgsConstructor
public class EnforcementOrderView {

    private final EnforcementApplicationService enforcementOrderService;

    public void setCaseFields(PCSCase pcsCase, long caseReference, State state) {
        setHasEnforcementDraftData(caseReference, state, pcsCase);
    }

    private void setHasEnforcementDraftData(long caseReference, State state, PCSCase pcsCase) {
        if (State.CASE_ISSUED == state) {
            if (enforcementOrderService.hasDraftEnforcementOrder(caseReference)) {
                PCSCase draftCaseData = enforcementOrderService.findDraftCaseData(caseReference);
                if (draftCaseData != null) {
                    pcsCase.setEnforcementOrder(draftCaseData.getEnforcementOrder());
                    pcsCase.setHasUnsubmittedEnforcementData(YesOrNo.YES);
                    return;
                }
            }
            pcsCase.setHasUnsubmittedEnforcementData(YesOrNo.NO);
        }
    }
}
