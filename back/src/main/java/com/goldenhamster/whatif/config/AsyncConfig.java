package com.goldenhamster.whatif.config;

import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@EnableAsync
@Configuration
public class AsyncConfig {

    public static final String AI_SUMMARY_TASK_EXECUTOR = "aiSummaryTaskExecutor";

    private static final String AI_SUMMARY_THREAD_NAME_PREFIX = "ai-summary-";

    @Bean(name = AI_SUMMARY_TASK_EXECUTOR)
    public ThreadPoolTaskExecutor aiSummaryTaskExecutor(OutboxProperties outboxProperties) {
        int workerConcurrency = outboxProperties.workerConcurrency();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(workerConcurrency);
        executor.setMaxPoolSize(workerConcurrency);
        executor.setQueueCapacity(workerConcurrency);
        executor.setThreadNamePrefix(AI_SUMMARY_THREAD_NAME_PREFIX);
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
