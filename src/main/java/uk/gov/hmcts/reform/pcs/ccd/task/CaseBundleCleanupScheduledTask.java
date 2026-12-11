package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.entity.bundle.CaseBundleEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseBundlesView;

import java.time.Instant;
import java.util.List;

/**
 * Recurring db-scheduler task that permanently deletes case bundles, from the document store and then from PCS, once
 * they are no longer readable: a day after a newer one replaced them. A case's latest bundle is always kept.
 * {@code CASE_BUNDLE_CLEANUP_ENABLED} turns it off.
 */
@Slf4j
@Component
public class CaseBundleCleanupScheduledTask {

    private static final String TASK_NAME = "case-bundle-cleanup-task";

    private final CaseBundleRepository bundles;
    private final DocumentImportService documents;
    private final String schedule;
    private final int batchSize;

    public CaseBundleCleanupScheduledTask(CaseBundleRepository bundles,
                                          DocumentImportService documents,
                                          @Value("${case-bundle-cleanup.schedule}") String schedule,
                                          @Value("${case-bundle-cleanup.batch-size}") int batchSize) {
        this.bundles = bundles;
        this.documents = documents;
        this.schedule = schedule;
        this.batchSize = batchSize;
    }

    @Bean
    @ConditionalOnProperty(name = "case-bundle-cleanup.enabled", havingValue = "true", matchIfMissing = true)
    public RecurringTask<Void> caseBundleCleanupTask() {
        return Tasks.recurring(TASK_NAME, Schedules.parseSchedule(schedule))
            .execute((taskInstance, executionContext) -> deleteReplacedBundles());
    }

    public void deleteReplacedBundles() {
        List<CaseBundleEntity> replaced = bundles.findReplacedBefore(
            Instant.now().minus(CaseBundlesView.REPLACED_VERSION_READABLE_FOR), Limit.of(batchSize));
        long deleted = replaced.stream().filter(this::delete).count();
        log.info("Deleted {} of {} replaced case bundles", deleted, replaced.size());
    }

    /** The row goes last, so a bundle that could not be deleted is tried again on the next run. */
    private boolean delete(CaseBundleEntity bundle) {
        try {
            deleteDocument(bundle);
            bundles.deleteById(bundle.getId());
            return true;
        } catch (RuntimeException e) {
            log.error("Could not delete replaced case bundle document {}", bundle.getDocumentId(), e);
            return false;
        }
    }

    private void deleteDocument(CaseBundleEntity bundle) {
        try {
            documents.deleteDocument(bundle.getUrl());
        } catch (FeignException.NotFound e) {
            log.info("Case bundle document {} was already deleted", bundle.getDocumentId());
        }
    }
}
