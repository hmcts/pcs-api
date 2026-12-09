package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.BREATHING_SPACE;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.CASE_PROGRESSION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;

@Service
@AllArgsConstructor
public class EnforcementOrderService {

    /**
     * States of an application that has been submitted and not withdrawn. BREATHING_SPACE is included pending
     * confirmation from the team.
     */
    private static final Set<EnforcementState> SUBMITTED_STATES =
            EnumSet.of(PENDING_CASE_ISSUED, CASE_PROGRESSION, BREATHING_SPACE);

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final PcsCaseService pcsCaseService;
    private final DraftCaseDataService draftCaseDataService;
    private final EnforcementTypeStrategyFactory strategyFactory;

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
                    .filter(order -> order.getState() == DRAFT_DISCARDED
                                    && order.getState() != REQUESTED_FOR_DELETION)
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
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.getEnforcementOrders().add(enforcementOrderEntity);
        enforcementOrderRepository.save(enforcementOrderEntity);
    }

    /**
     * Whether the case has a submitted warrant, which makes a Warrant of Restitution available.
     */
    public boolean hasWarrant(long caseReference) {
        UUID pcsCaseId = pcsCaseService.loadCase(caseReference).getId();
        return enforcementOrderRepository.existsWarrantForCase(pcsCaseId, SUBMITTED_STATES);
    }

    /**
     * The case's most recently submitted warrant, with its warrant and risk profile details loaded.
     */
    @Transactional(readOnly = true)
    public Optional<EnforcementOrderEntity> findLatestWarrant(long caseReference) {
        UUID pcsCaseId = pcsCaseService.loadCase(caseReference).getId();
        return enforcementOrderRepository.findWarrantsForCaseNewestFirst(pcsCaseId, SUBMITTED_STATES)
                .stream()
                .findFirst();
    }

    @Transactional
    public EnforcementOrderEntity submitEnforcementOrder(long caseReference, EnforcementOrder enforcementOrder) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        EnforcementOrderEntity enfEntity = findDraftEnforcementOrderEntity(pcsCaseEntity);
        SelectEnforcementType type =
                SelectEnforcementType.valueOf(enforcementOrder.getChooseEnforcementType().getValueCode());
        enfEntity.setType(type);
        enfEntity.setState(PENDING_CASE_ISSUED);
        strategyFactory.getStrategy(type).process(enfEntity, enforcementOrder);

        draftCaseDataService.deleteUnsubmittedCaseData(caseReference, EventId.enforceTheOrder);

        return enforcementOrderRepository.save(enfEntity);
    }

    @Transactional
    public void markEnforcementApplicationAsDraftDiscarded(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        EnforcementOrderEntity enfEntity = findDraftEnforcementOrderEntity(pcsCaseEntity);
        enfEntity.setState(DRAFT_DISCARDED);
        enforcementOrderRepository.save(enfEntity);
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