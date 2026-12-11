package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.CachedUrl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Redis cache-aside manager for short URL resolution with graceful fallback on Redis failures.
 */
@Service
public class UrlCacheService {

    public static final String KEY_PREFIX = "linkforge:url:";
    private static final Duration DEFAULT_FALLBACK_TTL = Duration.ofHours(1);

    private static final Logger log = LoggerFactory.getLogger(UrlCacheService.class);

    private final RedisTemplate<String, CachedUrl> redisTemplate;
    private final LinkForgeProperties properties;
    private final Clock clock;

    @Autowired
    public UrlCacheService(
            RedisTemplate<String, CachedUrl> redisTemplate,
            LinkForgeProperties properties
    ) {
        this(redisTemplate, properties, Clock.systemDefaultZone());
    }

    UrlCacheService(
            RedisTemplate<String, CachedUrl> redisTemplate,
            LinkForgeProperties properties,
            Clock clock
    ) {
        this.redisTemplate = redisTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Looks up a cached short URL in Redis. Returns empty on cache miss, disabled cache,
     * expired entry, or Redis failure so the caller can fall back to PostgreSQL.
     */
    public Optional<CachedUrl> get(String shortCode) {
        if (!properties.cacheEnabled()) {
            return Optional.empty();
        }

        String key = buildKey(shortCode);
        try {
            CachedUrl cached = redisTemplate.opsForValue().get(key);
            if (cached == null) {
                log.debug("Redis cache MISS for shortCode={}", shortCode);
                return Optional.empty();
            }

            if (cached.expiresAt() != null && !cached.expiresAt().isAfter(LocalDateTime.now(clock))) {
                log.debug("Redis cache entry expired for shortCode={}; evicting stale entry", shortCode);
                evict(shortCode);
                return Optional.empty();
            }

            log.debug("Redis cache HIT for shortCode={}", shortCode);
            return Optional.of(cached);
        } catch (RuntimeException ex) {
            log.warn(
                    "Redis lookup failed for shortCode={}; falling back to PostgreSQL: {}",
                    shortCode,
                    ex.getMessage()
            );
            log.debug("Redis lookup failure details for shortCode={}", shortCode, ex);
            return Optional.empty();
        }
    }

    /**
     * Stores an active, non-expired URL in Redis with a TTL bounded by the configured
     * default (1 hour) and the URL's remaining lifetime.
     */
    public void put(String shortCode, String originalUrl, LocalDateTime expiresAt) {
        if (!properties.cacheEnabled()) {
            return;
        }

        Duration effectiveTtl = computeEffectiveTtl(expiresAt);
        if (effectiveTtl.isZero() || effectiveTtl.isNegative()) {
            log.debug("Skipping Redis cache population for expired shortCode={}", shortCode);
            return;
        }

        String key = buildKey(shortCode);
        try {
            redisTemplate.opsForValue().set(key, new CachedUrl(originalUrl, expiresAt), effectiveTtl);
            log.debug(
                    "Populated Redis cache for shortCode={} with ttlSeconds={}",
                    shortCode,
                    effectiveTtl.toSeconds()
            );
        } catch (RuntimeException ex) {
            log.warn("Redis cache population failed for shortCode={}: {}", shortCode, ex.getMessage());
            log.debug("Redis cache population failure details for shortCode={}", shortCode, ex);
        }
    }

    /**
     * Invalidates a cached short URL entry from Redis.
     */
    public void evict(String shortCode) {
        if (!properties.cacheEnabled()) {
            return;
        }

        String key = buildKey(shortCode);
        try {
            redisTemplate.delete(key);
            log.debug("Evicted Redis cache entry for shortCode={}", shortCode);
        } catch (RuntimeException ex) {
            log.warn("Redis cache invalidation failed for shortCode={}: {}", shortCode, ex.getMessage());
            log.debug("Redis cache invalidation failure details for shortCode={}", shortCode, ex);
        }
    }

    Duration computeEffectiveTtl(LocalDateTime expiresAt) {
        Duration defaultTtl = (properties.cacheTtl() != null
                && !properties.cacheTtl().isZero()
                && !properties.cacheTtl().isNegative())
                ? properties.cacheTtl()
                : DEFAULT_FALLBACK_TTL;

        if (expiresAt == null) {
            return defaultTtl;
        }

        Duration remaining = Duration.between(LocalDateTime.now(clock), expiresAt);
        if (remaining.isZero() || remaining.isNegative()) {
            return Duration.ZERO;
        }

        return remaining.compareTo(defaultTtl) < 0 ? remaining : defaultTtl;
    }

    public static String buildKey(String shortCode) {
        return KEY_PREFIX + shortCode;
    }
}
