package com.goldenhamster.whatif.controller;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.dto.order.request.LimitOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.request.MarketOrderCreateRequest;
import com.goldenhamster.whatif.dto.order.response.LimitOrderResponse;
import com.goldenhamster.whatif.dto.order.response.MarketOrderResponse;
import com.goldenhamster.whatif.entity.IdempotencyOperation;
import com.goldenhamster.whatif.idempotency.Idempotent;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RequestMapping("/api/simulations/{simulationId}")
@RestController
public class OrderController {

    private final OrderService orderService;

    @Idempotent(operation = IdempotencyOperation.CREATE_MARKET_ORDER)
    @PostMapping("/orders/market")
    public ResponseEntity<ApiResponse<MarketOrderResponse>> createMarketOrder(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable("simulationId") Long simulationId,
            @Valid @RequestBody MarketOrderCreateRequest request
    ) {
        MarketOrderResponse response = orderService.createMarketOrder(authUser.id(), simulationId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }

    @Idempotent(operation = IdempotencyOperation.CREATE_LIMIT_ORDER)
    @PostMapping("/orders/limit")
    public ResponseEntity<ApiResponse<LimitOrderResponse>> createLimitOrder(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable("simulationId") Long simulationId,
            @Valid @RequestBody LimitOrderCreateRequest request
    ) {
        LimitOrderResponse response = orderService.createLimitOrder(authUser.id(), simulationId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }

    @Idempotent(operation = IdempotencyOperation.CANCEL_LIMIT_ORDER)
    @PostMapping("/orders/{orderId}/cancel")
    public ResponseEntity<ApiResponse<LimitOrderResponse>> cancelLimitOrder(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable("simulationId") Long simulationId,
            @PathVariable("orderId") Long orderId
    ) {
        LimitOrderResponse response = orderService.cancelLimitOrder(authUser.id(), simulationId, orderId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @Idempotent(operation = IdempotencyOperation.CLOSE_ALL_POSITION)
    @PostMapping("/positions/close-all")
    public ResponseEntity<ApiResponse<MarketOrderResponse>> closeAllMarketPosition(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable("simulationId") Long simulationId
    ) {
        MarketOrderResponse response = orderService.closeAllPosition(authUser.id(), simulationId);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }
}
