package com.goldenhamster.whatif.controller;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.dto.simulation.request.SimulationPlaybackSpeedRequest;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCandlesResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationTradingResponse;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.service.SimulationService;
import com.goldenhamster.whatif.service.SimulationStreamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RequiredArgsConstructor
@RequestMapping("/api/simulations")
@RestController
public class SimulationController {

    private final SimulationService simulationService;
    private final SimulationStreamService simulationStreamService;

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<SimulationResponse>> getMySimulation(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationResponse response = simulationService.getMySimulation(authUser.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/me/candles")
    public ResponseEntity<ApiResponse<SimulationCandlesResponse>> getMySimulationCandles(
            @AuthenticationPrincipal AuthUser authUser,
            @RequestParam(defaultValue = "1m") String timeframe,
            @RequestParam(defaultValue = "100") int limit
    ) {
        SimulationCandlesResponse response = simulationService.getMySimulationCandles(authUser.id(), timeframe, limit);
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping("/me/trading")
    public ResponseEntity<ApiResponse<SimulationTradingResponse>> getMySimulationTrading(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationTradingResponse response = simulationService.getMySimulationTrading(authUser.id());
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @GetMapping(value = "/me/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamMySimulation(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        return simulationStreamService.streamMySimulation(authUser.id());
    }

    @PatchMapping("/me/playback-speed")
    public ResponseEntity<ApiResponse<Void>> changeMySimulationPlaybackSpeed(
            @AuthenticationPrincipal AuthUser authUser,
            @Valid @RequestBody SimulationPlaybackSpeedRequest request
    ) {
        simulationStreamService.changePlaybackSpeed(authUser.id(), request.speed());
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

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
