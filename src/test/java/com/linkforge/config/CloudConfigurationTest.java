package com.linkforge.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "REDIS_URL=rediss://default:test-token@demo.upstash.io:6379"
})
@ActiveProfiles("test")
class CloudConfigurationTest {

    @Autowired
    private LettuceConnectionFactory lettuceConnectionFactory;

    @Autowired
    private Environment environment;

    @Test
    void shouldConfigureTlsFromUpstashRedissUrl() {
        assertThat(lettuceConnectionFactory.isUseSsl()).isTrue();
        assertThat(lettuceConnectionFactory.getHostName()).isEqualTo("demo.upstash.io");
        assertThat(lettuceConnectionFactory.getPort()).isEqualTo(6379);
        assertThat(lettuceConnectionFactory.getPassword()).isEqualTo("test-token");
    }

    @Test
    void shouldFallbackServerPortToTenThousand() {
        assertThat(environment.getProperty("server.port")).isEqualTo("10000");
    }
}
