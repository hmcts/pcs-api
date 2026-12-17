package uk.gov.hmcts.reform.pcs.ccd.service.hearing;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionResult;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.reform.pcs.ccd.model.HmcHearingNoticeTaskData;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailScheduler;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticeEmailTaskData.NoticeEmail;
import uk.gov.hmcts.reform.pcs.hearings.notice.NewHearingNoticePersonalisation;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingPersistenceService;
import uk.gov.hmcts.reform.pcs.hearings.service.HmcHearingService;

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
 * for the hearing's planned version, the same version the notice task is scheduled for, so a rerun of a task that
 * already attached its notices adds no more, while a relisting, which adds a planned version, gets its own notices.
 *
 * <p>When the notices are attached, each recipient whose notice was attached is also scheduled to be emailed
 * (HDPI-10316), with the same content. The email task is saved in the attach's transaction, so a failed attempt
 * emails nobody, and it is keyed on the planned version, so a rerun emails nobody twice.
 *
 * <p>Once the notices are built, each recipient's notice is also scheduled to be emailed (HDPI-10316), with the
 * same content. The emails are sent by a task of their own, so a failure generating or attaching the documents
 * never holds them back or sends them twice.
 *
 * <p>When the hearing saved from HMC is missing mandatory data (AC07), it is retrieved from HMC again and saved
 * before the notices are built once more; if the data is still missing the task fails and retries with a backoff.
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
    private final HmcHearingService hmcHearingService;
    private final HmcHearingPersistenceService hmcHearingPersistenceService;
    private final NewHearingNoticeEmailScheduler newHearingNoticeEmailScheduler;

    public void generateAndAttach(HmcHearingNoticeTaskData task) {
        List<HmcHearingNoticeRenderContext> contexts = buildNoticeContexts(task);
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
                    scheduleEmails(task, contexts, attached);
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

    private List<HmcHearingNoticeRenderContext> buildNoticeContexts(HmcHearingNoticeTaskData task) {
        try {
            return persistenceService.buildNoticeContexts(task);
        } catch (MissingHearingDataException e) {
            log.warn("Hearing {} on case {} is missing {}: retrieving it from HMC again", task.getHmcHearingId(),
                     task.getCaseReference(), String.join(", ", e.getMissing()));
        }
        GetHearingResponse hearing = hmcHearingService.getHearing(String.valueOf(task.getCaseReference()),
                                                                  task.getHmcHearingId());
        hmcHearingPersistenceService.refresh(task.getCaseReference(), task.getHmcHearingId(), hearing,
                                             UUID.randomUUID());
        return persistenceService.buildNoticeContexts(task);
    }

    // Runs in the attach's transaction, which the email task is saved in too, so the emails go only to the parties
    // whose notice was attached, and only if the attach commits.
    private void scheduleEmails(HmcHearingNoticeTaskData task, List<HmcHearingNoticeRenderContext> contexts,
                                Set<UUID> attached) {
        if (attached.isEmpty()) {
            return;
        }
        newHearingNoticeEmailScheduler.schedule(NewHearingNoticeEmailTaskData.builder()
            .caseReference(task.getCaseReference())
            .hmcHearingId(task.getHmcHearingId())
            .plannedHearingVersion(task.getPlannedHearingVersion())
            .notices(contexts.stream()
                .filter(context -> attached.contains(context.partyId()))
                .map(context -> new NoticeEmail(context.partyId(),
                    HearingNoticeDocumentGenerator.HMC_WELSH_TEMPLATE_ID.equals(context.templateId()),
                    NewHearingNoticePersonalisation.fieldsOf(context.payload())))
                .toList())
            .build());
    }

    static UUID idempotencyKey(HmcHearingNoticeTaskData task) {
        return UUID.nameUUIDFromBytes(("hmc-hearing-notice:" + task.getHmcHearingId() + "-p"
            + task.getPlannedHearingVersion()).getBytes(StandardCharsets.UTF_8));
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
