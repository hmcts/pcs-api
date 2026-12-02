package uk.gov.hmcts.reform.pcs.ccd.task;

import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeRegisterCacheRefreshService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeeRegisterCacheRefreshScheduledTaskTest {

    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private FeeRegisterCacheRefreshService feeRegisterCacheRefreshService;
    @Mock
    private PaymentService paymentService;

    @Test
    @DisplayName("Builds the task with the nightly default schedule")
    void shouldBuildTaskWithDailySchedule() {
        assertThat(task().feeRegisterCacheRefreshTask()).isNotNull();
    }

    @Test
    @DisplayName("Refreshes the fee register cache when the task runs")
    void shouldRefresh() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(true);

        runRefresh();

        var order = inOrder(feeRegisterCacheRefreshService, paymentService);
        order.verify(feeRegisterCacheRefreshService).refresh();
        order.verify(paymentService).refreshUnpaidServiceRequests();
    }

    @Test
    @DisplayName("Does not refresh the fee register cache when release 1.4 is off")
    void shouldNotRefreshWhenRelease14Off() {
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4)).thenReturn(false);

        runRefresh();

        verifyNoInteractions(feeRegisterCacheRefreshService, paymentService);
    }

    private void runRefresh() {
        RecurringTask<Void> recurringTask = task().feeRegisterCacheRefreshTask();
        recurringTask.execute(null, null);
    }

    private FeeRegisterCacheRefreshScheduledTask task() {
        return new FeeRegisterCacheRefreshScheduledTask(
            featureToggleService, feeRegisterCacheRefreshService, paymentService, "DAILY|03:00");
    }
}
