package com.linkforge;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linkforge.entity.User;
import com.linkforge.repository.UserRepository;
import com.linkforge.security.JwtService;
import com.linkforge.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "linkforge.rate-limit.enabled=true",
        "linkforge.rate-limit.register-capacity=2",
        "linkforge.rate-limit.login-capacity=2",
        "linkforge.rate-limit.url-create-capacity=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void shouldEnforceRegisterRateLimitPerIp() throws Exception {
        for (int i = 1; i <= 2; i++) {
            mockMvc.perform(post("/api/v1/auth/register")
                            .with(req -> { req.setRemoteAddr("10.0.0.10"); return req; })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "name": "User %d",
                                      "email": "rl-reg-%d@example.com",
                                      "password": "StrongPassword123!"
                                    }
                                    """.formatted(i, i)))
                    .andExpect(status().isCreated());
        }

        mockMvc.perform(post("/api/v1/auth/register")
                        .with(req -> { req.setRemoteAddr("10.0.0.10"); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "User 3",
                                  "email": "rl-reg-3@example.com",
                                  "password": "StrongPassword123!"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"));
    }

    @Test
    void shouldEnforceLoginRateLimitPerIp() throws Exception {
        for (int i = 1; i <= 2; i++) {
            mockMvc.perform(post("/api/v1/auth/login")
                            .with(req -> { req.setRemoteAddr("10.0.0.20"); return req; })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "email": "nonexistent@example.com",
                                      "password": "WrongPassword123!"
                                    }
                                    """))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/v1/auth/login")
                        .with(req -> { req.setRemoteAddr("10.0.0.20"); return req; })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "nonexistent@example.com",
                                  "password": "WrongPassword123!"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void shouldEnforceIndependentUrlCreationRateLimitsPerAuthenticatedUser() throws Exception {
        User userA = userRepository.saveAndFlush(
                new User("User A", "rl-usera@example.com", passwordEncoder.encode("StrongPassword123!"))
        );
        User userB = userRepository.saveAndFlush(
                new User("User B", "rl-userb@example.com", passwordEncoder.encode("StrongPassword123!"))
        );
        String tokenA = jwtService.generateAccessToken(UserPrincipal.from(userA));
        String tokenB = jwtService.generateAccessToken(UserPrincipal.from(userB));

        for (int i = 1; i <= 2; i++) {
            mockMvc.perform(post("/api/v1/urls")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "originalUrl": "https://example.com/a/%d"
                                    }
                                    """.formatted(i)))
                    .andExpect(status().isCreated());
        }

        // User A exceeds limit -> 429
        mockMvc.perform(post("/api/v1/urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/a/3"
                                }
                                """))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429));

        // User B still has independent quota -> 201
        mockMvc.perform(post("/api/v1/urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/b/1"
                                }
                                """))
                .andExpect(status().isCreated());
    }
}
