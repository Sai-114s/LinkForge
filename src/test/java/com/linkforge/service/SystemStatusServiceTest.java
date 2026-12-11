package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.SystemStatusResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class SystemStatusServiceTest {

    @Test
    void shouldReturnUpStatusWithConfiguredBaseUrl() {
        LinkForgeProperties properties = new LinkForgeProperties(
                "https://sho.rt",
                7,
                720,
                Duration.ofHours(24)
        );
        SystemStatusService service = new SystemStatusService("linkforge", properties);

        SystemStatusResponse response = service.getStatus();

        assertThat(response.application()).isEqualTo("linkforge");
        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.baseUrl()).isEqualTo("https://sho.rt");
        assertThat(response.timestamp()).isNotNull();
    }
}
