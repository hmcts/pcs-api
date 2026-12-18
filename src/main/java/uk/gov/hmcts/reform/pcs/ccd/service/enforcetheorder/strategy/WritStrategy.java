package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.WritDetailsMapper;

@Component
@AllArgsConstructor
public class WritStrategy implements EnforcementTypeStrategy {

    private final WritDetailsMapper writDetailsMapper;
    private final StatementOfTruthService statementOfTruthService;
    private final DocumentService documentService;

    @Override
    public void process(EnforcementApplicationEntity enforcementOrderEntity, EnforcementOrder enforcementOrder) {
        processWrit(enforcementOrder, enforcementOrderEntity);
        processDocuments(enforcementOrder, enforcementOrderEntity);
        statementOfTruthService.processStatementOfTruth(enforcementOrder.getRawWritDetails().getWritStatementOfTruth(),
                enforcementOrderEntity);
    }

    private void processWrit(EnforcementOrder enforcementOrder, EnforcementApplicationEntity enforcementOrderEntity) {
        WritEntity writEntity = writDetailsMapper.toEntity(enforcementOrder, enforcementOrderEntity);
        enforcementOrderEntity.setWritDetails(writEntity);
    }

    private void processDocuments(EnforcementOrder enforcementOrder,
                                  EnforcementApplicationEntity enforcementOrderEntity) {
        enforcementOrderEntity.addDocuments(documentService.createPaymentsStatementDocuments(
            enforcementOrder.getWritUploadedDocuments(), enforcementOrderEntity.getPcsCase()));
    }
}
