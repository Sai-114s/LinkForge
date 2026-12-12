package com.linkforge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linkforge.dto.CachedUrl;
import com.linkforge.service.UrlCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Optional;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UrlOwnershipIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private UrlCacheService urlCacheService;

    private String registerAndGetToken(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "email": "%s",
                                  "password": "StrongPassword123!"
                                }
                                """.formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void shouldEnforceUserOwnershipAcrossListReadUpdateDeleteAnalyticsAndAllowPublicRedirectWithCache()
            throws Exception {
        String tokenA = registerAndGetToken("Alice", "alice-own@example.com");
        String tokenB = registerAndGetToken("Bob", "bob-own@example.com");

        // User A creates a short URL
        MvcResult createA = mockMvc.perform(post("/api/v1/urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/alice-page"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String codeA = objectMapper.readTree(createA.getResponse().getContentAsString()).get("shortCode").asText();

        // User B creates a short URL
        MvcResult createB = mockMvc.perform(post("/api/v1/urls")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/bob-page"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String codeB = objectMapper.readTree(createB.getResponse().getContentAsString()).get("shortCode").asText();

        // User A lists only Alice's URLs
        mockMvc.perform(get("/api/v1/urls?page=0&size=10&search=alice")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].shortCode").value(codeA));

        // Cross-user access: User B cannot view, edit, delete, or view analytics of User A's URL
        mockMvc.perform(get("/api/v1/urls/" + codeA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/urls/" + codeA + "/analytics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/urls/" + codeA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "active": false
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/urls/" + codeA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Public redirect without authentication works (cache miss -> DB -> cache put)
        mockMvc.perform(get("/" + codeA))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "https://example.com/alice-page"));
        verify(urlCacheService).put(codeA, "https://example.com/alice-page", null);

        // Simulated Redis cache hit on public redirect
        doReturn(Optional.of(new CachedUrl("https://example.com/alice-page", null)))
                .when(urlCacheService).get(codeA);
        mockMvc.perform(get("/" + codeA))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "https://example.com/alice-page"));

        // User A sees 2 clicks in analytics
        mockMvc.perform(get("/api/v1/urls/" + codeA + "/analytics")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalClicks").value(2));

        // User B can delete User B's own URL and Redis cache is evicted
        mockMvc.perform(delete("/api/v1/urls/" + codeB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNoContent());
        verify(urlCacheService).evict(codeB);

        mockMvc.perform(get("/api/v1/urls/" + codeB)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isNotFound());
    }
}
