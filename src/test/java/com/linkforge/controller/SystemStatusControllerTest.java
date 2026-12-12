package com.linkforge.controller;

import com.linkforge.dto.SystemStatusResponse;
import com.linkforge.service.SystemStatusService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SystemStatusController.class)
@AutoConfigureMockMvc(addFilters = false)
class SystemStatusControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SystemStatusService systemStatusService;

    @MockitoBean
    private com.linkforge.security.JwtService jwtService;

    @MockitoBean
    private com.linkforge.service.RateLimitService rateLimitService;

    @Test
    void shouldReturnSystemStatus() throws Exception {
        when(systemStatusService.getStatus()).thenReturn(
                new SystemStatusResponse("linkforge", "UP", "http://localhost:8080", LocalDateTime.now())
        );

        mockMvc.perform(get("/api/v1/system/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application").value("linkforge"))
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.baseUrl").value("http://localhost:8080"));
    }
}
