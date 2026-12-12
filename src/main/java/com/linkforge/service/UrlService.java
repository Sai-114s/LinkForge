package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.CachedUrl;
import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.dto.DailyClickCount;
import com.linkforge.dto.UpdateUrlRequest;
import com.linkforge.dto.UrlAnalyticsResponse;
import com.linkforge.dto.UrlDetailsResponse;
import com.linkforge.entity.ClickEvent;
import com.linkforge.entity.Url;
import com.linkforge.entity.User;
import com.linkforge.exception.ExpiredUrlException;
import com.linkforge.exception.InactiveUrlException;
import com.linkforge.exception.InvalidUrlException;
import com.linkforge.exception.ResourceNotFoundException;
import com.linkforge.exception.ShortCodeGenerationException;
import com.linkforge.repository.ClickEventRepository;
import com.linkforge.repository.UrlRepository;
import com.linkforge.repository.UserRepository;
import com.linkforge.util.ShortCodeGenerator;
import com.linkforge.util.UrlValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Service handling URL shortening, owner-scoped management, cache-aside redirection, and analytics.
 */
@Service
public class UrlService {

    private static final Logger log = LoggerFactory.getLogger(UrlService.class);
    static final int MAX_COLLISION_RETRIES = 5;

    private final UrlRepository urlRepository;
    private final ClickEventRepository clickEventRepository;
    private final UserRepository userRepository;
    private final ShortCodeGenerator shortCodeGenerator;
    private final UrlValidator urlValidator;
    private final UrlCacheService urlCacheService;
    private final LinkForgeProperties properties;
    private final Clock clock;

    @Autowired
    public UrlService(
            UrlRepository urlRepository,
            ClickEventRepository clickEventRepository,
            UserRepository userRepository,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidator urlValidator,
            UrlCacheService urlCacheService,
            LinkForgeProperties properties
    ) {
        this(
                urlRepository,
                clickEventRepository,
                userRepository,
                shortCodeGenerator,
                urlValidator,
                urlCacheService,
                properties,
                Clock.systemDefaultZone()
        );
    }

    UrlService(
            UrlRepository urlRepository,
            ClickEventRepository clickEventRepository,
            UserRepository userRepository,
            ShortCodeGenerator shortCodeGenerator,
            UrlValidator urlValidator,
            UrlCacheService urlCacheService,
            LinkForgeProperties properties,
            Clock clock
    ) {
        this.urlRepository = urlRepository;
        this.clickEventRepository = clickEventRepository;
        this.userRepository = userRepository;
        this.shortCodeGenerator = shortCodeGenerator;
        this.urlValidator = urlValidator;
        this.urlCacheService = urlCacheService;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Validates the submitted URL, binds ownership to the authenticated user,
     * generates a unique Base62 short code with bounded collision retries, and persists the mapping.
     */
    public CreateUrlResponse createShortUrl(CreateUrlRequest request, Long userId) {
        if (request == null) {
            throw new InvalidUrlException("Request body must not be null");
        }

        String normalizedUrl = urlValidator.validateAndNormalize(request.originalUrl());
        LocalDateTime expiresAt = request.expiresAt();
        if (expiresAt != null && !expiresAt.isAfter(LocalDateTime.now(clock))) {
            throw new InvalidUrlException("Expiration date must be in the future");
        }

        User owner = userRepository.getReferenceById(userId);
        DataIntegrityViolationException lastCollision = null;
        for (int attempt = 1; attempt <= MAX_COLLISION_RETRIES; attempt++) {
            String shortCode = shortCodeGenerator.generate();
            Url url = new Url(normalizedUrl, shortCode, expiresAt);
            url.setUser(owner);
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
     * Lists paginated URLs owned by the authenticated user, with optional search filter.
     */
    @Transactional(readOnly = true)
    public Page<UrlDetailsResponse> listUserUrls(Long userId, String search, Pageable pageable) {
        Page<Url> page = (search != null && !search.isBlank())
                ? urlRepository.findByUserIdAndSearch(userId, search.trim(), pageable)
                : urlRepository.findByUserId(userId, pageable);
        return page.map(this::toDetailsResponse);
    }

    /**
     * Resolves an active, non-expired short code publicly using the Redis cache-aside pattern,
     * falling back to PostgreSQL on cache miss or Redis failure, and records click metrics.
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
            Url urlRef = findUrlOrThrow(shortCode);
            recordClickEvent(urlRef, shortCode);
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
        recordClickEvent(url, shortCode);
        return url.getOriginalUrl();
    }

    /**
     * Updates a short URL owned by the authenticated user and invalidates its Redis cache entry.
     */
    @Transactional
    public UrlDetailsResponse updateUrl(String shortCode, UpdateUrlRequest request, Long userId) {
        if (request == null || (request.active() == null
                && request.expiresAt() == null
                && !Boolean.TRUE.equals(request.clearExpiration()))) {
            throw new InvalidUrlException("At least one update field (active, expiresAt, clearExpiration) is required");
        }

        if (request.expiresAt() != null && !request.expiresAt().isAfter(LocalDateTime.now(clock))) {
            throw new InvalidUrlException("Expiration date must be in the future");
        }

        Url url = findOwnedUrlOrThrow(shortCode, userId);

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

    /**
     * Deletes a short URL owned by the authenticated user along with its click events,
     * and evicts its Redis cache entry after commit.
     */
    @Transactional
    public void deleteUrl(String shortCode, Long userId) {
        Url url = findOwnedUrlOrThrow(shortCode, userId);
        clickEventRepository.deleteByUrlId(url.getId());
        urlRepository.delete(url);
        evictAfterCommit(shortCode);
        log.info("Deleted shortCode={} for userId={}", shortCode, userId);
    }

    /**
     * Retrieves metadata and click statistics for an owned short URL.
     */
    @Transactional(readOnly = true)
    public UrlDetailsResponse getUrlDetails(String shortCode, Long userId) {
        return toDetailsResponse(findOwnedUrlOrThrow(shortCode, userId));
    }

    /**
     * Retrieves click analytics and daily click breakdown for an owned short URL.
     */
    @Transactional(readOnly = true)
    public UrlAnalyticsResponse getUrlAnalytics(String shortCode, Long userId, int days) {
        Url url = findOwnedUrlOrThrow(shortCode, userId);
        int boundedDays = Math.min(Math.max(days, 1), 365);
        LocalDateTime since = LocalDate.now(clock).minusDays(boundedDays - 1L).atStartOfDay();

        LocalDateTime lastClickedAt = clickEventRepository.findLastClickedAtByShortCode(shortCode).orElse(null);
        List<DailyClickCount> dailyClicks = clickEventRepository.findDailyClicksSince(shortCode, since).stream()
                .map(row -> new DailyClickCount((LocalDate) row[0], ((Number) row[1]).longValue()))
                .toList();

        return new UrlAnalyticsResponse(
                url.getShortCode(),
                buildShortUrl(url.getShortCode()),
                url.getOriginalUrl(),
                url.getClickCount(),
                url.getCreatedAt(),
                lastClickedAt,
                dailyClicks
        );
    }

    private Url findOwnedUrlOrThrow(String shortCode, Long userId) {
        Url url = findUrlOrThrow(shortCode);
        if (url.getUser() == null || !url.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("You do not have permission to access this short URL");
        }
        return url;
    }

    private Url findUrlOrThrow(String shortCode) {
        return urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ResourceNotFoundException("Short URL not found for code: " + shortCode));
    }

    private void recordClickEvent(Url url, String shortCode) {
        ClickEvent event = new ClickEvent(url, shortCode);
        event.setClickedAt(LocalDateTime.now(clock));
        clickEventRepository.save(event);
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
