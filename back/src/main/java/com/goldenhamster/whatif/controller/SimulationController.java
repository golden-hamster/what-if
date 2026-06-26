package com.goldenhamster.whatif.controller;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.dto.ai.response.AiSummaryResponse;
import com.goldenhamster.whatif.dto.simulation.request.SimulationAdvanceRequest;
import com.goldenhamster.whatif.dto.simulation.response.SimulationAdvanceResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationDetailResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationFinishResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationHistoryCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationListResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationStatsResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationTradingResponse;
import com.goldenhamster.whatif.entity.IdempotencyOperation;
import com.goldenhamster.whatif.idempotency.Idempotent;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.service.AiSummaryGenerateService;
import com.goldenhamster.whatif.service.AiSummaryService;
import com.goldenhamster.whatif.service.SimulationService;
import com.goldenhamster.whatif.service.SimulationStatsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RequestMapping("/api/simulations")
@RestController
public class SimulationController {

    private final SimulationService simulationService;
    private final SimulationStatsService simulationStatsService;
    private final AiSummaryService aiSummaryService;
    private final AiSummaryGenerateService aiSummaryGenerateService;

    @GetMapping("/me/active")
    public ResponseEntity<ApiResponse<SimulationResponse>> getActiveSimulation(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationResponse response = simulationService.getActiveSimulationByUserId(authUser.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<SimulationListResponse>> getSimulations(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationListResponse response = simulationService.findSimulationsByUserId(authUser.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping(value = "/{simulationId}/candles", params = "!timeframe")
    public ResponseEntity<ApiResponse<SimulationCandlesResponse>> getSimulationCandles(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        SimulationCandlesResponse response = simulationService.getSimulationCandlesById(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{simulationId}/trading")
    public ResponseEntity<ApiResponse<SimulationTradingResponse>> getSimulationTrading(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        SimulationTradingResponse response = simulationService.getSimulationTradingById(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{simulationId}/stats")
    public ResponseEntity<ApiResponse<SimulationStatsResponse>> getSimulationStats(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        SimulationStatsResponse response = simulationStatsService.getStats(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{simulationId}/ai-summary")
    public ResponseEntity<ApiResponse<AiSummaryResponse>> getAiSummary(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        AiSummaryResponse response = aiSummaryService.getSummary(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/{simulationId}/ai-summary/generate")
    public ResponseEntity<ApiResponse<AiSummaryResponse>> generateAiSummary(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        AiSummaryResponse response = aiSummaryGenerateService.generateSummary(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping(value = "/{simulationId}/candles", params = "timeframe")
    public ResponseEntity<ApiResponse<SimulationHistoryCandlesResponse>> getSimulationHistoryCandles(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId,
            @RequestParam String timeframe
    ) {
        SimulationHistoryCandlesResponse response = simulationService.getSimulationCandlesById(
                authUser.id(),
                simulationId,
                timeframe
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/{simulationId}")
    public ResponseEntity<ApiResponse<SimulationDetailResponse>> getSimulation(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        SimulationDetailResponse response = simulationService.getSimulationById(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @Idempotent(operation = IdempotencyOperation.ADVANCE_SIMULATION)
    @PostMapping("/{simulationId}/advance")
    public ResponseEntity<ApiResponse<SimulationAdvanceResponse>> advanceSimulation(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId,
            @Valid @RequestBody SimulationAdvanceRequest request
    ) {
        SimulationAdvanceResponse response = simulationService.advanceSimulationById(
                authUser.id(),
                simulationId,
                request.count()
        );
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @Idempotent(operation = IdempotencyOperation.FINISH_SIMULATION)
    @PostMapping("/{simulationId}/finish")
    public ResponseEntity<ApiResponse<SimulationFinishResponse>> finishSimulation(
            @AuthenticationPrincipal AuthUser authUser,
            @PathVariable Long simulationId
    ) {
        SimulationFinishResponse response = simulationService.finishSimulationById(authUser.id(), simulationId);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @Idempotent(operation = IdempotencyOperation.CREATE_SIMULATION)
    @PostMapping
    public ResponseEntity<ApiResponse<SimulationResponse>> createSimulation(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationResponse response = simulationService.createSimulation(authUser.id());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }
}
