package uk.gov.hmcts.reform.pcs.feesandpay.task;

import com.github.kagkarlsson.scheduler.task.TaskInstance;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeRegisterCacheService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.UnpaidFeeRepricingService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.service.FeatureFlag.FEE_REFRESH;

@ExtendWith(MockitoExtension.class)
class FeeRefreshScheduledTaskTest {

    private static final String TASK_NAME = "fee-refresh-task";

    @Mock
    private FeeRegisterCacheService feeRegisterCacheService;
    @Mock
    private UnpaidFeeRepricingService unpaidFeeRepricingService;
    @Mock
    private FeatureToggleService featureToggleService;

    private FeeRefreshScheduledTask underTest;

    @BeforeEach
    void setUp() {
        underTest = new FeeRefreshScheduledTask(
            "DAILY|00:10", 3, Duration.ofSeconds(10),
            feeRegisterCacheService, unpaidFeeRepricingService, featureToggleService);
    }

    @Test
    void shouldDoNothingWhenTheFlagIsOff() {
        when(featureToggleService.isEnabled(FEE_REFRESH)).thenReturn(false);

        underTest.run();

        verify(feeRegisterCacheService, never()).refreshFlatFees();
        verify(unpaidFeeRepricingService, never()).repriceUnpaidServiceRequests();
    }

    @Test
    void shouldRefreshFlatFeesWhenTheFlagIsOn() {
        when(featureToggleService.isEnabled(FEE_REFRESH)).thenReturn(true);

        underTest.feeRefreshTask().execute(new TaskInstance<>(TASK_NAME, RecurringTask.INSTANCE), null);

        InOrder order = inOrder(feeRegisterCacheService, unpaidFeeRepricingService);
        order.verify(feeRegisterCacheService).refreshFlatFees();
        order.verify(unpaidFeeRepricingService).repriceUnpaidServiceRequests();
    }

    @Test
    void shouldNameTheRecurringTask() {
        assertThat(underTest.feeRefreshTask().getName()).isEqualTo(TASK_NAME);
    }

}
