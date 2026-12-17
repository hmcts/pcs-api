package uk.gov.hmcts.reform.pcs.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.event.ExecutionInterceptor;
import com.github.kagkarlsson.scheduler.event.SchedulerListener;
import com.github.kagkarlsson.scheduler.serializer.JacksonSerializer;
import com.github.kagkarlsson.scheduler.task.Task;
import com.github.kagkarlsson.scheduler.task.helper.RecurringTask;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.List;

@Configuration
@Slf4j
@Getter
public class SchedulingConfig {

    static final Duration KEEP_UNRESOLVED_EXECUTIONS = Duration.ofDays(36500);

    /**
     * SchedulerClient bean is always on and this is  used to schedule jobs, but does NOT execute them.
     * Keep active everywhere where job scheduling is needed.
     */
    @Bean
    @Primary
    public SchedulerClient schedulerClient(DataSource dataSource, ObjectMapper objectMapper) {
        return SchedulerClient.Builder
            .create(dataSource)
            .serializer(new JacksonSerializer(objectMapper))
            .build();
    }

    /**
     * Scheduler bean is conditionally created and started ONLY if job execution is enabled.
     * Use environment variable "job.executor.enabled" = true to enable execution.
     * Only start with on nodes intended for job execution. Scheduler.start()
     * Share the same database for job metadata for coordination.
     * Worth noting two instances of the API are in use now, one called java, one called dbTaskRunner.
     * In order to make sure a task is registered by the scheduler, please use a bean that returns type Task<?>
     * Where ? Can be any type.
     */
    @Bean(initMethod = "start", destroyMethod = "stop")
    @ConditionalOnProperty(prefix = "db-scheduler", name = "executor-enabled", havingValue = "true")
    @DependsOn("schedulerClient")
    public Scheduler startupTasksScheduler(DataSource dataSource,
                                           ObjectMapper objectMapper,
                                           @Value("${db-scheduler.threads}") int threadCount,
                                           @Value("${db-scheduler.polling-interval-seconds}") long interval,
                                           List<Task<?>> tasks,
                                           List<SchedulerListener> schedulerListeners,
                                           List<ExecutionInterceptor> executionInterceptors) {
        log.info("Starting scheduler");

        // One-time tasks stay as known tasks (scheduled on demand); recurring tasks must additionally be
        // handed to startTasks() so db-scheduler auto-schedules them on startup.
        List<Task<?>> oneTimeTasks = tasks.stream()
            .filter(task -> !(task instanceof RecurringTask))
            .toList();

        var builder = Scheduler.create(dataSource, oneTimeTasks)
            .threads(threadCount)
            .pollingInterval(Duration.ofSeconds(interval))
            .serializer(new JacksonSerializer(objectMapper))
            // Some tasks are registered only on some instances (bulk print runs on pcs-bundle-worker alone), so the
            // others must never delete their executions as unresolved, which db-scheduler does after 14 days.
            .deleteUnresolvedAfter(KEEP_UNRESOLVED_EXECUTIONS)
            .registerShutdownHook();

        for (Task<?> task : tasks) {
            if (task instanceof RecurringTask<?> recurringTask) {
                builder.startTasks(recurringTask);
            }
        }

        schedulerListeners.forEach(builder::addSchedulerListener);
        executionInterceptors.forEach(builder::addExecutionInterceptor);

        Scheduler scheduler = builder.build();
        scheduler.start();
        return scheduler;
    }
}
