package com.goldenhamster.whatif.config;

import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
public class AsyncConfig {

    public static final String AI_REPORT_TASK_EXECUTOR = "aiReportTaskExecutor";

    private static final String AI_REPORT_THREAD_NAME_PREFIX = "ai-report-";

    @Bean(name = AI_REPORT_TASK_EXECUTOR)
    public ThreadPoolTaskExecutor aiReportTaskExecutor(OutboxProperties outboxProperties) {
        int maxInFlight = outboxProperties.maxInFlight();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(maxInFlight);
        executor.setMaxPoolSize(maxInFlight);
        executor.setQueueCapacity(maxInFlight);
        executor.setThreadNamePrefix(AI_REPORT_THREAD_NAME_PREFIX);
        executor.setPrestartAllCoreThreads(true);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setStrictEarlyShutdown(true);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(toAwaitTerminationSeconds(outboxProperties));
        return executor;
    }

    private int toAwaitTerminationSeconds(OutboxProperties outboxProperties) {
        long seconds = Math.max(1L, outboxProperties.workerShutdownTimeout().toSeconds());
        return (int) Math.min(Integer.MAX_VALUE, seconds);
    }
}
