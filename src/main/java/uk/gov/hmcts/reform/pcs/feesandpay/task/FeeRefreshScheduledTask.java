package uk.gov.hmcts.reform.pcs.feesandpay.task;

import com.github.kagkarlsson.scheduler.task.FailureHandler;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import com.github.kagkarlsson.scheduler.task.schedule.Schedules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeRegisterCacheService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.UnpaidFeeRepricingService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;

import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.FEE_REFRESH;

@Slf4j
@Component
public class FeeRefreshScheduledTask {

    private static final String FEE_REFRESH_TASK = "fee-refresh-task";

    private final String schedule;
    private final int maxRetries;
    private final Duration backoffDelay;
    private final FeeRegisterCacheService feeRegisterCacheService;
    private final UnpaidFeeRepricingService unpaidFeeRepricingService;
    private final FeatureToggleService featureToggleService;

    public FeeRefreshScheduledTask(
        @Value("${fee-refresh.schedule}") String schedule,
        @Value("${fee-refresh.request.max-retries:3}") int maxRetries,
        @Value("${fee-refresh.request.backoff-delay-seconds:10s}") Duration backoffDelay,
        FeeRegisterCacheService feeRegisterCacheService,
        UnpaidFeeRepricingService unpaidFeeRepricingService,
        FeatureToggleService featureToggleService
    ) {
        this.schedule = schedule;
        this.maxRetries = maxRetries;
        this.backoffDelay = backoffDelay;
        this.feeRegisterCacheService = feeRegisterCacheService;
        this.unpaidFeeRepricingService = unpaidFeeRepricingService;
        this.featureToggleService = featureToggleService;
    }

    @Bean
    public RecurringTask<Void> feeRefreshTask() {
        return Tasks.recurring(FEE_REFRESH_TASK, Schedules.parseSchedule(schedule))
            .onFailure(FailureHandler.<Void>maxRetries(maxRetries)
                .withBackoff(backoffDelay)
                .then((executionComplete, executionOperations) -> executionOperations.stop()))
            .execute((taskInstance, executionContext) -> run());
    }

    public void run() {
        if (!featureToggleService.isEnabled(FEE_REFRESH)) {
            log.info("Fee refresh is not enabled.");
            return;
        }
        log.info("Fee refresh starting.");
        feeRegisterCacheService.refreshFlatFees();
        unpaidFeeRepricingService.repriceUnpaidServiceRequests();
        log.info("Fee refresh finished.");
    }

}
