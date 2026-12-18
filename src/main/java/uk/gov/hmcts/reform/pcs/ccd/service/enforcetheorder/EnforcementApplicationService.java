package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.model.EnforcementOrderNumberResult;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WarrantRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.WritRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.config.EnforcementOrderNumberingConfiguration;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;

@Service
@Slf4j
@AllArgsConstructor
public class EnforcementApplicationService {

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final PcsCaseService pcsCaseService;
    private final DraftCaseDataService draftCaseDataService;
    private final EnforcementTypeStrategyFactory strategyFactory;
    private final EnforcementOrderNumberingConfiguration enforcementOrderNumberingConfiguration;
    private final WarrantRepository warrantRepository;
    private final WritRepository writRepository;

    @Transactional
    public void createEnforcementApplication(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Set<EnforcementApplicationEntity> enforcementApplications = pcsCaseEntity.getEnforcementApplications();
        if (!CollectionUtils.isEmpty(enforcementApplications)) {
            if (enforcementApplications.stream().anyMatch(order ->
                    order.getState() == AWAITING_SUBMISSION_TO_HMCTS)) {
                return;
            }

            EnforcementApplicationEntity discardedApplication = enforcementApplications.stream()
                    .filter(order -> order.getState() == DRAFT_DISCARDED
                                    && order.getState() != REQUESTED_FOR_DELETION)
                    .findFirst()
                    .orElse(null);
            if (discardedApplication != null) {
                discardedApplication.setState(AWAITING_SUBMISSION_TO_HMCTS);
                enforcementOrderRepository.save(discardedApplication);
                return;
            }
        }

        EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.getEnforcementApplications().add(enforcementApplicationEntity);
        enforcementOrderRepository.save(enforcementApplicationEntity);
    }

    public EnforcementOrder retrieveEnforcementOrder(long caseReference, SelectEnforcementType enforcementType) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Set<EnforcementApplicationEntity> enforcementEntitySet = pcsCaseEntity.getEnforcementApplications();
        if (CollectionUtils.isEmpty(enforcementEntitySet)) {
            return null;
        }

        return enforcementEntitySet
                .stream()
                .filter(entity -> entity.getState() != DRAFT_DISCARDED
                                && entity.getState() != REQUESTED_FOR_DELETION)
                .map(EnforcementApplicationEntity::getEnforcementOrder)
                .filter(order ->
                        order.getChooseEnforcementType().getValue().getCode().equals(enforcementType.name()))
                .findFirst()
                .orElse(null);
    }


    @Transactional
    public void updateStatesForBreathingSpace(long caseReference) {
        // Discard all unsubmitted Enforce the Order drafts for this case.
        int discardedDrafts =
            draftCaseDataService.discardAllUnsubmittedEventData(
                caseReference,
                EventId.enforceTheOrder
            );


        log.info(
            "Discarded {} enforcement drafts for case {}",
            discardedDrafts,
            caseReference
        );

        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);

        Set<EnforcementApplicationEntity> applications =
            pcsCase.getEnforcementApplications();

        if (CollectionUtils.isEmpty(applications)) {
            log.info("No enforcement state found for case {}", caseReference);
            return;
        }

        for (EnforcementApplicationEntity application : applications) {
            EnforcementState currentState = application.getState();

            if (currentState == EnforcementState.CASE_PROGRESSION) {
                application.setState(EnforcementState.BREATHING_SPACE);
                log.info("Updated enforcement state to BREATHING_SPACE for case {}", caseReference);

            } else if (currentState == EnforcementState.AWAITING_SUBMISSION_TO_HMCTS
                || currentState == EnforcementState.PENDING_CASE_ISSUED) {

                application.setState(REQUESTED_FOR_DELETION);
                log.info("Updated enforcement state to REQUESTED_FOR_DELETION for case {}", caseReference);
            }
        }
    }

    @Transactional
    public EnforcementApplicationEntity submitEnforcementApplication(long caseReference,
                                                                     EnforcementOrder enforcementOrder) {

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);

        EnforcementApplicationEntity enfEntity = findDraftEnforcementApplicationEntity(pcsCaseEntity);
        enfEntity.setEnforcementOrder(enforcementOrder);
        enfEntity.setState(PENDING_CASE_ISSUED);
        strategyFactory.getStrategy(SelectEnforcementType.valueOf(
                        enforcementOrder.getChooseEnforcementType().getValueCode()))
                .process(enfEntity, enforcementOrder);
        enfEntity.setRank(nextRankForType(pcsCaseEntity, enfEntity));

        draftCaseDataService.deleteUnsubmittedCaseData(caseReference, EventId.enforceTheOrder);

        return enforcementOrderRepository.save(enfEntity);
    }

    @Transactional
    public void markEnforcementApplicationAsDraftDiscarded(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        EnforcementApplicationEntity enfEntity = findDraftEnforcementApplicationEntity(pcsCaseEntity);
        enfEntity.setState(DRAFT_DISCARDED);
        enforcementOrderRepository.save(enfEntity);
    }

    public EnforcementOrderNumberResult assignEnforcementOrderNumber(UUID enforcementApplicationId) {
        EnforcementApplicationEntity enforcementApplication = loadEnforcementApplication(enforcementApplicationId);

        if (enforcementApplication.getWarrantDetails() != null) {
            String warrantNumber = assignWarrantNumber(enforcementApplication).orElse(null);
            return EnforcementOrderNumberResult.builder()
                .warrantNumber(warrantNumber)
                .build();
        } else if (enforcementApplication.getWritDetails() != null) {
            String writNumber = assignWritNumber(enforcementApplication).orElse(null);
            return EnforcementOrderNumberResult.builder()
                .writNumber(writNumber)
                .build();
        } else {
            throw new IllegalStateException("No warrant or writ found for enforcement application "
                                                + enforcementApplicationId);
        }
    }

    private Optional<String> assignWarrantNumber(EnforcementApplicationEntity enforcementApplication) {
        int warrantId = enforcementApplication.getWarrantDetails().getId();
        int rowsChanged = warrantRepository.assignWarrantNumber(
            warrantId,
            enforcementOrderNumberingConfiguration.getInitialDigit(),
            enforcementOrderNumberingConfiguration.getWarrantTypeLetter()
        );
        if (rowsChanged == 0) {
            throw new IllegalStateException("Failed to assign warrant number. Perhaps one is already assigned?");
        }
        return warrantRepository.findWarrantNumberById(warrantId);
    }

    private Optional<String> assignWritNumber(EnforcementApplicationEntity enforcementApplication) {
        int writId = enforcementApplication.getWritDetails().getId();
        int rowsChanged = writRepository.assignWritNumber(
            writId,
            enforcementOrderNumberingConfiguration.getInitialDigit(),
            enforcementOrderNumberingConfiguration.getWritTypeLetter()
        );
        if (rowsChanged == 0) {
            throw new IllegalStateException("Failed to assign writ number. Perhaps one is already assigned?");
        }
        return writRepository.findWritNumberById(writId);
    }

    private EnforcementApplicationEntity findDraftEnforcementApplicationEntity(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getEnforcementApplications().stream()
                .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS)
                .findFirst()
                .orElseThrow(() -> new EnforcementApplicationNotFoundException(
                        "No enforcement order found for case reference " + pcsCaseEntity.getCaseReference()
                                + " with state " + AWAITING_SUBMISSION_TO_HMCTS));
    }

    private EnforcementApplicationEntity loadEnforcementApplication(UUID enforcementApplicationId) {
        return enforcementOrderRepository.findById(enforcementApplicationId)
            .orElseThrow(() -> new EnforcementApplicationNotFoundException(enforcementApplicationId));
    }

    /**
     * One more than the number of the case's existing applications of the same type, so writs and warrants are
     * numbered separately.
     */
    private int nextRankForType(PcsCaseEntity pcsCaseEntity, EnforcementApplicationEntity newApplication) {
        String type = enforcementType(newApplication);
        long sameType = pcsCaseEntity.getEnforcementApplications().stream()
            .filter(existing -> existing != newApplication)
            .filter(existing -> type.equals(enforcementType(existing)))
            .count();
        return (int) sameType + 1;
    }

    private String enforcementType(EnforcementApplicationEntity application) {
        EnforcementOrder enforcementOrder = application.getEnforcementOrder();
        return enforcementOrder == null || enforcementOrder.getChooseEnforcementType() == null
            ? null : enforcementOrder.getChooseEnforcementType().getValueCode();
    }
}
