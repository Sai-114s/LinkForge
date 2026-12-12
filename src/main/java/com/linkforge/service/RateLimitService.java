package com.linkforge.service;

import com.linkforge.config.RateLimitProperties;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.Refill;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Distributed rate limiter backed by the existing Redis connection via an atomic Lua script,
 * with automatic Bucket4j in-memory fallback if Redis is unavailable.
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);
    private static final String KEY_PREFIX = "linkforge:ratelimit:";

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>(
            """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            local ttl = redis.call('PTTL', KEYS[1])
            return {current, ttl}
            """,
            List.class
    );

    private final StringRedisTemplate stringRedisTemplate;
    private final RateLimitProperties properties;
    private final Map<String, Bucket> fallbackBuckets = new ConcurrentHashMap<>();

    public RateLimitService(
            StringRedisTemplate stringRedisTemplate,
            RateLimitProperties properties
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.properties = properties;
    }

    public boolean isEnabled() {
        return properties.enabled();
    }

    public RateLimitResult tryConsumeRegister(String clientIp) {
        return tryConsume(
                "register:" + clientIp,
                properties.registerCapacity(),
                properties.registerWindow()
        );
    }

    public RateLimitResult tryConsumeLogin(String clientIp) {
        return tryConsume(
                "login:" + clientIp,
                properties.loginCapacity(),
                properties.loginWindow()
        );
    }

    public RateLimitResult tryConsumeUrlCreate(Long userId) {
        return tryConsume(
                "create-url:" + userId,
                properties.urlCreateCapacity(),
                properties.urlCreateWindow()
        );
    }

    RateLimitResult tryConsume(String bucketKey, long capacity, Duration window) {
        if (!properties.enabled()) {
            return new RateLimitResult(true, 0);
        }

        String redisKey = KEY_PREFIX + bucketKey;
        try {
            @SuppressWarnings("unchecked")
            List<Object> result = stringRedisTemplate.execute(
                    RATE_LIMIT_SCRIPT,
                    List.of(redisKey),
                    String.valueOf(window.toMillis())
            );
            if (result != null && result.size() >= 2) {
                long count = ((Number) result.get(0)).longValue();
                long ttlMs = ((Number) result.get(1)).longValue();
                if (count <= capacity) {
                    return new RateLimitResult(true, 0);
                }
                long retryAfterSec = Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(Math.max(ttlMs, 1000L)));
                return new RateLimitResult(false, retryAfterSec);
            }
        } catch (RuntimeException ex) {
            log.warn("Redis rate-limit check failed for key={}; falling back to in-memory Bucket4j: {}",
                    bucketKey, ex.getMessage());
        }

        return tryConsumeInMemory(bucketKey, capacity, window);
    }

    private RateLimitResult tryConsumeInMemory(String bucketKey, long capacity, Duration window) {
        Bucket bucket = fallbackBuckets.computeIfAbsent(bucketKey, k ->
                Bucket.builder()
                        .addLimit(Bandwidth.classic(capacity, Refill.intervally(capacity, window)))
                        .build()
        );
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return new RateLimitResult(true, 0);
        }
        long retryAfterSec = Math.max(1L, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
        return new RateLimitResult(false, retryAfterSec);
    }

    public record RateLimitResult(boolean allowed, long retryAfterSeconds) {
    }
}
