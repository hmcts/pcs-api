package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.RiskProfileService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.SuspendedOrderService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.WarrantDetailsMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.SelectedDefendantsMapper;

import java.util.List;
import java.util.UUID;

@Component
@AllArgsConstructor
public class WarrantStrategy implements EnforcementTypeStrategy {

    private final RiskProfileService riskProfileService;
    private final StatementOfTruthService statementOfTruthService;
    private final SelectedDefendantsMapper selectedDefendantsMapper;
    private final WarrantDetailsMapper warrantDetailsMapper;
    private final SuspendedOrderService suspendedOrderService;
    private final DocumentService documentService;

    @Override
    public void process(EnforcementApplicationEntity enforcementOrderEntity, EnforcementOrder enforcementOrder) {
        processWarrant(enforcementOrder, enforcementOrderEntity);
        processDocuments(enforcementOrder, enforcementOrderEntity);
        riskProfileService.processRisk(enforcementOrder, enforcementOrderEntity);
        statementOfTruthService.processStatementOfTruth(
                enforcementOrder.getRawWarrantDetails().getWarrantStatementOfTruth(), enforcementOrderEntity);
        processSelectedDefendants(enforcementOrderEntity);
    }

    private void processWarrant(EnforcementOrder enforcementOrder,
                                EnforcementApplicationEntity enforcementOrderEntity) {
        WarrantEntity warrantEntity = warrantDetailsMapper.toEntity(enforcementOrder,
                                                                    enforcementOrderEntity);
        warrantEntity.setIsSuspendedOrder(isSuspendedOrder(enforcementOrderEntity));
        enforcementOrderEntity.setWarrantDetails(warrantEntity);
    }

    /**
     * Records which journey, and so which statement of truth, the claimant was shown. Worked out again here rather
     * than taken from the submitted case data, so it matches the order the journey was decided from.
     */
    private VerticalYesNo isSuspendedOrder(EnforcementApplicationEntity enforcementOrderEntity) {
        UUID caseId = enforcementOrderEntity.getPcsCase().getId();
        return suspendedOrderService.isSuspendedOrder(caseId) ? VerticalYesNo.YES : VerticalYesNo.NO;
    }

    private void processSelectedDefendants(EnforcementApplicationEntity enforcementOrderEntity) {
        List<SelectedDefendantEntity> selectedDefendantsEntities =
            selectedDefendantsMapper.mapToEntities(enforcementOrderEntity);
        if (!CollectionUtils.isEmpty(selectedDefendantsEntities)) {
            enforcementOrderEntity.addSelectedDefendants(selectedDefendantsEntities);
        }
    }

    private void processDocuments(EnforcementOrder enforcementOrder,
                                  EnforcementApplicationEntity enforcementOrderEntity) {
        enforcementOrderEntity.addDocuments(documentService.createPaymentsStatementDocuments(
            enforcementOrder.getWarrantUploadedDocuments(), enforcementOrderEntity.getPcsCase()));
    }
}
