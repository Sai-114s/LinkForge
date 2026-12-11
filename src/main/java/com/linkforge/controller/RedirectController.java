package com.linkforge.controller;

import com.linkforge.dto.ApiErrorResponse;
import com.linkforge.service.UrlService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Thin REST controller handling HTTP 302 redirection for short codes.
 */
@RestController
@Tag(name = "Redirection", description = "Short URL redirection endpoint")
public class RedirectController {

    private final UrlService urlService;

    public RedirectController(UrlService urlService) {
        this.urlService = urlService;
    }

    @GetMapping("/{shortCode:[a-zA-Z0-9]+}")
    @Operation(
            summary = "Redirect to original URL",
            description = "Resolves an active, non-expired short code, increments its click count, and returns HTTP 302."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "302",
                    description = "Redirecting to original URL",
                    headers = @Header(name = HttpHeaders.LOCATION, description = "Original target URL")
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "410",
                    description = "Short URL is expired or inactive",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            )
    })
    public ResponseEntity<Void> redirect(
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode
    ) {
        String targetUrl = urlService.resolveRedirectUrl(shortCode);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(targetUrl))
                .build();
    }
}
