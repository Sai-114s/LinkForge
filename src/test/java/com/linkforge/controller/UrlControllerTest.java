package com.linkforge.controller;

import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.dto.UpdateUrlRequest;
import com.linkforge.dto.UrlDetailsResponse;
import com.linkforge.exception.InvalidUrlException;
import com.linkforge.exception.ResourceNotFoundException;
import com.linkforge.exception.ShortCodeGenerationException;
import com.linkforge.service.UrlService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UrlController.class)
class UrlControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UrlService urlService;

    @Test
    void shouldReturnCreatedShortUrl() throws Exception {
        CreateUrlResponse response = new CreateUrlResponse(
                "aB92xK",
                "https://linkforge.example/aB92xK",
                "https://example.com/products/electronics",
                LocalDateTime.of(2026, 12, 10, 12, 0),
                null
        );
        when(urlService.createShortUrl(any(CreateUrlRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/products/electronics"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("aB92xK"))
                .andExpect(jsonPath("$.shortUrl").value("https://linkforge.example/aB92xK"))
                .andExpect(jsonPath("$.originalUrl").value("https://example.com/products/electronics"))
                .andExpect(jsonPath("$.expiresAt").doesNotExist());
    }

    @Test
    void shouldReturnBadRequestWhenUrlIsEmpty() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": ""
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.validationErrors.originalUrl").exists());
    }

    @Test
    void shouldReturnBadRequestWhenServiceRejectsInvalidUrl() throws Exception {
        when(urlService.createShortUrl(any(CreateUrlRequest.class)))
                .thenThrow(new InvalidUrlException("Only HTTP and HTTPS URLs are allowed"));

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "javascript:alert(1)"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Only HTTP and HTTPS URLs are allowed"));
    }

    @Test
    void shouldReturnInternalServerErrorWhenShortCodeGenerationFails() throws Exception {
        when(urlService.createShortUrl(any(CreateUrlRequest.class)))
                .thenThrow(new ShortCodeGenerationException("Failed to generate a unique short code"));

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "originalUrl": "https://example.com/item"
                                }
                                """))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500));
    }

    @Test
    void shouldReturnUrlDetails() throws Exception {
        UrlDetailsResponse details = new UrlDetailsResponse(
                "aB92xK",
                "https://linkforge.example/aB92xK",
                "https://example.com/products/electronics",
                LocalDateTime.of(2026, 12, 10, 12, 0),
                null,
                7L,
                true
        );
        when(urlService.getUrlDetails("aB92xK")).thenReturn(details);

        mockMvc.perform(get("/api/v1/urls/aB92xK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("aB92xK"))
                .andExpect(jsonPath("$.originalUrl").value("https://example.com/products/electronics"))
                .andExpect(jsonPath("$.clickCount").value(7))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void shouldReturnNotFoundForUnknownDetailsLookup() throws Exception {
        when(urlService.getUrlDetails("unknown"))
                .thenThrow(new ResourceNotFoundException("Short URL not found for code: unknown"));

        mockMvc.perform(get("/api/v1/urls/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldUpdateUrlStatusAndReturnUpdatedDetails() throws Exception {
        UrlDetailsResponse updated = new UrlDetailsResponse(
                "aB92xK",
                "https://linkforge.example/aB92xK",
                "https://example.com/products/electronics",
                LocalDateTime.of(2026, 12, 10, 12, 0),
                null,
                7L,
                false
        );
        when(urlService.updateUrl(eq("aB92xK"), any(UpdateUrlRequest.class))).thenReturn(updated);

        mockMvc.perform(patch("/api/v1/urls/aB92xK")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "active": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("aB92xK"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void shouldReturnUnsupportedMediaTypeForNonJsonPost() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("https://example.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.status").value(415));
    }
}
