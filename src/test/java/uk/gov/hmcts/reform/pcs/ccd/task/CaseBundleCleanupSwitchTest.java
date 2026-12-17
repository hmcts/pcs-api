package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Reads application.yaml, so it covers the environment variable flux sets. */
class CaseBundleCleanupSwitchTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withBean(CaseBundleRepository.class, () -> mock(CaseBundleRepository.class))
        .withBean(DocumentImportService.class, () -> mock(DocumentImportService.class))
        .withUserConfiguration(CaseBundleCleanupScheduledTask.class);

    @Test
    void runsByDefault() {
        runner.run(context -> assertThat(context).hasSingleBean(RecurringTask.class));
    }

    @Test
    void doesNotRunWhenSwitchedOff() {
        runner.withPropertyValues("CASE_BUNDLE_CLEANUP_ENABLED=false")
            .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(RecurringTask.class));
    }
}
