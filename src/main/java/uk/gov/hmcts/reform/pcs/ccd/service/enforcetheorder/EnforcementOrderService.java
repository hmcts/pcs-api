package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;

@Service
@AllArgsConstructor
public class EnforcementOrderService {

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final PcsCaseService pcsCaseService;
    private final DraftCaseDataService draftCaseDataService;
    private final EnforcementTypeStrategyFactory strategyFactory;
    private final SecurityContextService securityContextService;

    @Transactional
    public void createEnforcementOrder(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Set<EnforcementOrderEntity> enforcementOrders = pcsCaseEntity.getEnforcementOrders();
        if (!CollectionUtils.isEmpty(enforcementOrders)) {
            if (enforcementOrders.stream().anyMatch(order ->
                    order.getState() == AWAITING_SUBMISSION_TO_HMCTS)) {
                return;
            }

            EnforcementOrderEntity discardedOrder = enforcementOrders.stream()
                    .filter(order -> order.getState() == REQUESTED_FOR_DELETION)
                    .findFirst()
                    .orElse(null);
            if (discardedOrder != null) {
                discardedOrder.setState(AWAITING_SUBMISSION_TO_HMCTS);
                enforcementOrderRepository.save(discardedOrder);
                return;
            }
        }

        EnforcementOrderEntity enforcementOrderEntity = EnforcementOrderEntity.builder()
                .pcsCase(pcsCaseEntity)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.getEnforcementOrders().add(enforcementOrderEntity);
        enforcementOrderRepository.save(enforcementOrderEntity);
    }

    @Transactional(readOnly = true)
    public EnforcementOrder retrieveEnforcementOrder(long caseReference, SelectEnforcementType enforcementType) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Set<EnforcementOrderEntity> enforcementEntitySet = pcsCaseEntity.getEnforcementOrders();
        if (CollectionUtils.isEmpty(enforcementEntitySet)) {
            return null;
        }

        return enforcementEntitySet
                .stream()
                .filter(entity -> entity.getState() != DRAFT_DISCARDED
                                && entity.getState() != REQUESTED_FOR_DELETION)
                .map(EnforcementOrderEntity::getEnforcementOrder)
                .filter(order ->
                        order.getChooseEnforcementType().getValue().getCode().equals(enforcementType.name()))
                .findFirst()
                .orElse(null);
    }

    @Transactional
    public void requestDraftDeletion(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        if (pcsCaseEntity.getEnforcementOrders().stream().anyMatch(order ->
                order.getState() == AWAITING_SUBMISSION_TO_HMCTS || order.getState() == PENDING_CASE_ISSUED)) {
            EnforcementOrderEntity enfEntity = pcsCaseEntity.getEnforcementOrders().stream()
                    .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS
                            || order.getState() == PENDING_CASE_ISSUED)
                    .findFirst()
                    .orElseThrow(() -> new EnforcementApplicationNotFoundException(
                            "No enforcement order found for case reference " + pcsCaseEntity.getCaseReference()
                                    + " with state " + AWAITING_SUBMISSION_TO_HMCTS
                                    + " or " + PENDING_CASE_ISSUED));
            enfEntity.setState(REQUESTED_FOR_DELETION);
            enforcementOrderRepository.save(enfEntity);
        }
    }

    @Transactional
    public EnforcementOrderEntity submitEnforcementOrder(long caseReference, EnforcementOrder enforcementOrder) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        EnforcementOrderEntity enfEntity = findDraftEnforcementOrderEntity(pcsCaseEntity);
        enfEntity.setEnforcementOrder(enforcementOrder);
        enfEntity.setState(PENDING_CASE_ISSUED);
        strategyFactory.getStrategy(SelectEnforcementType.valueOf(
                        enforcementOrder.getChooseEnforcementType().getValueCode()))
                .process(enfEntity, enforcementOrder);

        recordLastSavedBy(enfEntity);

        draftCaseDataService.deleteUnsubmittedCaseData(caseReference, EventId.enforceTheOrder);

        return enforcementOrderRepository.save(enfEntity);
    }

    /**
     * Records who has just saved the case's draft enforcement application, so the draft reminder goes to them.
     * The time until the draft is deleted is counted from the draft itself (HDPI-9684), so it is not changed here,
     * and saving again as the same user writes nothing. Does nothing until the application has been created, when
     * the enforcement type is chosen.
     *
     * <p>Runs in its own transaction, so a failure here cannot roll back work done by whatever called it.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDraftSaved(long caseReference) {
        enforcementOrderRepository
            .findFirstByPcsCaseCaseReferenceAndState(caseReference, AWAITING_SUBMISSION_TO_HMCTS)
            .ifPresent(enfEntity -> {
                recordLastSavedBy(enfEntity);
                enforcementOrderRepository.save(enfEntity);
            });
    }

    private void recordLastSavedBy(EnforcementOrderEntity enfEntity) {
        UserInfo user = securityContextService.getCurrentUserDetails();
        if (user == null) {
            return;
        }
        enfEntity.setLastSavedByUserId(securityContextService.toUserId(user.getUid()));
        enfEntity.setLastSavedByEmail(user.getSub());
        enfEntity.setLastSavedByFirstName(user.getGivenName());
        enfEntity.setLastSavedByLastName(user.getFamilyName());
    }

    private EnforcementOrderEntity findDraftEnforcementOrderEntity(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getEnforcementOrders().stream()
                .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS)
                .findFirst()
                .orElseThrow(() -> new EnforcementApplicationNotFoundException(
                        "No enforcement order found for case reference " + pcsCaseEntity.getCaseReference()
                                + " with state " + AWAITING_SUBMISSION_TO_HMCTS));
    }
}