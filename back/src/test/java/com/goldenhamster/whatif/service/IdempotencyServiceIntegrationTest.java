package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.entity.IdempotencyOperation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyKeyConflictException;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyRequestProcessingException;
import com.goldenhamster.whatif.repository.IdempotencyKeyCommandRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
class IdempotencyServiceIntegrationTest {

    @Autowired
    private IdempotencyService idempotencyService;

    @Autowired
    private IdempotencyRequestHashService requestHashService;

    @Autowired
    private IdempotencyKeyCommandRepository idempotencyKeyCommandRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void 같은_key와_같은_payload는_비즈니스_로직을_다시_실행하지_않고_최초_응답을_반환한다() {
        User user = createUser("idempotency-replay-user");
        AtomicInteger executionCount = new AtomicInteger();
        Map<String, Object> payload = Map.of("count", 1);

        ResponseEntity<ApiResponse<Map<String, Object>>> first = idempotencyService.execute(
                user.getId(),
                "same-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                payload,
                () -> {
                    executionCount.incrementAndGet();
                    return createdResponse(1L);
                }
        );
        ResponseEntity<ApiResponse<Map<String, Object>>> second = idempotencyService.execute(
                user.getId(),
                "same-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                payload,
                () -> {
                    executionCount.incrementAndGet();
                    return createdResponse(2L);
                }
        );

        assertThat(executionCount).hasValue(1);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getBody().code()).isEqualTo(201);
        assertThat(second.getBody().message()).isEqualTo("CREATED");
    }

    @Test
    void 같은_key와_다른_payload는_충돌로_거부한다() {
        User user = createUser("idempotency-conflict-user");

        idempotencyService.execute(
                user.getId(),
                "conflict-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                Map.of("count", 1),
                () -> createdResponse(1L)
        );

        assertThatThrownBy(() -> idempotencyService.execute(
                user.getId(),
                "conflict-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                Map.of("count", 5),
                () -> createdResponse(2L)
        )).isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void 처리중인_key는_비즈니스_로직을_실행하지_않고_처리중_응답으로_거부한다() {
        User user = createUser("idempotency-processing-user");
        Map<String, Object> payload = Map.of("count", 1);
        String requestHash = requestHashService.generate(IdempotencyOperation.ADVANCE_SIMULATION, payload);
        idempotencyKeyCommandRepository.insertProcessing(
                user.getId(),
                "processing-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                requestHash
        );
        AtomicInteger executionCount = new AtomicInteger();

        assertThatThrownBy(() -> idempotencyService.execute(
                user.getId(),
                "processing-key",
                IdempotencyOperation.ADVANCE_SIMULATION,
                payload,
                () -> {
                    executionCount.incrementAndGet();
                    return createdResponse(1L);
                }
        )).isInstanceOf(IdempotencyRequestProcessingException.class);
        assertThat(executionCount).hasValue(0);
    }

    private User createUser(String username) {
        return userRepository.save(User.create(username, "password", "이삭"));
    }

    private ResponseEntity<ApiResponse<Map<String, Object>>> createdResponse(Long id) {
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(Map.of("id", id)));
    }
}
