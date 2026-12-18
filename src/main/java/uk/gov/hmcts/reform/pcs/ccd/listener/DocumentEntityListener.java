package uk.gov.hmcts.reform.pcs.ccd.listener;

import com.github.kagkarlsson.scheduler.SchedulerClient;
import jakarta.persistence.PostPersist;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.model.AttachDocumentTaskData;
import uk.gov.hmcts.reform.pcs.ccd.task.AttachDocumentTaskComponent;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Attaches each document PCS keeps to its case in CDAM. CDAM only serves a document that is on no case until its TTL
 * passes (a day), and PCS keeps its documents in its own tables, so the data store never attaches them.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentEntityListener {

    private final SchedulerClient schedulerClient;

    @PostPersist
    public void onPostPersist(DocumentEntity entity) {
        if (entity.getPcsCase() == null) {
            log.warn("Not attaching document {} to its case, as it has no case", entity.getId());
            return;
        }

        Optional<UUID> documentId = DocumentEntity.dmStoreDocumentId(entity.getUrl());
        if (documentId.isEmpty()) {
            log.warn("Not attaching document {} to its case, as its URL has no DM Store document id", entity.getId());
            return;
        }

        schedulerClient.scheduleIfNotExists(
            AttachDocumentTaskComponent.ATTACH_DOCUMENT_TASK_DESCRIPTOR
                .instance(entity.getId().toString())
                .data(AttachDocumentTaskData.builder()
                          .caseReference(entity.getPcsCase().getCaseReference())
                          .documentId(documentId.get())
                          .hashToken(entity.getHashToken())
                          .build())
                .scheduledTo(Instant.now())
        );
    }
}
