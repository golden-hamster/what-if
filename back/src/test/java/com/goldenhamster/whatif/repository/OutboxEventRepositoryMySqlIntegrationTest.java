package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.support.TestTags;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Tag;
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
@Tag(TestTags.E2E)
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
    void 여러_dispatcher는_skip_locked로_서로_다른_batch를_기다림_없이_선점한다() throws Exception {
        for (long aggregateId = 1L; aggregateId <= 10L; aggregateId++) {
            repository.save(event(aggregateId));
        }
        repository.flush();
        CountDownLatch firstRowLocked = new CountDownLatch(1);
        CountDownLatch releaseFirstTransaction = new CountDownLatch(1);

        Future<List<Long>> firstClaim = workers.submit(() -> inTransaction(() -> {
            List<Long> eventIds = claimProcessableEvents(5);
            firstRowLocked.countDown();
            await(releaseFirstTransaction);
            return eventIds;
        }));
        assertThat(firstRowLocked.await(5, TimeUnit.SECONDS)).isTrue();

        Future<List<Long>> secondClaim = workers.submit(() -> inTransaction(
                () -> claimProcessableEvents(5)
        ));
        List<Long> secondEventIds = secondClaim.get(2, TimeUnit.SECONDS);

        releaseFirstTransaction.countDown();
        List<Long> firstEventIds = firstClaim.get(5, TimeUnit.SECONDS);
        Set<Long> allEventIds = new HashSet<>(firstEventIds);
        allEventIds.addAll(secondEventIds);

        assertThat(firstEventIds).hasSize(5);
        assertThat(secondEventIds).hasSize(5);
        assertThat(firstEventIds).doesNotContainAnyElementsOf(secondEventIds);
        assertThat(allEventIds).hasSize(10);
    }

    private List<Long> claimProcessableEvents(int limit) {
        LocalDateTime now = LocalDateTime.now();
        List<OutboxEvent> events = repository.findPendingEvents(
                OutboxEventStatus.PENDING.name(),
                now,
                limit
        );
        events.forEach(event -> event.claim(now));
        repository.flush();
        return events.stream().map(OutboxEvent::getId).toList();
    }

    private OutboxEvent event(Long aggregateId) {
        return OutboxEvent.create(
                OutboxEventType.AI_REPORT_REQUESTED,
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
