package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.CachedUrl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrlCacheServiceTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-10T10:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("UTC");

    @Mock
    private RedisTemplate<String, CachedUrl> redisTemplate;

    @Mock
    private ValueOperations<String, CachedUrl> valueOperations;

    private UrlCacheService cacheService;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(FIXED_INSTANT, ZONE);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        LinkForgeProperties properties = new LinkForgeProperties(
                "https://linkforge.example",
                6,
                720,
                Duration.ofHours(1),
                true
        );
        cacheService = new UrlCacheService(redisTemplate, properties, fixedClock);
    }

    @Test
    void shouldReturnCachedUrlOnCacheHit() {
        CachedUrl cached = new CachedUrl("https://example.com/docs", LocalDateTime.now(fixedClock).plusMinutes(30));
        when(valueOperations.get("linkforge:url:aB92xK")).thenReturn(cached);

        Optional<CachedUrl> result = cacheService.get("aB92xK");

        assertThat(result).contains(cached);
    }

    @Test
    void shouldReturnEmptyOnCacheMiss() {
        when(valueOperations.get("linkforge:url:aB92xK")).thenReturn(null);

        Optional<CachedUrl> result = cacheService.get("aB92xK");

        assertThat(result).isEmpty();
    }

    @Test
    void shouldPopulateCacheWithDefaultOneHourTtlWhenNoExpiration() {
        cacheService.put("aB92xK", "https://example.com/docs", null);

        verify(valueOperations).set(
                "linkforge:url:aB92xK",
                new CachedUrl("https://example.com/docs", null),
                Duration.ofHours(1)
        );
    }

    @Test
    void shouldCapCacheTtlSoCacheNeverOutlivesUrlExpiration() {
        LocalDateTime expiresInFifteenMinutes = LocalDateTime.now(fixedClock).plusMinutes(15);

        cacheService.put("aB92xK", "https://example.com/docs", expiresInFifteenMinutes);

        verify(valueOperations).set(
                "linkforge:url:aB92xK",
                new CachedUrl("https://example.com/docs", expiresInFifteenMinutes),
                Duration.ofMinutes(15)
        );
    }

    @Test
    void shouldCapCacheTtlAtOneHourWhenUrlExpiresLaterThanOneHour() {
        LocalDateTime expiresInTwoDays = LocalDateTime.now(fixedClock).plusDays(2);

        cacheService.put("aB92xK", "https://example.com/docs", expiresInTwoDays);

        verify(valueOperations).set(
                "linkforge:url:aB92xK",
                new CachedUrl("https://example.com/docs", expiresInTwoDays),
                Duration.ofHours(1)
        );
    }

    @Test
    void shouldNotCacheAlreadyExpiredUrl() {
        LocalDateTime expired = LocalDateTime.now(fixedClock).minusSeconds(1);

        cacheService.put("aB92xK", "https://example.com/docs", expired);

        verify(valueOperations, never()).set(anyString(), any(), any());
    }

    @Test
    void shouldEvictAndReturnEmptyWhenCachedEntryIsExpired() {
        LocalDateTime expired = LocalDateTime.now(fixedClock).minusSeconds(5);
        when(valueOperations.get("linkforge:url:aB92xK"))
                .thenReturn(new CachedUrl("https://example.com/docs", expired));

        Optional<CachedUrl> result = cacheService.get("aB92xK");

        assertThat(result).isEmpty();
        verify(redisTemplate).delete("linkforge:url:aB92xK");
    }

    @Test
    void shouldFallBackGracefullyWhenRedisIsUnavailable() {
        when(valueOperations.get("linkforge:url:aB92xK"))
                .thenThrow(new RedisConnectionFailureException("Connection refused"));
        doThrow(new RedisConnectionFailureException("Connection refused"))
                .when(valueOperations).set(anyString(), any(), any());
        when(redisTemplate.delete("linkforge:url:aB92xK"))
                .thenThrow(new RedisConnectionFailureException("Connection refused"));

        assertThat(cacheService.get("aB92xK")).isEmpty();
        assertThatCode(() -> cacheService.put("aB92xK", "https://example.com/docs", null))
                .doesNotThrowAnyException();
        assertThatCode(() -> cacheService.evict("aB92xK"))
                .doesNotThrowAnyException();
    }
}
