package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionResult;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.model.HearingNoticeTaskData;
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
 * Generates a notice of hearing for each recipient, e.g. "Notice of hearing 1 - Defendant 1", or a hearing change
 * notice when staff adjourn the hearing, e.g. "Hearing change notice 2 - Defendant 1", then adds them to
 * the case file and queues an email to each recipient. The notices are generated outside any transaction so no
 * database connection is held while Docmosis runs.
 *
 * <p>For a hearing listed through HMC it generates the new hearing notice for each recipient, in English or Welsh,
 * e.g. "Hearing Notice 1 - Defendant 1", from the notice task's hearing details and the case's parties, then adds
 * them to the case file. No email is sent. The notices are attached under an idempotency key for the HMC hearing
 * ID, request version and the time HMC received the listing, so a rerun of a task that already attached its notices
 * adds no more, while an amended request or a relisting gets its own. A notice that is generated but not attached is
 * deleted from the document store.
 */
@Service
@Slf4j
@AllArgsConstructor
public class HearingNoticeService {

    static final String HMC_HEARING_NOTICE_EVENT_ID = "hmcHearingNoticeGenerated";
    static final String HMC_HEARING_NOTICE_EVENT_NAME = "Hearing notice generated";
    static final String HEARING_ID_NAME = "hearingId";
    static final String HMC_HEARING_ID_NAME = "hmcHearingId";

    private final HearingNoticePersistenceService persistenceService;
    private final HmcHearingNoticeDataService hmcHearingNoticeDataService;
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
                .forEach(generated -> deleteOrphanedDocument(HEARING_ID_NAME, hearingId, generated.getValue()));
        } catch (Exception e) {
            documentUrlsByPartyId.values().forEach(url -> deleteOrphanedDocument(HEARING_ID_NAME, hearingId, url));
            throw e;
        }
    }

    public void generateAndAttach(HmcHearingNoticeTaskData task) {
        List<HmcHearingNoticeRenderContext> contexts = hmcHearingNoticeDataService.buildNoticeContexts(task);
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
                    attached.addAll(hmcHearingNoticeDataService.attachNotices(task, contexts.getFirst().noticeNumber(),
                        documentUrlsByPartyId));
                    return SystemEventResult.withoutStateTransition(HMC_HEARING_NOTICE_EVENT_ID,
                        HMC_HEARING_NOTICE_EVENT_NAME);
                });
            log.info("Hearing notices for hearing {} version {} on case {}: {} generated, {} attached ({})",
                task.getHmcHearingId(), task.getRequestVersion(), task.getCaseReference(),
                documentUrlsByPartyId.size(), attached.size(), result.outcome());
            // A notice not attached, because the hearing changed or the notices were already attached, is not
            // left in the document store.
            documentUrlsByPartyId.entrySet().stream()
                .filter(generated -> !attached.contains(generated.getKey()))
                .forEach(generated -> deleteOrphanedDocument(HMC_HEARING_ID_NAME, task.getHmcHearingId(),
                    generated.getValue()));
        } catch (Exception e) {
            documentUrlsByPartyId.values().forEach(url -> deleteOrphanedDocument(HMC_HEARING_ID_NAME,
                task.getHmcHearingId(), url));
            throw e;
        }
    }

    static UUID idempotencyKey(HmcHearingNoticeTaskData task) {
        return UUID.nameUUIDFromBytes(("hmc-hearing-notice:" + task.getHmcHearingId() + "-v"
            + task.getRequestVersion() + "-" + task.getReceivedDateTime()).getBytes(StandardCharsets.UTF_8));
    }

    private void deleteOrphanedDocument(String hearingIdName, Object hearingId, String documentUrl) {
        try {
            documentImportService.deleteDocument(documentUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned notice of hearing for hearing {} {}: {}",
                hearingIdName, hearingId, documentUrl, e);
        }
    }
}
