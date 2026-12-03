package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Generates a notice of hearing for each recipient, e.g. "Notice of hearing 1 - Defendant 1", then adds them to
 * the case file and queues an email to each recipient. The notices are generated outside any transaction so no
 * database connection is held while Docmosis runs.
 */
@Service
@Slf4j
@AllArgsConstructor
public class HearingNoticeService {

    private static final int MAX_GENERATIONS = 3;

    private final HearingNoticePersistenceService persistenceService;
    private final HearingNoticeDocumentGenerator documentGenerator;
    private final DocumentImportService documentImportService;
    private final SystemEventExecutor systemEventExecutor;

    public void generateAndAttach(Integer hearingId) {
        // A hearing changed while its notices were generated is generated again from its current details.
        for (int attempt = 1; attempt <= MAX_GENERATIONS; attempt++) {
            if (generateAndAttachCurrentNotices(hearingId)) {
                return;
            }
            log.info("Hearing {} changed while its notice was generated; generating it again", hearingId);
        }
        throw new IllegalStateException(
            "Hearing " + hearingId + " kept changing while its notice was generated; will retry later");
    }

    /** Returns false if the hearing changed while its notices were generated, so none were attached. */
    private boolean generateAndAttachCurrentNotices(Integer hearingId) {
        List<HearingNoticeRenderContext> contexts = persistenceService.buildNoticeContexts(hearingId);
        if (contexts.isEmpty()) {
            return true;
        }
        HearingNoticeRevision renderedFrom = contexts.getFirst().revision();

        Map<UUID, String> documentUrlsByPartyId = new LinkedHashMap<>();
        try {
            for (HearingNoticeRenderContext context : contexts) {
                documentUrlsByPartyId.put(context.partyId(),
                    documentGenerator.generate(context.payload(), context.filename()));
            }
            systemEventExecutor.execute(persistenceService.caseReference(hearingId), UUID.randomUUID(), context -> {
                if (!persistenceService.attachNoticesAndQueueEmails(hearingId, renderedFrom, documentUrlsByPartyId)) {
                    // Rolls back the event, so nothing is recorded for notices that were never attached.
                    throw new HearingChangedException();
                }
                return SystemEventResult.withoutStateTransition("hearingNoticeGenerated", "Hearing notice generated");
            });
            return true;
        } catch (Exception e) {
            documentUrlsByPartyId.values().forEach(url -> deleteOrphanedDocument(hearingId, url));
            if (causedByHearingChange(e)) {
                return false;
            }
            throw e;
        }
    }

    private static boolean causedByHearingChange(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof HearingChangedException) {
                return true;
            }
        }
        return false;
    }

    private void deleteOrphanedDocument(Integer hearingId, String documentUrl) {
        try {
            documentImportService.deleteDocument(documentUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned notice of hearing for hearing {}: {}", hearingId, documentUrl, e);
        }
    }

    private static final class HearingChangedException extends RuntimeException {
        HearingChangedException() {
            super("The hearing changed while its notice was generated", null, false, false);
        }
    }
}
