package com.linkforge.controller;

import com.linkforge.exception.ExpiredUrlException;
import com.linkforge.exception.InactiveUrlException;
import com.linkforge.exception.ResourceNotFoundException;
import com.linkforge.service.UrlService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RedirectController.class)
@AutoConfigureMockMvc(addFilters = false)
class RedirectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UrlService urlService;

    @MockitoBean
    private com.linkforge.security.JwtService jwtService;

    @MockitoBean
    private com.linkforge.service.RateLimitService rateLimitService;

    @Test
    void shouldRedirectWithFoundStatus() throws Exception {
        when(urlService.resolveRedirectUrl("aB92xK"))
                .thenReturn("https://example.com/products/electronics");

        mockMvc.perform(get("/aB92xK"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION, "https://example.com/products/electronics"));
    }

    @Test
    void shouldReturnNotFoundForUnknownShortCode() throws Exception {
        when(urlService.resolveRedirectUrl("unknown1"))
                .thenThrow(new ResourceNotFoundException("Short URL not found for code: unknown1"));

        mockMvc.perform(get("/unknown1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturnGoneForExpiredUrl() throws Exception {
        when(urlService.resolveRedirectUrl("exp123"))
                .thenThrow(new ExpiredUrlException("Short URL has expired: exp123"));

        mockMvc.perform(get("/exp123"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }

    @Test
    void shouldReturnGoneForInactiveUrl() throws Exception {
        when(urlService.resolveRedirectUrl("off123"))
                .thenThrow(new InactiveUrlException("Short URL is inactive: off123"));

        mockMvc.perform(get("/off123"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.status").value(410));
    }
}
