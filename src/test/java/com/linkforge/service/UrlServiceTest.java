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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-10T10:00:00Z");
    private static final ZoneId ZONE = ZoneId.of("UTC");

    @Mock
    private UrlRepository urlRepository;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    @Mock
    private UrlCacheService urlCacheService;

    private UrlService urlService;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(FIXED_INSTANT, ZONE);
        lenient().when(urlCacheService.get(any())).thenReturn(Optional.empty());

        LinkForgeProperties properties = new LinkForgeProperties(
                "https://linkforge.example/",
                6,
                720,
                Duration.ofHours(1),
                true
        );
        urlService = new UrlService(
                urlRepository,
                shortCodeGenerator,
                new UrlValidator(),
                urlCacheService,
                properties,
                fixedClock
        );
    }

    @Test
    void shouldCreateShortUrlSuccessfully() {
        when(shortCodeGenerator.generate()).thenReturn("aB92xK");
        when(urlRepository.saveAndFlush(any(Url.class))).thenAnswer(invocation -> {
            Url saved = invocation.getArgument(0);
            saved.setCreatedAt(LocalDateTime.now(fixedClock));
            return saved;
        });

        CreateUrlResponse response = urlService.createShortUrl(
                new CreateUrlRequest("https://example.com/products/electronics")
        );

        assertThat(response.shortCode()).isEqualTo("aB92xK");
        assertThat(response.shortUrl()).isEqualTo("https://linkforge.example/aB92xK");
        assertThat(response.originalUrl()).isEqualTo("https://example.com/products/electronics");
        assertThat(response.createdAt()).isNotNull();
        assertThat(response.expiresAt()).isNull();
        verify(urlRepository).saveAndFlush(any(Url.class));
    }

    @Test
    void shouldRejectInvalidUrlAndNeverPersist() {
        assertThatThrownBy(() -> urlService.createShortUrl(new CreateUrlRequest("javascript:alert(1)")))
                .isInstanceOf(InvalidUrlException.class)
                .hasMessageContaining("HTTP and HTTPS");

        verify(shortCodeGenerator, never()).generate();
        verify(urlRepository, never()).saveAndFlush(any(Url.class));
    }

    @Test
    void shouldRetryOnShortCodeCollisionAndSucceed() {
        when(shortCodeGenerator.generate()).thenReturn("dup001", "uniq02");
        when(urlRepository.saveAndFlush(any(Url.class)))
                .thenThrow(new DataIntegrityViolationException("uk_urls_short_code"))
                .thenAnswer(invocation -> {
                    Url saved = invocation.getArgument(0);
                    saved.setCreatedAt(LocalDateTime.now(fixedClock));
                    return saved;
                });

        CreateUrlResponse response = urlService.createShortUrl(
                new CreateUrlRequest("https://example.com/products/electronics")
        );

        assertThat(response.shortCode()).isEqualTo("uniq02");
        assertThat(response.shortUrl()).isEqualTo("https://linkforge.example/uniq02");
        verify(shortCodeGenerator, times(2)).generate();
        verify(urlRepository, times(2)).saveAndFlush(any(Url.class));
    }

    @Test
    void shouldThrowShortCodeGenerationExceptionWhenCollisionsExhaustRetries() {
        when(shortCodeGenerator.generate()).thenReturn("dup001");
        when(urlRepository.saveAndFlush(any(Url.class)))
                .thenThrow(new DataIntegrityViolationException("uk_urls_short_code"));

        assertThatThrownBy(() -> urlService.createShortUrl(new CreateUrlRequest("https://example.com/item")))
                .isInstanceOf(ShortCodeGenerationException.class)
                .hasMessageContaining("5 attempts");

        verify(shortCodeGenerator, times(UrlService.MAX_COLLISION_RETRIES)).generate();
        verify(urlRepository, times(UrlService.MAX_COLLISION_RETRIES)).saveAndFlush(any(Url.class));
    }

    @Test
    void shouldReturnCachedUrlWithoutQueryingDatabaseOnCacheHit() {
        LocalDateTime expiresAt = LocalDateTime.now(fixedClock).plusHours(2);
        when(urlCacheService.get("aB92xK"))
                .thenReturn(Optional.of(new CachedUrl("https://example.com/cached", expiresAt)));
        when(urlRepository.incrementClickCountByShortCode("aB92xK")).thenReturn(1);

        String targetUrl = urlService.resolveRedirectUrl("aB92xK");

        assertThat(targetUrl).isEqualTo("https://example.com/cached");
        verify(urlRepository, never()).findByShortCode(any());
        verify(urlCacheService, never()).put(any(), any(), any());
        verify(urlRepository).incrementClickCountByShortCode("aB92xK");
    }

    @Test
    void shouldEvictStaleCacheAndThrowNotFoundWhenDatabaseRowMissingOnCacheHit() {
        when(urlCacheService.get("ghost1"))
                .thenReturn(Optional.of(new CachedUrl("https://example.com/gone", null)));
        when(urlRepository.incrementClickCountByShortCode("ghost1")).thenReturn(0);

        assertThatThrownBy(() -> urlService.resolveRedirectUrl("ghost1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(urlCacheService).evict("ghost1");
    }

    @Test
    void shouldQueryDatabaseAndPopulateCacheOnCacheMiss() {
        LocalDateTime expiresAt = LocalDateTime.now(fixedClock).plusDays(1);
        Url activeUrl = new Url("https://example.com/products/electronics", "aB92xK", expiresAt);
        when(urlCacheService.get("aB92xK")).thenReturn(Optional.empty());
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(activeUrl));

        String targetUrl = urlService.resolveRedirectUrl("aB92xK");

        assertThat(targetUrl).isEqualTo("https://example.com/products/electronics");
        verify(urlRepository).findByShortCode("aB92xK");
        verify(urlCacheService).put("aB92xK", "https://example.com/products/electronics", expiresAt);
        verify(urlRepository).incrementClickCountByShortCode("aB92xK");
    }

    @Test
    void shouldRejectExpiredCachedEntryAndEvictCache() {
        LocalDateTime expired = LocalDateTime.now(fixedClock).minusSeconds(1);
        when(urlCacheService.get("exp123"))
                .thenReturn(Optional.of(new CachedUrl("https://example.com/expired", expired)));

        assertThatThrownBy(() -> urlService.resolveRedirectUrl("exp123"))
                .isInstanceOf(ExpiredUrlException.class);

        verify(urlCacheService).evict("exp123");
        verify(urlRepository, never()).incrementClickCountByShortCode(any());
    }

    @Test
    void shouldThrowResourceNotFoundForUnknownShortCode() {
        when(urlRepository.findByShortCode("missing1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.resolveRedirectUrl("missing1"))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(urlCacheService, never()).put(any(), any(), any());
        verify(urlRepository, never()).incrementClickCountByShortCode(any());
    }

    @Test
    void shouldRejectExpiredUrlOnRedirectAndNotCache() {
        Url expiredUrl = new Url("https://example.com/old", "exp123", LocalDateTime.now(fixedClock).minusMinutes(5));
        when(urlRepository.findByShortCode("exp123")).thenReturn(Optional.of(expiredUrl));

        assertThatThrownBy(() -> urlService.resolveRedirectUrl("exp123"))
                .isInstanceOf(ExpiredUrlException.class);

        verify(urlCacheService, never()).put(any(), any(), any());
        verify(urlRepository, never()).incrementClickCountByShortCode(any());
    }

    @Test
    void shouldRejectInactiveUrlOnRedirectAndNotCache() {
        Url inactiveUrl = new Url("https://example.com/disabled", "off123", null);
        inactiveUrl.setActive(false);
        when(urlRepository.findByShortCode("off123")).thenReturn(Optional.of(inactiveUrl));

        assertThatThrownBy(() -> urlService.resolveRedirectUrl("off123"))
                .isInstanceOf(InactiveUrlException.class);

        verify(urlCacheService, never()).put(any(), any(), any());
        verify(urlRepository, never()).incrementClickCountByShortCode(any());
    }

    @Test
    void shouldInvalidateCacheWhenUpdatingUrlStatusOrExpiration() {
        Url url = new Url("https://example.com/products/electronics", "aB92xK", null);
        url.setCreatedAt(LocalDateTime.now(fixedClock));
        LocalDateTime newExpiry = LocalDateTime.now(fixedClock).plusDays(7);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(url));
        when(urlRepository.saveAndFlush(any(Url.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UrlDetailsResponse updated = urlService.updateUrl(
                "aB92xK",
                new UpdateUrlRequest(false, newExpiry)
        );

        assertThat(updated.active()).isFalse();
        assertThat(updated.expiresAt()).isEqualTo(newExpiry);
        verify(urlCacheService).evict("aB92xK");
    }

    @Test
    void shouldReturnUrlDetails() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 10, 12, 0);
        Url url = new Url("https://example.com/products/electronics", "aB92xK", null);
        url.setCreatedAt(createdAt);
        url.setClickCount(12L);
        url.setActive(true);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(url));

        UrlDetailsResponse details = urlService.getUrlDetails("aB92xK");

        assertThat(details.shortCode()).isEqualTo("aB92xK");
        assertThat(details.shortUrl()).isEqualTo("https://linkforge.example/aB92xK");
        assertThat(details.originalUrl()).isEqualTo("https://example.com/products/electronics");
        assertThat(details.createdAt()).isEqualTo(createdAt);
        assertThat(details.expiresAt()).isNull();
        assertThat(details.clickCount()).isEqualTo(12L);
        assertThat(details.active()).isTrue();
    }
}
