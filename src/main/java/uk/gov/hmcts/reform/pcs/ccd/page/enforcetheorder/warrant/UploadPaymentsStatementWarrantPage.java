package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.warrant;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.TypedPropertyGetter;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocument;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.ShowConditionsEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder.UploadPaymentsStatementPage;

import java.util.List;

@Component
@AllArgsConstructor
public class UploadPaymentsStatementWarrantPage extends UploadPaymentsStatementPage {

    @Override
    public String getShowCondition() {
        return ShowConditions.and(
            ShowConditionsEnforcementType.WARRANT_FLOW,
            ShowConditionsEnforcementType.SUSPENDED_ORDER,
            ShowConditionsEnforcementType.WARRANT_MISSED_PAYMENTS
        );
    }

    @Override
    public TypedPropertyGetter<EnforcementOrder, List<ListValue<PaymentsStatementDocument>>>
        getUploadedDocumentsFieldName() {
        return EnforcementOrder::getWarrantUploadedDocuments;
    }
}
