package com.linkforge.controller;

import com.linkforge.dto.SystemStatusResponse;
import com.linkforge.service.SystemStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller exposing foundational service status metadata.
 */
@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "Foundational platform status endpoints")
public class SystemStatusController {

    private final SystemStatusService systemStatusService;

    public SystemStatusController(SystemStatusService systemStatusService) {
        this.systemStatusService = systemStatusService;
    }

    @GetMapping("/status")
    @Operation(summary = "Get service status", description = "Returns foundational LinkForge application status.")
    public ResponseEntity<SystemStatusResponse> getStatus() {
        return ResponseEntity.ok(systemStatusService.getStatus());
    }
}
