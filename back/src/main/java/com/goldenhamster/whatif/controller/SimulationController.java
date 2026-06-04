package com.goldenhamster.whatif.controller;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationCreateResponse;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.service.SimulationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RequestMapping("/api/simulations")
@RestController
public class SimulationController {

    private final SimulationService simulationService;

    @PostMapping
    public ResponseEntity<ApiResponse<SimulationCreateResponse>> createSimulation(
            @AuthenticationPrincipal AuthUser authUser
    ) {
        SimulationCreateResponse response = simulationService.createSimulation(authUser.id());
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.created(response));
    }
}
