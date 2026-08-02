package com.goldenhamster.whatif.service;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "outbox", name = "worker-enabled", havingValue = "true", matchIfMissing = true)
public class AiSummaryOutboxWorkerManager implements SmartLifecycle {

    private static final int LIFECYCLE_PHASE = Integer.MAX_VALUE - 1_000;

    private final AiSummaryOutboxProcessor processor;
    private final ThreadPoolTaskExecutor taskExecutor;
    private final OutboxProperties properties;
    private final AtomicBoolean running = new AtomicBoolean();
    private final Object pollingMonitor = new Object();
    private volatile CountDownLatch stoppedWorkers = new CountDownLatch(0);

    public AiSummaryOutboxWorkerManager(
            AiSummaryOutboxProcessor processor,
            @Qualifier(AsyncConfig.AI_SUMMARY_TASK_EXECUTOR) ThreadPoolTaskExecutor taskExecutor,
            OutboxProperties properties
    ) {
        this.processor = processor;
        this.taskExecutor = taskExecutor;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        int workerCount = properties.workerConcurrency();
        stoppedWorkers = new CountDownLatch(workerCount);
        for (int workerId = 1; workerId <= workerCount; workerId++) {
            int id = workerId;
            taskExecutor.execute(() -> runWorker(id));
        }
        log.info("Outbox workers started", kv("event", "outbox_workers_started"), kv("worker_count", workerCount));
    }

    private void runWorker(int workerId) {
        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    if (!processor.processNextEvent()) {
                        awaitNextPoll();
                    }
                } catch (RuntimeException exception) {
                    log.error(
                            "Outbox worker iteration failed",
                            kv("event", "outbox_worker_iteration_failed"),
                            kv("worker_id", workerId),
                            exception
                    );
                    awaitNextPoll();
                }
            }
        } finally {
            stoppedWorkers.countDown();
            log.info("Outbox worker stopped", kv("event", "outbox_worker_stopped"), kv("worker_id", workerId));
        }
    }

    private void awaitNextPoll() {
        synchronized (pollingMonitor) {
            if (!running.get()) {
                return;
            }
            try {
                pollingMonitor.wait(properties.pollingDelay().toMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public synchronized void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        synchronized (pollingMonitor) {
            pollingMonitor.notifyAll();
        }
        try {
            if (!stoppedWorkers.await(properties.workerShutdownTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("Outbox workers did not stop within timeout", kv("event", "outbox_workers_stop_timeout"));
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public int getPhase() {
        return LIFECYCLE_PHASE;
    }
}
