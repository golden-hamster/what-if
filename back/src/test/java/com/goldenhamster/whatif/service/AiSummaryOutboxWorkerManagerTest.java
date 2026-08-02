package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class AiSummaryOutboxWorkerManagerTest {

    private AiSummaryOutboxWorkerManager manager;
    private ThreadPoolTaskExecutor executor;

    @AfterEach
    void tearDown() {
        if (manager != null) {
            manager.stop();
        }
        if (executor != null) {
            executor.shutdown();
        }
    }

    @Test
    void 설정한_개수만큼_고정_worker를_시작하고_안전하게_종료한다() throws Exception {
        int workerCount = 3;
        CountDownLatch firstPolls = new CountDownLatch(workerCount);
        AiSummaryOutboxProcessor processor = mock(AiSummaryOutboxProcessor.class);
        when(processor.processNextEvent()).thenAnswer(invocation -> {
            firstPolls.countDown();
            return false;
        });
        OutboxProperties properties = properties(workerCount, Duration.ofSeconds(1));
        executor = initializedExecutor(properties);
        manager = new AiSummaryOutboxWorkerManager(processor, executor, properties);

        manager.start();

        assertThat(firstPolls.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(manager.isRunning()).isTrue();
        assertThat(executor.getActiveCount()).isEqualTo(workerCount);

        manager.stop();

        assertThat(manager.isRunning()).isFalse();
        verify(processor, atLeast(workerCount)).processNextEvent();
    }

    @Test
    void 한_iteration이_실패해도_worker는_backoff_후_다음_event를_polling한다() throws Exception {
        CountDownLatch retried = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();
        AiSummaryOutboxProcessor processor = mock(AiSummaryOutboxProcessor.class);
        when(processor.processNextEvent()).thenAnswer(invocation -> {
            if (attempts.getAndIncrement() == 0) {
                throw new IllegalStateException("temporary database error");
            }
            retried.countDown();
            return false;
        });
        OutboxProperties properties = properties(1, Duration.ofMillis(10));
        executor = initializedExecutor(properties);
        manager = new AiSummaryOutboxWorkerManager(processor, executor, properties);

        manager.start();

        assertThat(retried.await(2, TimeUnit.SECONDS)).isTrue();
        verify(processor, atLeast(2)).processNextEvent();
    }

    private ThreadPoolTaskExecutor initializedExecutor(OutboxProperties properties) {
        ThreadPoolTaskExecutor taskExecutor = new AsyncConfig().aiSummaryTaskExecutor(properties);
        taskExecutor.initialize();
        return taskExecutor;
    }

    private OutboxProperties properties(int workerConcurrency, Duration pollingDelay) {
        return new OutboxProperties(
                workerConcurrency,
                pollingDelay,
                3,
                Duration.ofSeconds(5),
                Duration.ofMinutes(5),
                Duration.ofSeconds(1)
        );
    }
}
