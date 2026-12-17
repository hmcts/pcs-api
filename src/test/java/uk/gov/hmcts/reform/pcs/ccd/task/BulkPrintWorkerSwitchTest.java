package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.ClaimPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.DefencePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.GenAppPackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HmcHearingNoticePackSender;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.OrderPackSender;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class BulkPrintWorkerSwitchTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withBean(FeatureToggleService.class, () -> mock(FeatureToggleService.class))
        .withBean(ClaimActivityLogRepository.class, () -> mock(ClaimActivityLogRepository.class))
        .withBean(ClaimPackSender.class, () -> mock(ClaimPackSender.class))
        .withBean(DefencePackSender.class, () -> mock(DefencePackSender.class))
        .withBean(GenAppPackSender.class, () -> mock(GenAppPackSender.class))
        .withBean(HearingNoticePackSender.class, () -> mock(HearingNoticePackSender.class))
        .withBean(HmcHearingNoticePackSender.class, () -> mock(HmcHearingNoticePackSender.class))
        .withBean(OrderPackSender.class, () -> mock(OrderPackSender.class))
        .withUserConfiguration(BulkPrintScheduledTask.class)
        .withPropertyValues("bulk-print.schedule=DAILY|02:00");

    @Test
    @DisplayName("Registers the bulk print sweep unless the instance is told not to run it")
    void registersTheSweepByDefault() {
        runner.run(context -> assertThat(context).hasSingleBean(RecurringTask.class));
        runner.withPropertyValues("bulk-print.worker.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(RecurringTask.class));
    }

    @Test
    @DisplayName("Leaves the sweep to other instances when the bulk print worker is off")
    void leavesTheSweepToTheWorkerWhenOff() {
        runner.withPropertyValues("bulk-print.worker.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(RecurringTask.class));
    }
}
