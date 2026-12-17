package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionResult;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Generates the new hearing notice for each recipient when List Assist lists a hearing requested through HMC, e.g.
 * "Hearing Notice 1 - Defendant 1", then adds them to the case file. The notices are generated outside any
 * transaction so no database connection is held while Docmosis runs. They are attached under an idempotency key
 * for the hearing's request version, the same version the notice task is scheduled for, so a rerun of a task that
 * already attached its notices adds no more, while an amended request gets its own notices.
 *
 * <p>When the task's hearing data is missing mandatory data (AC07), the task fails and retries; a retry gets the
 * hearing from HMC again.
 */
@Slf4j
@Service
@AllArgsConstructor
public class HmcHearingNoticeService {

    static final String EVENT_ID = "hmcHearingNoticeGenerated";
    static final String EVENT_NAME = "Hearing notice generated";

    private final HmcHearingNoticePersistenceService persistenceService;
    private final HearingNoticeDocumentGenerator documentGenerator;
    private final DocumentImportService documentImportService;
    private final SystemEventExecutor systemEventExecutor;

    public void generateAndAttach(HmcHearingNoticeTaskData task) {
        List<HmcHearingNoticeRenderContext> contexts = persistenceService.buildNoticeContexts(task);
        if (contexts.isEmpty()) {
            return;
        }

        Map<UUID, String> documentUrlsByPartyId = new LinkedHashMap<>();
        try {
            for (HmcHearingNoticeRenderContext context : contexts) {
                documentUrlsByPartyId.put(context.partyId(), documentGenerator.generate(context));
            }
            Set<UUID> attached = new HashSet<>();
            SystemEventExecutionResult result = systemEventExecutor.execute(task.getCaseReference(),
                idempotencyKey(task), context -> {
                    attached.addAll(persistenceService.attachNotices(task, contexts.getFirst().noticeNumber(),
                        documentUrlsByPartyId));
                    return SystemEventResult.withoutStateTransition(EVENT_ID, EVENT_NAME);
                });
            log.info("Hearing notices for hearing {} version {} on case {}: {} generated, {} attached ({})",
                task.getHmcHearingId(), task.getRequestVersion(), task.getCaseReference(),
                documentUrlsByPartyId.size(), attached.size(), result.outcome());
            // A notice not attached, because the hearing changed or the notices were already attached, is not
            // left in the document store.
            documentUrlsByPartyId.entrySet().stream()
                .filter(generated -> !attached.contains(generated.getKey()))
                .forEach(generated -> deleteOrphanedDocument(task, generated.getValue()));
        } catch (Exception e) {
            documentUrlsByPartyId.values().forEach(url -> deleteOrphanedDocument(task, url));
            throw e;
        }
    }

    static UUID idempotencyKey(HmcHearingNoticeTaskData task) {
        return UUID.nameUUIDFromBytes(("hmc-hearing-notice:" + task.getHmcHearingId() + "-v"
            + task.getRequestVersion()).getBytes(StandardCharsets.UTF_8));
    }

    private void deleteOrphanedDocument(HmcHearingNoticeTaskData task, String documentUrl) {
        try {
            documentImportService.deleteDocument(documentUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned hearing notice for hearing {}: {}", task.getHmcHearingId(),
                documentUrl, e);
        }
    }
}
