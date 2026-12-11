package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.SystemStatusResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Foundational service exposing application metadata and readiness summary.
 */
@Service
public class SystemStatusService {

    private final String applicationName;
    private final LinkForgeProperties properties;

    public SystemStatusService(
            @Value("${spring.application.name:linkforge}") String applicationName,
            LinkForgeProperties properties
    ) {
        this.applicationName = applicationName;
        this.properties = properties;
    }

    public SystemStatusResponse getStatus() {
        return new SystemStatusResponse(
                applicationName,
                "UP",
                properties.baseUrl(),
                LocalDateTime.now()
        );
    }
}
