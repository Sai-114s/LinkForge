package com.linkforge.controller;

import com.linkforge.dto.ApiErrorResponse;
import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.dto.UpdateUrlRequest;
import com.linkforge.dto.UrlDetailsResponse;
import com.linkforge.service.UrlService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller exposing short URL creation and metadata lookup endpoints.
 */
@RestController
@RequestMapping("/api/v1/urls")
@Tag(name = "URLs", description = "Short URL creation and metadata lookup endpoints")
public class UrlController {

    private final UrlService urlService;

    public UrlController(UrlService urlService) {
        this.urlService = urlService;
    }

    @PostMapping
    @Operation(
            summary = "Create a short URL",
            description = "Validates an HTTP/HTTPS URL, generates a unique Base62 short code, and returns the shortened URL."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Short URL created successfully",
                    content = @Content(schema = @Schema(implementation = CreateUrlResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid or malformed URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "Unable to generate a unique short code or unexpected error",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            )
    })
    public ResponseEntity<CreateUrlResponse> createShortUrl(@Valid @RequestBody CreateUrlRequest request) {
        CreateUrlResponse response = urlService.createShortUrl(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{shortCode}")
    @Operation(
            summary = "Get short URL details",
            description = "Retrieves metadata, expiration, active status, and click count for a short code."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Short URL metadata retrieved successfully",
                    content = @Content(schema = @Schema(implementation = UrlDetailsResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            )
    })
    public ResponseEntity<UrlDetailsResponse> getUrlDetails(
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode
    ) {
        return ResponseEntity.ok(urlService.getUrlDetails(shortCode));
    }

    @PatchMapping("/{shortCode}")
    @Operation(
            summary = "Update short URL status or expiration",
            description = "Updates active status or expiration timestamp and invalidates the Redis cache entry."
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Short URL updated successfully",
                    content = @Content(schema = @Schema(implementation = UrlDetailsResponse.class))
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid update payload",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))
            )
    })
    public ResponseEntity<UrlDetailsResponse> updateUrl(
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode,
            @Valid @RequestBody UpdateUrlRequest request
    ) {
        return ResponseEntity.ok(urlService.updateUrl(shortCode, request));
    }
}
