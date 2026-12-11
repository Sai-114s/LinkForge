package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.CachedUrl;
import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.dto.UpdateUrlRequest;
import com.linkforge.dto.UrlDetailsResponse;
import com.linkforge.entity.Url;
import com.linkforge.exception.ExpiredUrlException;
import com.linkforge.exception.InactiveUrlException;
import com.linkforge.exception.InvalidUrlException;
import com.linkforge.exception.ResourceNotFoundException;
import com.linkforge.exception.ShortCodeGenerationException;
import com.linkforge.repository.UrlRepository;
import com.linkforge.util.ShortCodeGenerator;
import com.linkforge.util.UrlValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Service handling URL shortening, cache-aside redirection resolution, updates, and lookup.
 */
@Service
public class UrlService {

    private static final Logger log = LoggerFactory.getLogger(UrlService.class);
    static final int MAX_COLLISION_RETRIES = 5;

    private final UrlRepository urlRepository;
    private final ShortCodeGenerator shortCodeGenerator;
    private final UrlValidator urlValidator;
    private final UrlCacheService urlCacheService;
    private final LinkForgeProperties properties;
    private final Clock clock;

    @Autowired
    public UrlService(
            UrlRepository urlRepository,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidator urlValidator,
            UrlCacheService urlCacheService,
            LinkForgeProperties properties
    ) {
        this(urlRepository, shortCodeGenerator, urlValidator, urlCacheService, properties, Clock.systemDefaultZone());
    }

    UrlService(
            UrlRepository urlRepository,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidator urlValidator,
            UrlCacheService urlCacheService,
            LinkForgeProperties properties,
            Clock clock
    ) {
        this.urlRepository = urlRepository;
        this.shortCodeGenerator = shortCodeGenerator;
        this.urlValidator = urlValidator;
        this.urlCacheService = urlCacheService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Validates the submitted URL, generates a unique Base62 short code with bounded
     * collision retries backed by the database unique constraint, and persists the mapping.
     *
     * @param request creation payload containing the target URL and optional expiration
     * @return created short URL details
     */
    public CreateUrlResponse createShortUrl(CreateUrlRequest request) {
        if (request == null) {
            throw new InvalidUrlException("Request body must not be null");
        }

        String normalizedUrl = urlValidator.validateAndNormalize(request.originalUrl());
        LocalDateTime expiresAt = request.expiresAt();
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now(clock))) {
            throw new InvalidUrlException("Expiration date must be in the future");
        }

        DataIntegrityViolationException lastCollision = null;
        for (int attempt = 1; attempt <= MAX_COLLISION_RETRIES; attempt++) {
            String shortCode = shortCodeGenerator.generate();
            Url url = new Url(normalizedUrl, shortCode, expiresAt);
            try {
                Url saved = urlRepository.saveAndFlush(url);
                return new CreateUrlResponse(
                        saved.getShortCode(),
                        buildShortUrl(saved.getShortCode()),
                        saved.getOriginalUrl(),
                        saved.getCreatedAt(),
                        saved.getExpiresAt()
                );
            } catch (DataIntegrityViolationException ex) {
                lastCollision = ex;
                log.warn(
                        "Short code collision encountered on attempt {}/{} for code={}",
                        attempt,
                        MAX_COLLISION_RETRIES,
                        shortCode
                );
            }
        }

        throw new ShortCodeGenerationException(
                "Failed to generate a unique short code after " + MAX_COLLISION_RETRIES + " attempts",
                lastCollision
        );
    }

    /**
     * Resolves an active, non-expired short code using the Redis cache-aside pattern,
     * falling back to PostgreSQL on cache miss or Redis failure, and increments clickCount.
     *
     * @param shortCode Base62 short code
     * @return target original URL
     */
    public String resolveRedirectUrl(String shortCode) {
        Optional<CachedUrl> cachedOpt = urlCacheService.get(shortCode);
        if (cachedOpt.isPresent()) {
            CachedUrl cached = cachedOpt.get();
            if (isExpired(cached.expiresAt())) {
                urlCacheService.evict(shortCode);
                throw new ExpiredUrlException("Short URL has expired: " + shortCode);
            }
            int updatedRows = urlRepository.incrementClickCountByShortCode(shortCode);
            if (updatedRows == 0) {
                urlCacheService.evict(shortCode);
                throw new ResourceNotFoundException("Short URL not found for code: " + shortCode);
            }
            return cached.originalUrl();
        }

        log.debug("Database fallback lookup for shortCode={}", shortCode);
        Url url = findUrlOrThrow(shortCode);

        if (!Boolean.TRUE.equals(url.getActive())) {
            throw new InactiveUrlException("Short URL is inactive: " + shortCode);
        }

        if (isExpired(url.getExpiresAt())) {
            throw new ExpiredUrlException("Short URL has expired: " + shortCode);
        }

        urlCacheService.put(shortCode, url.getOriginalUrl(), url.getExpiresAt());
        urlRepository.incrementClickCountByShortCode(shortCode);
        return url.getOriginalUrl();
    }

    /**
     * Updates a short URL's active status or expiration timestamp and invalidates its Redis cache entry.
     *
     * @param shortCode Base62 short code
     * @param request   update payload
     * @return updated URL metadata
     */
    @Transactional
    public UrlDetailsResponse updateUrl(String shortCode, UpdateUrlRequest request) {
        if (request == null || (request.active() == null
                && request.expiresAt() == null
                && !Boolean.TRUE.equals(request.clearExpiration()))) {
            throw new InvalidUrlException("At least one update field (active, expiresAt, clearExpiration) is required");
        }

        if (request.expiresAt() != null && !request.expiresAt().isAfter(LocalDateTime.now(clock))) {
            throw new InvalidUrlException("Expiration date must be in the future");
        }

        Url url = findUrlOrThrow(shortCode);

        if (request.active() != null) {
            url.setActive(request.active());
        }
        if (Boolean.TRUE.equals(request.clearExpiration())) {
            url.setExpiresAt(null);
        } else if (request.expiresAt() != null) {
            url.setExpiresAt(request.expiresAt());
        }

        Url updated = urlRepository.saveAndFlush(url);
        evictAfterCommit(shortCode);
        log.info("Scheduled cache invalidation after updating shortCode={} (active={}, expiresAt={})",
                shortCode, updated.getActive(), updated.getExpiresAt());

        return toDetailsResponse(updated);
    }

    private void evictAfterCommit(String shortCode) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    urlCacheService.evict(shortCode);
                }
            });
        } else {
            urlCacheService.evict(shortCode);
        }
    }

    /**
     * Retrieves metadata and click statistics for an existing short URL.
     *
     * @param shortCode Base62 short code
     * @return URL metadata response DTO
     */
    @Transactional(readOnly = true)
    public UrlDetailsResponse getUrlDetails(String shortCode) {
        return toDetailsResponse(findUrlOrThrow(shortCode));
    }

    private Url findUrlOrThrow(String shortCode) {
        return urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ResourceNotFoundException("Short URL not found for code: " + shortCode));
    }

    private boolean isExpired(LocalDateTime expiresAt) {
        return expiresAt != null && !expiresAt.isAfter(LocalDateTime.now(clock));
    }

    private UrlDetailsResponse toDetailsResponse(Url url) {
        return new UrlDetailsResponse(
                url.getShortCode(),
                buildShortUrl(url.getShortCode()),
                url.getOriginalUrl(),
                url.getCreatedAt(),
                url.getExpiresAt(),
                url.getClickCount(),
                url.getActive()
        );
    }

    private String buildShortUrl(String shortCode) {
        String baseUrl = properties.baseUrl().trim();
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/" + shortCode;
    }
}
