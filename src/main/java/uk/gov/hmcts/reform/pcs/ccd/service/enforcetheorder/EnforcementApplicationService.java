package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.DraftCaseDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.enforcetheorder.EnforcementOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.strategy.EnforcementTypeStrategyFactory;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.Comparator;
import java.util.Set;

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
    private final SecurityContextService securityContextService;

    @Transactional
    public void createEnforcementApplication(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        Set<EnforcementApplicationEntity> enforcementOrders = pcsCaseEntity.getEnforcementApplications();
        if (!CollectionUtils.isEmpty(enforcementOrders)
                && enforcementOrders.stream().anyMatch(order ->
                    order.getState() == AWAITING_SUBMISSION_TO_HMCTS)) {
            return;
        }

        EnforcementApplicationEntity enforcementApplicationEntity = EnforcementApplicationEntity.builder()
                .pcsCase(pcsCaseEntity)
                .enforcementOrder(EnforcementOrder.builder().build())
                .state(AWAITING_SUBMISSION_TO_HMCTS)
                .build();
        pcsCaseEntity.getEnforcementApplications().add(enforcementApplicationEntity);
        enforcementOrderRepository.save(enforcementApplicationEntity);
    }

    @Transactional(readOnly = true)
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

        // Preserve AC02
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);

        Set<EnforcementApplicationEntity> applications =
            pcsCase.getEnforcementApplications();

        if (CollectionUtils.isEmpty(applications)) {
            log.info("No enforcement state found for case {}", caseReference);
            return;
        }

        for (EnforcementApplicationEntity application : applications) {
            // The drafts were deleted above in SQL. An application already loaded in this transaction still
            // holds its old link, which would be written back on save and break the foreign key.
            application.setDraftCaseData(null);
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

    /**
     * The claimant deleted their draft. Only an application awaiting submission has a draft, so a submitted
     * application on the same case is left alone. The newest is taken should there ever be more than one.
     */
    @Transactional
    public void requestDraftDeletion(long caseReference) {
        pcsCaseService.loadCase(caseReference).getEnforcementApplications().stream()
                .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS)
                .max(Comparator.comparing(EnforcementApplicationEntity::getCreatedAt,
                                          Comparator.nullsFirst(Comparator.naturalOrder())))
                .ifPresent(order -> {
                    order.setState(REQUESTED_FOR_DELETION);
                    enforcementOrderRepository.save(order);
                });
    }

    /** The case moved on before enforcement was issued: every unissued application on it is to be deleted. */
    @Transactional
    public void requestDeletionOfUnissuedApplications(long caseReference) {
        pcsCaseService.loadCase(caseReference).getEnforcementApplications().stream()
                .filter(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS
                        || order.getState() == PENDING_CASE_ISSUED)
                .forEach(order -> {
                    order.setState(REQUESTED_FOR_DELETION);
                    enforcementOrderRepository.save(order);
                });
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

        recordLastSavedBy(enfEntity);

        DraftCaseDataEntity draftCaseData = enfEntity.getDraftCaseData();
        if (draftCaseData != null) {
            enfEntity.setDraftCaseData(null);
            draftCaseData.setEnfApplication(null);
        }
        EnforcementApplicationEntity savedEnforcementOrder = enforcementOrderRepository.saveAndFlush(enfEntity);
        if (draftCaseData != null) {
            draftCaseDataService.deleteEnforcementDraft(draftCaseData);
        }

        return savedEnforcementOrder;
    }

    @Transactional(readOnly = true)
    public boolean hasDraftEnforcementOrder(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        return pcsCaseEntity.getEnforcementApplications().stream()
                .anyMatch(order -> order.getState() == AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Transactional(readOnly = true)
    public PCSCase findDraftCaseData(long caseReference) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        EnforcementApplicationEntity enfEntity = findDraftEnforcementApplicationEntity(pcsCaseEntity);
        DraftCaseDataEntity draftCaseDataEntity = enfEntity.getDraftCaseData();
        return draftCaseDataEntity == null
                ? null : draftCaseDataService.parseCaseDataJson(draftCaseDataEntity.getCaseData());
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

    private void recordLastSavedBy(EnforcementApplicationEntity enfEntity) {
        UserInfo user = securityContextService.getCurrentUserDetails();
        if (user == null) {
            return;
        }
        enfEntity.setLastSavedByUserId(securityContextService.toUserId(user.getUid()));
        enfEntity.setLastSavedByEmail(user.getSub());
        enfEntity.setLastSavedByFirstName(user.getGivenName());
        enfEntity.setLastSavedByLastName(user.getFamilyName());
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
