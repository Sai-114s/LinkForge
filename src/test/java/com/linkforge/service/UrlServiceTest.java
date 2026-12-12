package com.linkforge.service;

import com.linkforge.config.LinkForgeProperties;
import com.linkforge.dto.CachedUrl;
import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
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
    private ClickEventRepository clickEventRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    @Mock
    private UrlCacheService urlCacheService;

    private UrlService urlService;
    private Clock fixedClock;
    private User owner;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(FIXED_INSTANT, ZONE);
        owner = org.mockito.Mockito.mock(User.class);
        lenient().when(owner.getId()).thenReturn(1L);
        lenient().when(userRepository.getReferenceById(1L)).thenReturn(owner);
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
                clickEventRepository,
                userRepository,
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
                new CreateUrlRequest("https://example.com/products/electronics"), 1L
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
        assertThatThrownBy(() -> urlService.createShortUrl(new CreateUrlRequest("javascript:alert(1)"), 1L))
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
                new CreateUrlRequest("https://example.com/products/electronics"), 1L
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

        assertThatThrownBy(() -> urlService.createShortUrl(new CreateUrlRequest("https://example.com/item"), 1L))
                .isInstanceOf(ShortCodeGenerationException.class)
                .hasMessageContaining("5 attempts");

        verify(shortCodeGenerator, times(UrlService.MAX_COLLISION_RETRIES)).generate();
        verify(urlRepository, times(UrlService.MAX_COLLISION_RETRIES)).saveAndFlush(any(Url.class));
    }

    @Test
    void shouldReturnCachedUrlAndRecordClickEventOnCacheHit() {
        LocalDateTime expiresAt = LocalDateTime.now(fixedClock).plusHours(2);
        Url urlRef = new Url("https://example.com/cached", "aB92xK", expiresAt);
        when(urlCacheService.get("aB92xK"))
                .thenReturn(Optional.of(new CachedUrl("https://example.com/cached", expiresAt)));
        when(urlRepository.incrementClickCountByShortCode("aB92xK")).thenReturn(1);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(urlRef));

        String targetUrl = urlService.resolveRedirectUrl("aB92xK");

        assertThat(targetUrl).isEqualTo("https://example.com/cached");
        verify(urlCacheService, never()).put(any(), any(), any());
        verify(urlRepository).incrementClickCountByShortCode("aB92xK");
        verify(clickEventRepository).save(any(ClickEvent.class));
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
        verify(clickEventRepository).save(any(ClickEvent.class));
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
        url.setUser(owner);
        url.setCreatedAt(LocalDateTime.now(fixedClock));
        LocalDateTime newExpiry = LocalDateTime.now(fixedClock).plusDays(7);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(url));
        when(urlRepository.saveAndFlush(any(Url.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UrlDetailsResponse updated = urlService.updateUrl(
                "aB92xK",
                new UpdateUrlRequest(false, newExpiry),
                1L
        );

        assertThat(updated.active()).isFalse();
        assertThat(updated.expiresAt()).isEqualTo(newExpiry);
        verify(urlCacheService).evict("aB92xK");
    }

    @Test
    void shouldReturnUrlDetails() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 10, 12, 0);
        Url url = new Url("https://example.com/products/electronics", "aB92xK", null);
        url.setUser(owner);
        url.setCreatedAt(createdAt);
        url.setClickCount(12L);
        url.setActive(true);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(url));

        UrlDetailsResponse details = urlService.getUrlDetails("aB92xK", 1L);

        assertThat(details.shortCode()).isEqualTo("aB92xK");
        assertThat(details.shortUrl()).isEqualTo("https://linkforge.example/aB92xK");
        assertThat(details.originalUrl()).isEqualTo("https://example.com/products/electronics");
        assertThat(details.createdAt()).isEqualTo(createdAt);
        assertThat(details.expiresAt()).isNull();
        assertThat(details.clickCount()).isEqualTo(12L);
        assertThat(details.active()).isTrue();
    }

    @Test
    void shouldReturnUrlAnalyticsWithLastClickedAtAndDailyClicks() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 10, 12, 0);
        LocalDateTime lastClickedAt = LocalDateTime.of(2026, 12, 11, 10, 15);
        Url url = new Url("https://example.com/products/electronics", "aB92xK", null);
        url.setUser(owner);
        url.setCreatedAt(createdAt);
        url.setClickCount(5L);
        when(urlRepository.findByShortCode("aB92xK")).thenReturn(Optional.of(url));
        when(clickEventRepository.findLastClickedAtByShortCode("aB92xK")).thenReturn(Optional.of(lastClickedAt));
        when(clickEventRepository.findDailyClicksSince(org.mockito.ArgumentMatchers.eq("aB92xK"), any()))
                .thenReturn(List.<Object[]>of(new Object[]{LocalDate.of(2026, 12, 10), 5L}));

        UrlAnalyticsResponse analytics = urlService.getUrlAnalytics("aB92xK", 1L, 30);

        assertThat(analytics.shortCode()).isEqualTo("aB92xK");
        assertThat(analytics.shortUrl()).isEqualTo("https://linkforge.example/aB92xK");
        assertThat(analytics.originalUrl()).isEqualTo("https://example.com/products/electronics");
        assertThat(analytics.totalClicks()).isEqualTo(5L);
        assertThat(analytics.createdAt()).isEqualTo(createdAt);
        assertThat(analytics.lastClickedAt()).isEqualTo(lastClickedAt);
        assertThat(analytics.dailyClicks()).hasSize(1);
        assertThat(analytics.dailyClicks().get(0).clicks()).isEqualTo(5L);
    }

    @Test
    void shouldThrowResourceNotFoundForAnalyticsOfUnknownShortCode() {
        when(urlRepository.findByShortCode("missing1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlService.getUrlAnalytics("missing1", 1L, 30))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
