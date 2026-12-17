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
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.AWAITING_SUBMISSION_TO_HMCTS;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.DRAFT_DISCARDED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.PENDING_CASE_ISSUED;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.REQUESTED_FOR_DELETION;
import static uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState.SUBMITTED_STATES;

@Service
@Slf4j
@AllArgsConstructor
public class EnforcementApplicationService {

    private final EnforcementOrderRepository enforcementOrderRepository;
    private final PcsCaseService pcsCaseService;
    private final DraftCaseDataService draftCaseDataService;
    private final EnforcementTypeStrategyFactory strategyFactory;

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
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.getEnforcementApplications().add(enforcementApplicationEntity);
        enforcementOrderRepository.save(enforcementApplicationEntity);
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
    public Optional<EnforcementApplicationEntity> findLatestWarrant(long caseReference) {
        UUID pcsCaseId = pcsCaseService.loadCase(caseReference).getId();
        return enforcementOrderRepository.findWarrantsForCaseNewestFirst(pcsCaseId, SUBMITTED_STATES)
                .stream()
                .findFirst();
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

        // Preserve AC02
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
        SelectEnforcementType type =
                SelectEnforcementType.valueOf(enforcementOrder.getChooseEnforcementType().getValueCode());
        enfEntity.setType(type);
        enfEntity.setState(PENDING_CASE_ISSUED);
        strategyFactory.getStrategy(type).process(enfEntity, enforcementOrder);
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

    private EnforcementApplicationEntity findDraftEnforcementApplicationEntity(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getEnforcementApplications().stream()
                .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS)
                .findFirst()
                .orElseThrow(() -> new EnforcementApplicationNotFoundException(
                        "No enforcement order found for case reference " + pcsCaseEntity.getCaseReference()
                                + " with state " + AWAITING_SUBMISSION_TO_HMCTS));
    }

    /**
     * One more than the number of the case's existing applications of the same type, so writs and warrants are
     * numbered separately.
     */
    private int nextRankForType(PcsCaseEntity pcsCaseEntity, EnforcementApplicationEntity newApplication) {
        SelectEnforcementType type = newApplication.getType();
        long sameType = pcsCaseEntity.getEnforcementApplications().stream()
            .filter(existing -> existing != newApplication)
            .filter(existing -> type == enforcementType(existing))
            .count();
        return (int) sameType + 1;
    }

    /**
     * The application's type. Applications submitted before the type column was added have no type recorded, so
     * theirs comes from the details saved with them. Drafts have neither and return null.
     */
    private SelectEnforcementType enforcementType(EnforcementApplicationEntity application) {
        if (application.getType() != null) {
            return application.getType();
        } else if (application.getWarrantDetails() != null) {
            return SelectEnforcementType.WARRANT;
        } else if (application.getWritDetails() != null) {
            return SelectEnforcementType.WRIT;
        } else if (application.getWarrantOfRestitutionDetails() != null) {
            return SelectEnforcementType.WARRANT_OF_RESTITUTION;
        } else if (application.getWritOfRestitutionDetails() != null) {
            return SelectEnforcementType.WRIT_OF_RESTITUTION;
        }
        return null;
    }
}
