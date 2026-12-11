package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Generates a notice of hearing for each recipient, e.g. "Notice of hearing 1 - Defendant 1", or a hearing change
 * notice when staff adjourn the hearing, e.g. "Hearing change notice 2 - Defendant 1", then adds them to
 * the case file and queues an email to each recipient. The notices are generated outside any transaction so no
 * database connection is held while Docmosis runs.
 */
@Service
@Slf4j
@AllArgsConstructor
public class HearingNoticeService {

    private final HearingNoticePersistenceService persistenceService;
    private final HearingNoticeDocumentGenerator documentGenerator;
    private final DocumentImportService documentImportService;
    private final SystemEventExecutor systemEventExecutor;

    public void generateAndAttach(HearingNoticeTaskData task) {
        Integer hearingId = task.getHearingId();
        List<HearingNoticeRenderContext> contexts = persistenceService.buildNoticeContexts(task);
        if (contexts.isEmpty()) {
            return;
        }

        Map<UUID, String> documentUrlsByPartyId = new LinkedHashMap<>();
        try {
            for (HearingNoticeRenderContext context : contexts) {
                documentUrlsByPartyId.put(context.partyId(), documentGenerator.generate(context));
            }
            Set<UUID> attached = new HashSet<>();
            systemEventExecutor.execute(persistenceService.caseReference(hearingId), UUID.randomUUID(), context -> {
                attached.addAll(persistenceService.attachNoticesAndQueueEmails(task,
                    contexts.getFirst().hearingDate(), documentUrlsByPartyId));
                return task.isChangeNotice()
                    ? SystemEventResult.withoutStateTransition("hearingChangeNoticeGenerated",
                        "Hearing change notice issued")
                    : SystemEventResult.withoutStateTransition("hearingNoticeGenerated", "Hearing notice generated");
            });
            // A notice the hearing no longer needed by the time it was generated is not left in the document store.
            documentUrlsByPartyId.entrySet().stream()
                .filter(generated -> !attached.contains(generated.getKey()))
                .forEach(generated -> deleteOrphanedDocument(hearingId, generated.getValue()));
        } catch (Exception e) {
            documentUrlsByPartyId.values().forEach(url -> deleteOrphanedDocument(hearingId, url));
            throw e;
        }
    }

    private void deleteOrphanedDocument(Integer hearingId, String documentUrl) {
        try {
            documentImportService.deleteDocument(documentUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned notice of hearing for hearing {}: {}", hearingId, documentUrl, e);
        }
    }
}
