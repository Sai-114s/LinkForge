package com.linkforge.controller;

import com.linkforge.dto.ApiErrorResponse;
import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.dto.UpdateUrlRequest;
import com.linkforge.dto.UrlAnalyticsResponse;
import com.linkforge.dto.UrlDetailsResponse;
import com.linkforge.security.UserPrincipal;
import com.linkforge.service.UrlService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller exposing owner-scoped short URL management and analytics endpoints.
 */
@RestController
@RequestMapping("/api/v1/urls")
@Tag(name = "URLs", description = "Owner-scoped short URL creation, management, and analytics endpoints")
@SecurityRequirement(name = "bearerAuth")
public class UrlController {

    private final UrlService urlService;

    public UrlController(UrlService urlService) {
        this.urlService = urlService;
    }

    @GetMapping
    @Operation(
            summary = "List authenticated user's short URLs",
            description = "Returns a paginated, sortable, and optionally searchable list of short URLs owned by the current user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "URLs retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Page<UrlDetailsResponse>> listUserUrls(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(required = false) String search
    ) {
        int clampedSize = Math.min(Math.max(size, 1), 100);
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampedSize, Sort.by(direction, sortBy));
        return ResponseEntity.ok(urlService.listUserUrls(principal.getId(), search, pageable));
    }

    @PostMapping
    @Operation(
            summary = "Create a short URL",
            description = "Validates an HTTP/HTTPS URL, generates a unique Base62 short code, and binds it to the authenticated user."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Short URL created successfully",
                    content = @Content(schema = @Schema(implementation = CreateUrlResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid or malformed URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<CreateUrlResponse> createShortUrl(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CreateUrlRequest request
    ) {
        CreateUrlResponse response = urlService.createShortUrl(request, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{shortCode}")
    @Operation(
            summary = "Get short URL details",
            description = "Retrieves metadata, expiration, active status, and click count for an owned short code."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Short URL metadata retrieved successfully",
                    content = @Content(schema = @Schema(implementation = UrlDetailsResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Not authorized to access this short URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<UrlDetailsResponse> getUrlDetails(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode
    ) {
        return ResponseEntity.ok(urlService.getUrlDetails(shortCode, principal.getId()));
    }

    @GetMapping("/{shortCode}/analytics")
    @Operation(
            summary = "Get short URL click analytics",
            description = "Returns total click count, creation timestamp, and last clicked timestamp for an owned short code."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Analytics retrieved successfully",
                    content = @Content(schema = @Schema(implementation = UrlAnalyticsResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Not authorized to access this short URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<UrlAnalyticsResponse> getUrlAnalytics(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode,
            @Parameter(description = "Number of days to include in dailyClicks (1-365)", example = "30")
            @RequestParam(defaultValue = "30") int days
    ) {
        return ResponseEntity.ok(urlService.getUrlAnalytics(shortCode, principal.getId(), days));
    }

    @PatchMapping("/{shortCode}")
    @Operation(
            summary = "Update short URL status or expiration",
            description = "Updates active status or expiration timestamp for an owned short URL and invalidates Redis cache."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Short URL updated successfully",
                    content = @Content(schema = @Schema(implementation = UrlDetailsResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid update payload",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Not authorized to modify this short URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<UrlDetailsResponse> updateUrl(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode,
            @Valid @RequestBody UpdateUrlRequest request
    ) {
        return ResponseEntity.ok(urlService.updateUrl(shortCode, request, principal.getId()));
    }

    @DeleteMapping("/{shortCode}")
    @Operation(
            summary = "Delete short URL",
            description = "Deletes an owned short URL and its click events, and invalidates its Redis cache entry."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Short URL deleted successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "Not authorized to delete this short URL",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Short code not found",
                    content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    })
    public ResponseEntity<Void> deleteUrl(
            @AuthenticationPrincipal UserPrincipal principal,
            @Parameter(description = "Base62 short code", example = "aB92xK")
            @PathVariable String shortCode
    ) {
        urlService.deleteUrl(shortCode, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
