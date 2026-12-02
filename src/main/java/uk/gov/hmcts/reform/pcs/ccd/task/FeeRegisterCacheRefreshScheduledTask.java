package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeRegisterCacheRefreshService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

@Component
public class FeeRegisterCacheRefreshScheduledTask {

    public static final String TASK_NAME = "fee-register-cache-refresh";

    private final FeatureToggleService featureToggleService;
    private final FeeRegisterCacheRefreshService feeRegisterCacheRefreshService;
    private final PaymentService paymentService;
    private final String schedule;

    public FeeRegisterCacheRefreshScheduledTask(
        FeatureToggleService featureToggleService,
        FeeRegisterCacheRefreshService feeRegisterCacheRefreshService,
        PaymentService paymentService,
        @Value("${fees.cache-refresh.schedule}") String schedule) {
        this.featureToggleService = featureToggleService;
        this.feeRegisterCacheRefreshService = feeRegisterCacheRefreshService;
        this.paymentService = paymentService;
        this.schedule = schedule;
    }

    @Bean
    public RecurringTask<Void> feeRegisterCacheRefreshTask() {
        return Tasks.recurring(TASK_NAME, Schedules.parseSchedule(schedule))
            .execute((taskInstance, executionContext) -> runRefresh());
    }

    private void runRefresh() {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)) {
            return;
        }
        feeRegisterCacheRefreshService.refresh();
        paymentService.refreshUnpaidServiceRequests();
    }
}