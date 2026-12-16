package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.CounterClaimTaskData;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormScheduler;
import uk.gov.hmcts.reform.pcs.ccd.service.workallocation.TranslationWAService;
import uk.gov.hmcts.reform.pcs.ccd.task.CounterClaimIssuedNotificationTaskComponent;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatusCallback;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormDocumentGenerator.counterClaimFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormPersistenceService.defendantNumber;
import static uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService.GENERATED_DOC_EXTENSION;

@Component
@Slf4j
public class CounterClaimPaymentCallbackHandler implements PaymentCallbackStrategy {

    private final CounterClaimRepository counterClaimRepository;
    private final SchedulerClient schedulerClient;
    private final CounterClaimFormScheduler counterClaimFormScheduler;
    private final TranslationWAService translationWAService;
    private final FeatureToggleService featureToggleService;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;

    public CounterClaimPaymentCallbackHandler(CounterClaimRepository counterClaimRepository,
                                              SchedulerClient schedulerClient,
                                              CounterClaimFormScheduler counterClaimFormScheduler,
                                              TranslationWAService translationWAService,
                                              FeatureToggleService featureToggleService,
                                              ObjectMapper objectMapper,
                                              @Qualifier("utcClock") Clock utcClock) {
        this.counterClaimRepository = counterClaimRepository;
        this.schedulerClient = schedulerClient;
        this.counterClaimFormScheduler = counterClaimFormScheduler;
        this.translationWAService = translationWAService;
        this.featureToggleService = featureToggleService;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
    }

    @Override
    public SystemEventResult handle(PaymentStatusCallback paymentStatusCallback, FeePaymentEntity feePaymentEntity,
                                    String currentState) {
        FeesAndPayTaskData feesAndPayTaskData = toFeesAndPayTaskData(feePaymentEntity.getTaskData());
        UUID counterClaimId = feesAndPayTaskData.getRelatedEntityId();
        if (counterClaimId == null) {
            throw new PaymentCallbackException(
                "Counterclaim payment callback missing relatedEntityId in task data",
                null
            );
        }

        CounterClaimEntity counterClaimEntity = counterClaimRepository.findById(counterClaimId)
            .orElseThrow(() -> new IllegalArgumentException("Counterclaim not found: " + counterClaimId));

        if (PaymentStatus.PAID == feePaymentEntity.getPaymentStatus()) {
            if (counterClaimEntity.getStatus() == CounterClaimState.DRAFT_DISCARDED) {
                // The service request stays open after a discard, so a late payment can still arrive
                log.error(
                    "Payment {} received for discarded counterclaim {} (service request {}); it needs refunding",
                    paymentStatusCallback.getPaymentReference(),
                    counterClaimId,
                    feePaymentEntity.getServiceRequestReference()
                );
                return SystemEventResult.withoutStateTransition("counterClaimFeePaid", "Counterclaim fee paid",
                                                                "Counterclaim " + counterClaimId);
            }
            if (counterClaimEntity.getStatus() != CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED) {
                log.warn(
                    "Ignoring paid counterclaim payment callback for counterClaimId {} in status {}",
                    counterClaimId,
                    counterClaimEntity.getStatus()
                );
                return SystemEventResult.withoutStateTransition("counterClaimFeePaid", "Counterclaim fee paid",
                                                                "Counterclaim " + counterClaimId);
            }

            counterClaimEntity.setStatus(CounterClaimState.COUNTER_CLAIM_ISSUED);
            counterClaimEntity.setClaimIssuedDate(LocalDateTime.now(utcClock));
            assignRankIfMissing(counterClaimEntity);
            scheduleCounterClaimIssuedNotification(counterClaimEntity, feePaymentEntity);
            counterClaimFormScheduler.scheduleCounterClaimFormGeneration(counterClaimId);

            List<DocumentEntity> documentsRequiringTranslation =
                getDocumentsRequiringTranslation(counterClaimEntity);
            translationWAService.createTranslateDefendantSubmittedDocumentTask(
                counterClaimEntity.getPcsCase(), counterClaimEntity.getParty(), documentsRequiringTranslation);
            return SystemEventResult.withoutStateTransition("counterClaimFeePaid", "Counterclaim fee paid",
                                                            "Counterclaim " + counterClaimId);
        }

        log.warn(
            "Counterclaim payment unsuccessful [{}] for counterClaimId {}",
            feePaymentEntity.getPaymentStatus(),
            counterClaimId
        );
        return null;
    }

    private FeesAndPayTaskData toFeesAndPayTaskData(String feesAndPayTaskDataAsString) {
        try {
            return objectMapper.readValue(feesAndPayTaskDataAsString, FeesAndPayTaskData.class);
        } catch (IOException e) {
            throw new PaymentCallbackException("Unable to process: " + feesAndPayTaskDataAsString, e);
        }
    }

    private void scheduleCounterClaimIssuedNotification(CounterClaimEntity counterClaimEntity,
                                                        FeePaymentEntity feePaymentEntity) {

        String taskId = UUID.randomUUID().toString();
        UUID counterClaimId = counterClaimEntity.getId();
        log.info("Scheduling counter claim issued notification for: {}, with task id: {}", counterClaimId, taskId);

        schedulerClient.scheduleIfNotExists(
            CounterClaimIssuedNotificationTaskComponent.COUNTER_CLAIM_ISSUED_TASK_DESCRIPTOR
                .instance(taskId)
                .data(CounterClaimTaskData.builder()
                          .counterClaimId(counterClaimId)
                          .paymentReference(feePaymentEntity.getExternalReference())
                          .build())
                .scheduledTo(Instant.now())
        );
    }

    private List<DocumentEntity> getDocumentsRequiringTranslation(CounterClaimEntity counterClaimEntity) {
        DefendantResponseEntity defendantResponse = counterClaimEntity.findAssociatedDefendantResponse()
            .orElse(null);

        if (defendantResponse == null) {
            return List.of();
        }

        if (!translationWAService.isTranslationRequired(defendantResponse.getLanguageUsed())) {
            return List.of();
        }

        // The counterclaim form is scheduled for generation so we reference it by its deterministic filename.
        List<DocumentEntity> documents = new ArrayList<>();
        documents.add(DocumentEntity.builder()
            .fileName(counterClaimFormFilename(
                featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4),
                counterClaimEntity.getRank(),
                defendantNumber(counterClaimEntity)
            ) + GENERATED_DOC_EXTENSION)
            .build());

        documents.addAll(counterClaimEntity.getPcsCase().getDocuments().stream()
            .filter(document -> document.getType() != DocumentType.COUNTERCLAIM
                && document.getCounterClaim() != null
                && document.getCounterClaim().getId().equals(counterClaimEntity.getId()))
            .toList());

        return documents;
    }

    private void assignRankIfMissing(CounterClaimEntity counterClaimEntity) {
        if (counterClaimEntity.getRank() != null) {
            return;
        }
        if (counterClaimEntity.getPcsCase() != null && counterClaimEntity.getPcsCase().getCounterClaims() != null
            && !counterClaimEntity.getPcsCase().getCounterClaims().isEmpty()) {
            counterClaimEntity.getPcsCase().assignCounterClaimRank(counterClaimEntity);
        } else if (counterClaimEntity.getPcsCase() != null && counterClaimEntity.getPcsCase().getId() != null) {
            int nextRank = counterClaimRepository.countByPcsCase_IdAndStatus(
                counterClaimEntity.getPcsCase().getId(), CounterClaimState.COUNTER_CLAIM_ISSUED
            ) + 1;
            counterClaimEntity.setRank(nextRank);
        } else {
            counterClaimEntity.setRank(1);
        }
    }
}
