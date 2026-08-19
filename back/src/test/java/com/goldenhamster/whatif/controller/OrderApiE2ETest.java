package com.goldenhamster.whatif.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.auth.request.SignupRequest;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OrderRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.E2E)
@Transactional
@AutoConfigureMockMvc
@SpringBootTest
class OrderApiE2ETest {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Test
    void token이_없으면_시장가_주문을_생성할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", 999999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_지정가_주문을_생성할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/orders/limit", 999999L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10,
                                  "limitPrice": 95
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 인증된_사용자는_시장가_주문으로_포지션에_진입한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.orderId").isNumber())
                .andExpect(jsonPath("$.data.positionId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.side").value("BUY"))
                .andExpect(jsonPath("$.data.positionSide").value("LONG"))
                .andExpect(jsonPath("$.data.quantity").isNumber())
                .andExpect(jsonPath("$.data.leverage").value(10))
                .andExpect(jsonPath("$.data.executedPrice").isNumber())
                .andExpect(jsonPath("$.data.margin").isNumber())
                .andExpect(jsonPath("$.data.liquidationPrice").isNumber())
                .andExpect(jsonPath("$.data.realizedPnl").value(nullValue()))
                .andExpect(jsonPath("$.data.profitRate").value(nullValue()))
                .andExpect(jsonPath("$.data.remainingQuantity").isNumber())
                .andExpect(jsonPath("$.data.remainingMargin").isNumber())
                .andExpect(jsonPath("$.data.orderStatus").value("EXECUTED"))
                .andExpect(jsonPath("$.data.positionStatus").value("OPEN"))
                .andExpect(jsonPath("$.data.currentTime").doesNotExist())
                .andExpect(jsonPath("$.data.executedAt").doesNotExist())
                .andExpect(jsonPath("$.data.openedAt").doesNotExist());
    }

    @Test
    void 같은_key와_같은_시장가_주문은_최초_응답을_반환한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        String idempotencyKey = idempotencyKey();

        MvcResult firstResult = mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long orderId = objectMapper.readTree(firstResult.getResponse().getContentAsString())
                .path("data")
                .path("orderId")
                .asLong();

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000.00000000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.orderId").value(orderId));
        assertThat(orderRepository.findAll()).hasSize(1);
    }

    @Test
    void 같은_key와_다른_시장가_주문은_409를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        String idempotencyKey = idempotencyKey();

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "SELL",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("같은 Idempotency-Key로 다른 요청을 처리할 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 인증된_사용자는_idempotency_key_없이_시장가_주문을_생성할_수_없다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("Idempotency-Key header가 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 인증된_사용자는_지정가_주문을_생성하고_취소한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        MvcResult createResult = mockMvc.perform(post("/api/simulations/{simulationId}/orders/limit", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10,
                                  "limitPrice": 95
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.orderId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.side").value("BUY"))
                .andExpect(jsonPath("$.data.quantity").isNumber())
                .andExpect(jsonPath("$.data.leverage").value(10))
                .andExpect(jsonPath("$.data.limitPrice").value(95.00000000))
                .andExpect(jsonPath("$.data.margin").value(1000.00000000))
                .andExpect(jsonPath("$.data.orderStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.executedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.cancelledAt").value(nullValue()))
                .andReturn();

        Long orderId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data")
                .path("orderId")
                .asLong();

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/{orderId}/cancel", simulationId, orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.orderId").value(orderId))
                .andExpect(jsonPath("$.data.orderStatus").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledAt").isString());
    }

    @Test
    void 다른_사용자의_지정가_주문은_취소할_수_없다() throws Exception {
        String ownerToken = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        String otherToken = signupAndExtractToken(uniqueUsername(), "password123!", "민수");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(ownerToken);
        MvcResult createResult = mockMvc.perform(post("/api/simulations/{simulationId}/orders/limit", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10,
                                  "limitPrice": 95
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long orderId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data")
                .path("orderId")
                .asLong();

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/{orderId}/cancel", simulationId, orderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("접근 권한이 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }


    @Test
    void 인증된_사용자는_시장가_주문으로_반대_포지션으로_전환한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "SELL",
                                  "margin": 1500,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.orderId").isNumber())
                .andExpect(jsonPath("$.data.positionId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.side").value("SELL"))
                .andExpect(jsonPath("$.data.positionSide").value("SHORT"))
                .andExpect(jsonPath("$.data.quantity").isNumber())
                .andExpect(jsonPath("$.data.leverage").value(10))
                .andExpect(jsonPath("$.data.executedPrice").isNumber())
                .andExpect(jsonPath("$.data.margin").isNumber())
                .andExpect(jsonPath("$.data.liquidationPrice").isNumber())
                .andExpect(jsonPath("$.data.realizedPnl").isNumber())
                .andExpect(jsonPath("$.data.profitRate").isNumber())
                .andExpect(jsonPath("$.data.remainingQuantity").isNumber())
                .andExpect(jsonPath("$.data.remainingMargin").isNumber())
                .andExpect(jsonPath("$.data.orderStatus").value("EXECUTED"))
                .andExpect(jsonPath("$.data.positionStatus").value("OPEN"));
    }

    @Test
    void 인증된_사용자는_closeAll로_열린_포지션을_전량_종료한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/simulations/{simulationId}/positions/close-all", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.orderId").isNumber())
                .andExpect(jsonPath("$.data.positionId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.side").value("SELL"))
                .andExpect(jsonPath("$.data.positionSide").value("LONG"))
                .andExpect(jsonPath("$.data.quantity").isNumber())
                .andExpect(jsonPath("$.data.leverage").value(10))
                .andExpect(jsonPath("$.data.executedPrice").isNumber())
                .andExpect(jsonPath("$.data.margin").isNumber())
                .andExpect(jsonPath("$.data.liquidationPrice").value(nullValue()))
                .andExpect(jsonPath("$.data.realizedPnl").isNumber())
                .andExpect(jsonPath("$.data.profitRate").isNumber())
                .andExpect(jsonPath("$.data.remainingQuantity").value(0))
                .andExpect(jsonPath("$.data.remainingMargin").value(0))
                .andExpect(jsonPath("$.data.orderStatus").value("EXECUTED"))
                .andExpect(jsonPath("$.data.positionStatus").value("CLOSED"));
    }

    @Test
    void 열린_포지션이_없으면_closeAll은_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/positions/close-all", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("정리할 열린 포지션이 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void simulation이_없으면_시장가_주문은_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("진행 중인 시뮬레이션이 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 종료된_simulation에서는_시장가_주문을_생성할_수_없다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 10
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("이미 종료된 시뮬레이션입니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 지원하지_않는_레버리지이면_400을_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "BUY",
                                  "margin": 1000,
                                  "leverage": 3
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("지원하지 않는 레버리지입니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    private Long createSimulation(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("simulationId").asLong();
    }

    private String signupAndExtractToken(String username, String password, String nickname) throws Exception {
        SignupRequest request = new SignupRequest(username, password, nickname);
        MvcResult result = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String closePrice) {
        candleRepository.save(Candle.create(
                asset,
                "1m",
                openTime,
                openTime.plusSeconds(59),
                price(closePrice),
                price("101.00000000"),
                price("99.00000000"),
                price(closePrice),
                price("10.00000000"),
                price("1000.00000000")
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private String uniqueUsername() {
        return "user_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String idempotencyKey() {
        return UUID.randomUUID().toString();
    }
}
