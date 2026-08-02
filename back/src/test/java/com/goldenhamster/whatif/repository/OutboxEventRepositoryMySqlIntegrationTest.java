package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "outbox.worker-enabled=false")
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class OutboxEventRepositoryMySqlIntegrationTest {

    @Container
    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");

    @Autowired
    private OutboxEventRepository repository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService workers = Executors.newFixedThreadPool(2);

    @AfterEach
    void tearDown() {
        workers.shutdownNow();
        repository.deleteAll();
    }

    @Test
    void 여러_worker는_skip_locked로_서로_다른_event를_기다림_없이_선점한다() throws Exception {
        repository.saveAndFlush(event(1L));
        repository.saveAndFlush(event(2L));
        CountDownLatch firstRowLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);

        Future<Long> firstClaim = workers.submit(() -> inTransaction(() -> {
            OutboxEvent event = findOneProcessableEvent();
            firstRowLocked.countDown();
            await(releaseFirstTransaction);
            return event.getId();
        }));
        assertThat(firstRowLocked.await(5, TimeUnit.SECONDS)).isTrue();

        Future<Long> secondClaim = workers.submit(() -> inTransaction(
                () -> findOneProcessableEvent().getId()
        ));
        Long secondEventId = secondClaim.get(2, TimeUnit.SECONDS);

        releaseFirstTransaction.countDown();
        Long firstEventId = firstClaim.get(5, TimeUnit.SECONDS);
        assertThat(secondEventId).isNotEqualTo(firstEventId);
    }

    private OutboxEvent findOneProcessableEvent() {
        LocalDateTime now = LocalDateTime.now();
        return repository.findOneProcessableEvent(
                OutboxEventStatus.PENDING.name(),
                OutboxEventStatus.PROCESSING.name(),
                now,
                now.minusMinutes(5)
        ).orElseThrow();
    }

    private OutboxEvent event(Long aggregateId) {
        return OutboxEvent.create(
                OutboxEventType.AI_SUMMARY_REQUESTED,
                "SIMULATION",
                aggregateId,
                "{}",
                LocalDateTime.now().minusSeconds(1)
        );
    }

    private <T> T inTransaction(java.util.function.Supplier<T> action) {
        return new TransactionTemplate(transactionManager).execute(status -> action.get());
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("test transaction release timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("test transaction was interrupted", exception);
        }
    }
}
