# LinkForge Architecture

## 1. Overall Architecture

LinkForge is structured as a **layered modular monolith** under `com.linkforge`, keeping deployment simple (a single Spring Boot JAR) while maintaining strict separation of concerns:

- `controller` (`UrlController`, `RedirectController`, `SystemStatusController`) — HTTP routing, Bean Validation (`@Valid`), OpenAPI annotations, and DTO mapping. Controllers contain no business logic.
- `service` (`UrlService`, `UrlCacheService`, `SystemStatusService`) — Domain workflows, transaction boundaries, cache-aside orchestration, and collision retry handling.
- `repository` (`UrlRepository`, `ClickEventRepository`) — Parameterized Spring Data JPA persistence.
- `entity` (`Url`, `ClickEvent`) — Relational domain model with foreign keys, unique constraints, and query indexes.
- `dto` (`CreateUrlRequest`, `CreateUrlResponse`, `UpdateUrlRequest`, `UrlDetailsResponse`, `CachedUrl`, `ApiErrorResponse`, `SystemStatusResponse`) — Immutable Java `record` payloads preventing JPA entity leakage.
- `util` (`UrlValidator`, `ShortCodeGenerator`, `Base62Encoder`) — Stateless URL normalization/validation and `SecureRandom` Base62 generation.
- `exception` (`GlobalExceptionHandler` and domain exceptions) — Centralized HTTP error mapping.
- `config` (`LinkForgeProperties`, `RedisConfig`, `OpenApiConfig`) — Externalized configuration, Jackson/Redis serialization, and OpenAPI metadata.

## 2. Request Lifecycle

1. **Ingress & Binding:** Embedded Tomcat receives the HTTP request; Jackson deserializes JSON DTOs and Jakarta Bean Validation validates field constraints (`@NotBlank`, `@Size`, `@Future`).
2. **Controller Delegation:** Thin controllers pass DTOs or path parameters to `UrlService`.
3. **Service Execution:** `UrlService` executes validation, Redis cache operations, or JPA repository calls.
4. **Response / Exception Translation:** Controllers return `ResponseEntity` (`201`, `200`, `302`), while any thrown exception is intercepted by `GlobalExceptionHandler` and serialized as `ApiErrorResponse`.

## 3. URL Generation

`UrlService.createShortUrl(CreateUrlRequest)`:
1. `UrlValidator.validateAndNormalize` trims whitespace, checks max length (`2048`), parses `URI`/`URL`, verifies `http` or `https` scheme, rejects missing hosts, embedded credentials (`userInfo`), and invalid ports (`< 1` or `> 65535`).
2. `expiresAt` (when supplied) must be strictly in the future.
3. `ShortCodeGenerator.generate()` draws 6 characters using `java.security.SecureRandom` from `Base62Encoder.ALPHABET` (`0-9A-Za-z`), yielding $62^6 \approx 56.8 \times 10^9$ possible codes.
4. `urlRepository.saveAndFlush(url)` inserts the `Url` row. Because `createShortUrl` has no outer `@Transactional` wrapper, each `saveAndFlush` runs in its own transaction—if a unique constraint collision (`uk_urls_short_code`) throws `DataIntegrityViolationException`, the transaction rolls back cleanly and `UrlService` retries up to `5` times before throwing `ShortCodeGenerationException`.

## 4. Redirect Flow

`RedirectController.redirect(@PathVariable String shortCode)` maps `GET /{shortCode:[a-zA-Z0-9]+}` (preventing collisions with `/swagger-ui.html`, `/favicon.ico`, and `/v3/api-docs`):
1. `UrlService.resolveRedirectUrl(shortCode)` checks Redis via `UrlCacheService.get(shortCode)` with **no open JDBC transaction**.
2. **Cache Hit:** Verifies `cached.expiresAt()` has not elapsed; executes `urlRepository.incrementClickCountByShortCode(shortCode)`. If `0` rows are updated (stale cache for a deleted row), evicts the Redis key and throws `ResourceNotFoundException` (`404`). Otherwise returns `originalUrl` for HTTP `302 Found`.
3. **Cache Miss / Redis Failure:** Falls back to `urlRepository.findByShortCode(shortCode)`. Throws `ResourceNotFoundException` (`404`) if absent, `InactiveUrlException` (`410`) if `active == false`, or `ExpiredUrlException` (`410`) if expired. For valid links, populates Redis (`UrlCacheService.put`) and increments `clickCount` before returning `302 Found`.

## 5. Redis Cache-Aside Pattern

`UrlCacheService` manages keys formatted as `linkforge:url:{shortCode}` storing JSON `CachedUrl(originalUrl, expiresAt)` via `RedisTemplate<String, CachedUrl>` (configured with `JavaTimeModule` in `RedisConfig`):
- **TTL Calculation (`computeEffectiveTtl`):** Defaults to `1h` (`LINKFORGE_CACHE_TTL`). When `expiresAt` is set, the TTL is `min(defaultTtl, expiresAt - now)` so cached entries never outlive the URL. Expired (`<= 0` remaining) or inactive URLs are never cached.
- **Invalidation:** `UrlService.updateUrl` (`PATCH /api/v1/urls/{shortCode}`) saves changes in PostgreSQL and registers a `TransactionSynchronization.afterCommit` callback (falling back to immediate eviction outside transactions) so Redis is only evicted after the DB commit succeeds.
- **Failure Resilience:** Every `get`, `set`, and `delete` catches `RuntimeException`, logs a concise warning, and degrades gracefully to PostgreSQL without crashing or surfacing Redis errors to callers.

## 6. Database Persistence

- **Schema Management:** Flyway executes [V1__init_schema.sql](file:///d:/sai%20notes%20and%20projects/projects/url%20shortner/src/main/resources/db/migration/V1__init_schema.sql) on startup; Hibernate validates the schema (`ddl-auto: validate`) in both `dev` and `prod` profiles.
- **Connection Pooling:** Production HikariCP caps connections at `5` (`DB_POOL_MAX_SIZE`) with `sslmode=require` to respect Supabase free-tier limits over IPv4 Session Pooler (`5432`).
- **Atomic Counter Updates:** `UrlRepository.incrementClickCountByShortCode` uses a parameterized JPQL `UPDATE` (`u.clickCount = u.clickCount + 1`) to prevent lost updates under concurrent redirects.

## 7. Click Analytics

- **Current State:** `urls.click_count` is incremented synchronously on every successful redirect and returned by `GET /api/v1/urls/{shortCode}`.
- **Prepared Schema (Incomplete Feature):** The `click_events` table (`url_id` FK → `urls.id`, `short_code`, `clicked_at`) and `ClickEventRepository` (with composite index `idx_click_events_short_code_clicked_at`) are provisioned in Flyway and JPA, but per-click `ClickEvent` insertion and time-series analytics endpoints are not yet wired into `UrlService`.

## 8. Error Handling

`GlobalExceptionHandler` (`@RestControllerAdvice`) maps domain and framework exceptions to `ApiErrorResponse`:
- `InvalidUrlException`, `MethodArgumentNotValidException`, `ConstraintViolationException`, `HttpMessageNotReadableException`, `MissingServletRequestParameterException`, `MethodArgumentTypeMismatchException` → `400 Bad Request`
- `ResourceNotFoundException`, `NoResourceFoundException` → `404 Not Found`
- `HttpRequestMethodNotSupportedException` → `405 Method Not Allowed`
- `DuplicateShortCodeException`, `DataIntegrityViolationException` → `409 Conflict`
- `ExpiredUrlException`, `InactiveUrlException` → `410 Gone`
- `HttpMediaTypeNotSupportedException` → `415 Unsupported Media Type`
- `ShortCodeGenerationException`, `DataAccessException`, unexpected `Exception` → `500 Internal Server Error` (sanitized message; full detail logged server-side)

## 9. Concurrency Strategy

- **No Distributed Locks:** Short-code creation relies on `SecureRandom` entropy ($62^6$ space) plus the PostgreSQL `UNIQUE` constraint (`uk_urls_short_code`) as the single source of truth, backed by bounded retry (`MAX_COLLISION_RETRIES = 5`).
- **Atomic Click Increments:** Redirect click tracking uses single-statement SQL `UPDATE` rather than read-modify-write in Java memory.
- **Post-Commit Cache Eviction:** `TransactionSynchronizationManager` defers Redis eviction until after the DB transaction commits, narrowing stale-read windows.

## 10. Security Decisions

- **URL Input Hardening:** `UrlValidator` allows only `http`/`https`, enforces a `2048`-character cap, and rejects embedded `userInfo` (`user:pass@`) and invalid ports (`0`, `> 65535`).
- **Transport & Secrets:** All database (`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `sslmode=require`) and Redis (`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_SSL`) credentials come from environment variables; `.gitignore` blocks `.env*`.
- **Container Hardening:** Runtime image runs as non-root `linkforge` on `eclipse-temurin:21-jre-alpine`, with Swagger UI disabled by default in `prod`.
- **Known Security Gaps:** No API authentication/authorization, no rate limiting, and no DNS/IP-range check blocking private/metadata IPs (SSRF mitigation if URL preview/fetching were ever added).
