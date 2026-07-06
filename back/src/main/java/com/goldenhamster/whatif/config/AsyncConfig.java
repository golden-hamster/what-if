package com.goldenhamster.whatif.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@EnableAsync
@Configuration
public class AsyncConfig {

    public static final String AI_SUMMARY_TASK_EXECUTOR = "aiSummaryTaskExecutor";

    private static final int AI_SUMMARY_CORE_POOL_SIZE = 2;
    private static final int AI_SUMMARY_MAX_POOL_SIZE = 4;
    private static final int AI_SUMMARY_QUEUE_CAPACITY = 50;
    private static final String AI_SUMMARY_THREAD_NAME_PREFIX = "ai-summary-";

    @Bean(name = AI_SUMMARY_TASK_EXECUTOR)
    public Executor aiSummaryTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(AI_SUMMARY_CORE_POOL_SIZE);
        executor.setMaxPoolSize(AI_SUMMARY_MAX_POOL_SIZE);
        executor.setQueueCapacity(AI_SUMMARY_QUEUE_CAPACITY);
        executor.setThreadNamePrefix(AI_SUMMARY_THREAD_NAME_PREFIX);
        executor.initialize();
        return executor;
    }
}
