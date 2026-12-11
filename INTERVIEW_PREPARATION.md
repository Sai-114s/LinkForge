# Amazon SDE Intern Interview Preparation — LinkForge

40 technical interview questions grounded in the actual LinkForge codebase.

---

## Section 1: Java (Questions 1–6)

### Q1. Why do `Url` and `ClickEvent` override `equals()` and `hashCode()` using only `id` and `getClass().hashCode()`?
- **Simple Explanation:** Hibernate uses lazy proxies and assigns database `id`s only after persisting, so mutable entity fields shouldn't change an object's `hashCode()` while it lives in a `Set` or `Map`.
- **Interview-Ready Answer:** Overriding `hashCode()` to return a constant (`getClass().hashCode()`) ensures the hash bucket never changes across transient-to-persistent state transitions, while `equals()` checks `id != null && Objects.equals(id, other.id)` with `instanceof` so Hibernate proxies compare safely.
- **LinkForge Code Connection:** `Url.equals`/`hashCode` (`src/main/java/com/linkforge/entity/Url.java`) and `ClickEvent.equals`/`hashCode` (`src/main/java/com/linkforge/entity/ClickEvent.java`).
- **Follow-Up Questions:** What breaks if you use `@EqualsAndHashCode` on all fields of a JPA entity? When would a natural business key (`shortCode`) be better in `equals()`?

### Q2. Why did LinkForge use Java `record`s for DTOs like `CreateUrlResponse` and `CachedUrl` instead of regular classes?
- **Simple Explanation:** Records give immutable data carriers with built-in constructors, accessors, `equals`, `hashCode`, and `toString` in a few lines of code.
- **Interview-Ready Answer:** Java 21 records enforce shallow immutability (`final` fields, no setters), reducing boilerplate and preventing accidental mutation across service/controller boundaries. Because records are `final` classes, generic polymorphic serializers like Jackson's `DefaultTyping.NON_FINAL` can struggle, which is why LinkForge uses an explicit `Jackson2JsonRedisSerializer<>(mapper, CachedUrl.class)`.
- **LinkForge Code Connection:** `CreateUrlRequest`, `CreateUrlResponse`, `UrlDetailsResponse`, `CachedUrl`, `ApiErrorResponse`, and `RedisConfig.cachedUrlRedisTemplate()`.
- **Follow-Up Questions:** Can a Java `record` extend an abstract class? Why did `LinkForgeProperties` need `@ConstructorBinding` once a second constructor was added?

### Q3. How does `LinkedHashMap` in `GlobalExceptionHandler` differ from `HashMap`, and why was it chosen?
- **Simple Explanation:** `HashMap` has unpredictable iteration order, whereas `LinkedHashMap` preserves insertion order.
- **Interview-Ready Answer:** Both provide $O(1)$ average `put`/`get`, but `LinkedHashMap` maintains a doubly-linked list across entries so validation errors appear in deterministic order in `ApiErrorResponse.validationErrors`. Under the hood in Java 8+, `HashMap` buckets convert from linked lists to red-black trees once a bucket exceeds `TREEIFY_THRESHOLD` (8), keeping worst-case lookup $O(\log n)$.
- **LinkForge Code Connection:** `GlobalExceptionHandler.handleValidation()` (`src/main/java/com/linkforge/exception/GlobalExceptionHandler.java`) uses `new LinkedHashMap<>()` and `fieldErrors.putIfAbsent(...)`.
- **Follow-Up Questions:** What happens if two validation errors exist for the same field with `putIfAbsent`? How does `HashMap` resize when load factor (0.75) is exceeded?

### Q4. Why does `UrlValidator` use `Set.of("http", "https")` instead of a `List` or `if/else` chain?
- **Simple Explanation:** `Set.of` creates a small immutable set with fast membership lookup and clear intent.
- **Interview-Ready Answer:** `Set.of(...)` produces an unmodifiable set rejecting `null` elements and duplicate keys at creation time, enforcing a clean allowlist without exposing mutable static state.
- **LinkForge Code Connection:** `UrlValidator.ALLOWED_SCHEMES` (`src/main/java/com/linkforge/util/UrlValidator.java`).
- **Follow-Up Questions:** Why normalize the scheme with `Locale.ROOT` before checking `ALLOWED_SCHEMES`? (Hint: Turkish-I bug with `toLowerCase()`).

### Q5. Why are LinkForge's domain exceptions (`InvalidUrlException`, `ExpiredUrlException`, `ResourceNotFoundException`) unchecked (`RuntimeException`)?
- **Simple Explanation:** Unchecked exceptions avoid cluttering every method signature with `throws` declarations and integrate cleanly with Spring transaction rollback rules.
- **Interview-Ready Answer:** Checked exceptions force callers to catch or propagate, coupling layers to low-level error types. Spring's `@Transactional` also rolls back by default on unchecked `RuntimeException`s (not checked exceptions), and `@RestControllerAdvice` cleanly intercepts them in one place.
- **LinkForge Code Connection:** `com.linkforge.exception.*` and `GlobalExceptionHandler`.
- **Follow-Up Questions:** When is a checked exception still appropriate? Why does `UrlService.createShortUrl` intentionally catch `DataIntegrityViolationException` instead of letting it bubble to `GlobalExceptionHandler`?

### Q6. Is `ShortCodeGenerator` thread-safe under concurrent requests?
- **Simple Explanation:** Yes—`SecureRandom` is thread-safe, and `StringBuilder` is created locally per call.
- **Interview-Ready Answer:** `ShortCodeGenerator` holds only an immutable `int defaultLength` and a `SecureRandom` instance (which synchronizes/uses thread-safe CSPRNG state in Java), while `StringBuilder` is method-scoped (stack-confined). Notice, however, that heavy contention on a single `SecureRandom` lock can become a throughput bottleneck at very high QPS compared to `ThreadLocal<SecureRandom>`.
- **LinkForge Code Connection:** `ShortCodeGenerator.generate()` (`src/main/java/com/linkforge/util/ShortCodeGenerator.java`) and `UrlConcurrencyIntegrationTest`.
- **Follow-Up Questions:** Why choose `SecureRandom` over `java.util.Random` or `ThreadLocalRandom`? How would you remove lock contention on `SecureRandom` at 50k RPS?

---

## Section 2: Data Structures & Algorithms (Questions 7–12)

### Q7. Analyze the time and space complexity of `Base62Encoder.encode(long value)`.
- **Simple Explanation:** It repeatedly divides by 62 and reverses the characters, taking time proportional to the number of Base62 digits.
- **Interview-Ready Answer:** For input $N$, the `while` loop executes $\lfloor \log_{62}(N) \rfloor + 1$ iterations, and `StringBuilder.reverse()` runs in linear time relative to output length $L = O(\log_{62} N)$. Time complexity is $O(\log N)$ (at most 11 characters for `Long.MAX_VALUE`), and auxiliary space is $O(\log N)$.
- **LinkForge Code Connection:** `Base62Encoder.encode()` (`src/main/java/com/linkforge/util/Base62Encoder.java`).
- **Follow-Up Questions:** What happens if `value == 0`? How would you convert a Base62 string back to a `long` (`decode`), and what complexity would that have?

### Q8. What is the time and space complexity of `ShortCodeGenerator.generate(int length)`?
- **Simple Explanation:** It loops `length` times, picking one character in constant time per step.
- **Interview-Ready Answer:** Time complexity is $O(L)$ where $L$ is `length` (default 6), assuming `SecureRandom.nextInt(62)` is $O(1)$ amortized. Space complexity is $O(L)$ because `new StringBuilder(length)` pre-allocates the exact capacity without array resizing.
- **LinkForge Code Connection:** `ShortCodeGenerator.generate(int length)` (`src/main/java/com/linkforge/util/ShortCodeGenerator.java`).
- **Follow-Up Questions:** Why pre-size `StringBuilder(length)`? What is the default capacity of `new StringBuilder()`?

### Q9. How large is the 6-character Base62 keyspace, and when do birthday-paradox collisions start becoming likely?
- **Simple Explanation:** There are $62^6 \approx 56.8$ billion possible 6-character codes, and collisions start appearing much earlier than 56.8 billion due to the birthday paradox.
- **Interview-Ready Answer:** Total combinations $= 62^6 = 56,800,235,584$. By the birthday bound, a 50% probability of at least one collision occurs around $\sqrt{2 \cdot N \cdot \ln 2} \approx 1.177\sqrt{5.68 \times 10^{10}} \approx 280{,}000$ generated codes—even though individual-insert collision probability at 280k rows is still $< 0.0005\%$. That is why LinkForge never assumes collisions cannot happen and enforces uniqueness in PostgreSQL with bounded retries.
- **LinkForge Code Connection:** `UrlService.createShortUrl()` (`MAX_COLLISION_RETRIES = 5`) and `uk_urls_short_code`.
- **Follow-Up Questions:** If the table grows to 10 billion links, how would you adapt short-code generation? (e.g., increase length to 7+ or use distributed ID ranges / KGS).

### Q10. Why does LinkForge trim trailing slashes in `UrlService.buildShortUrl` with a `while` loop instead of `String.replaceAll`?
- **Simple Explanation:** Looping from the end avoids compiling a regex on every request and handles multiple trailing slashes cleanly.
- **Interview-Ready Answer:** `String.replaceAll("/+$", "")` compiles a regex `Pattern` on every invocation ($O(n)$ + regex engine overhead), whereas checking `endsWith("/")` and slicing is lightweight. Even better, `baseUrl` could be normalized once at startup in `LinkForgeProperties`.
- **LinkForge Code Connection:** `UrlService.buildShortUrl()` (`src/main/java/com/linkforge/service/UrlService.java`).
- **Follow-Up Questions:** What happens if `baseUrl` is `"/"`? What is the time complexity of `substring` in Java 21?

### Q11. How does LinkForge avoid storing all short codes in an in-memory `HashSet` or `HashMap` to check uniqueness?
- **Simple Explanation:** Keeping every short code in JVM memory wouldn't survive restarts, wouldn't scale to millions of URLs on 512 MB RAM, and wouldn't work across multiple instances.
- **Interview-Ready Answer:** An in-memory `HashSet<String>` of 10M codes would consume hundreds of megabytes and drift across replicas. Delegating uniqueness to PostgreSQL's B-tree unique index (`uk_urls_short_code`) provides $O(\log N)$ persistence-backed verification and atomic concurrency safety across all app instances.
- **LinkForge Code Connection:** `Url.java` `@UniqueConstraint(name = "uk_urls_short_code")`, `V1__init_schema.sql`, and `UrlCollisionConcurrencyTest`.
- **Follow-Up Questions:** When could a Bloom filter in front of the database help, and what is its false-positive vs. false-negative guarantee?

### Q12. Compare random Base62 generation with retries vs. deterministic `Base62Encoder.encode(sequenceId)`.
- **Simple Explanation:** Random codes are unpredictable (harder to enumerate), while counter-based Base62 codes never collide.
- **Interview-Ready Answer:** Deterministic encoding of an auto-increment ID (`Base62Encoder.encode`) guarantees zero collisions in $O(\log N)$ time, but leaks business volume and allows sequential scraping (`/1`, `/2`, `/3`). Random Base62 via `SecureRandom` prevents enumeration at the cost of occasional collision retries as the table fills.
- **LinkForge Code Connection:** `ShortCodeGenerator` (used in `UrlService`) vs. `Base62Encoder` (`src/main/java/com/linkforge/util/Base62Encoder.java`).
- **Follow-Up Questions:** How can you combine zero-collision IDs with non-predictable short codes? (e.g., Feistel cipher / XOR obfuscation + Base62, or pre-generated key pools).

---

## Section 3: Spring Boot (Questions 13–18)

### Q13. Why does LinkForge use constructor injection everywhere instead of `@Autowired` field injection?
- **Simple Explanation:** Constructor injection makes dependencies explicit, immutable (`final`), and trivial to pass in unit tests without Spring.
- **Interview-Ready Answer:** Constructor injection guarantees required dependencies are non-null when the object is constructed, allows `final` fields, surfaces circular dependencies immediately at startup, and lets Mockito tests instantiate `new UrlService(...)` directly without reflection.
- **LinkForge Code Connection:** `UrlService`, `UrlCacheService`, `UrlController`, `RedirectController`, `SystemStatusController`.
- **Follow-Up Questions:** When does Spring allow omitting `@Autowired` on a constructor, and why did `UrlService` need `@Autowired` once a package-private `Clock` constructor was added?

### Q14. Why does `RedirectController` map `/{shortCode:[a-zA-Z0-9]+}` instead of `/{shortCode}`?
- **Simple Explanation:** The regex prevents the catch-all redirect endpoint from accidentally intercepting routes like `/swagger-ui.html` or `/favicon.ico`.
- **Interview-Ready Answer:** Root-level single-segment wildcards risk shadowing static resources or Swagger endpoints and sending unnecessary queries to PostgreSQL/Redis. Restricting the path variable to `[a-zA-Z0-9]+` rejects dots, hyphens, and special characters before the controller runs (producing `NoResourceFoundException` → `404`).
- **LinkForge Code Connection:** `RedirectController.redirect()` (`src/main/java/com/linkforge/controller/RedirectController.java`).
- **Follow-Up Questions:** What status code did Spring Boot return before `NoResourceFoundException` was explicitly handled in `GlobalExceptionHandler`? (Answer: `500` because it hit the `@ExceptionHandler(Exception.class)` fallback!).

### Q15. Why is `spring.jpa.open-in-view: false` set in `application.yml`?
- **Simple Explanation:** It closes the database connection as soon as the service transaction finishes rather than keeping it open during HTTP response rendering.
- **Interview-Ready Answer:** With Open Session in View (`true` by default in Spring Boot), a Hikari database connection remains checked out across the entire controller/serialization lifecycle—starving small pools (like LinkForge's `maximum-pool-size: 5` on Supabase) under slow clients. Disabling it forces explicit transactional boundaries and DTO projection in the service layer.
- **LinkForge Code Connection:** `spring.jpa.open-in-view: false` in `application.yml`.
- **Follow-Up Questions:** What exception occurs if a controller tries to access a `FetchType.LAZY` collection (`Url.getClickEvents()`) when OSIV is disabled?

### Q16. Why does LinkForge expose DTOs (`CreateUrlResponse`, `UrlDetailsResponse`) instead of returning the `Url` JPA entity directly?
- **Simple Explanation:** Returning entities leaks internal database structure, risks accidental lazy-loading failures, and couples the API contract to database columns.
- **Interview-Ready Answer:** Exposing JPA entities couples external JSON schemas to internal persistence, risks Jackson triggering N+1 queries or `LazyInitializationException` on `clickEvents`, and opens mass-assignment vulnerabilities on requests. DTO records enforce strict validation and control exactly what fields cross the API boundary.
- **LinkForge Code Connection:** `CreateUrlRequest`, `CreateUrlResponse`, `UpdateUrlRequest`, `UrlDetailsResponse`, and `UrlService.toDetailsResponse()`.
- **Follow-Up Questions:** How does Bean Validation (`@NotBlank`, `@Size`, `@Future`) interact with `@Valid` on `UrlController` vs. `UrlValidator` in `UrlService`?

### Q17. Explain why `UrlService.createShortUrl` does NOT have `@Transactional` around the collision-retry loop.
- **Simple Explanation:** If an outer transaction catches a unique constraint violation, Hibernate marks the whole transaction rollback-only and subsequent retries fail.
- **Interview-Ready Answer:** Spring Data JPA's `SimpleJpaRepository.saveAndFlush()` already runs in its own `@Transactional` boundary. Keeping `createShortUrl` non-transactional ensures that when `DataIntegrityViolationException` occurs on attempt 1, that single transaction rolls back cleanly and attempt 2 opens a fresh transaction with a clean Hibernate `Session`.
- **LinkForge Code Connection:** `UrlService.createShortUrl()` (`src/main/java/com/linkforge/service/UrlService.java`).
- **Follow-Up Questions:** How could you keep multiple writes atomic alongside a retry loop? (`TransactionTemplate` or `Propagation.REQUIRES_NEW` on a separate Spring bean).

### Q18. How does `GlobalExceptionHandler` prevent leaking internal database or Redis details to API clients?
- **Simple Explanation:** It catches exceptions centrally, logs full details on the server, and returns a clean JSON `ApiErrorResponse` with generic messages for internal errors.
- **Interview-Ready Answer:** Handlers for `DataIntegrityViolationException`, `DataAccessException`, and `Exception` log the stack trace server-side via SLF4J and return generic HTTP `409` or `500` messages so SQL table names, constraint names, and hostnames never reach external callers.
- **LinkForge Code Connection:** `GlobalExceptionHandler` (`src/main/java/com/linkforge/exception/GlobalExceptionHandler.java`).
- **Follow-Up Questions:** Why must specific handlers like `HttpMediaTypeNotSupportedException` and `NoResourceFoundException` be declared explicitly when a `@ExceptionHandler(Exception.class)` catch-all exists?

---

## Section 4: Database (Questions 19–24)

### Q19. Why does `urls` define `CONSTRAINT uk_urls_short_code UNIQUE (short_code)` instead of relying only on `existsByShortCode()` in Java?
- **Simple Explanation:** Two threads can check `existsByShortCode()` at the exact same millisecond, both see `false`, and both insert the same code.
- **Interview-Ready Answer:** A check-then-act `SELECT` followed by `INSERT` has a classic TOCTOU (time-of-check to time-of-use) race condition under concurrent requests. A database `UNIQUE` constraint enforces linearizability at the storage engine via unique B-tree index locking, guaranteeing zero duplicates across all app instances.
- **LinkForge Code Connection:** `V1__init_schema.sql`, `Url.java`, `UrlCollisionConcurrencyTest.java`.
- **Follow-Up Questions:** Does PostgreSQL create an index automatically for a `UNIQUE` constraint? What is the overhead of maintaining that index on writes?

### Q20. Explain the purpose of each index in `V1__init_schema.sql`.
- **Simple Explanation:** Indexes speed up lookups by `short_code`, active/expiring link cleanup queries, and time-range click analytics without full table scans.
- **Interview-Ready Answer:**
  - `uk_urls_short_code (short_code)`: $O(\log N)$ point lookups on redirects and details queries.
  - `idx_urls_active_expires_at (active, expires_at)`: composite index supporting future scheduled expiration cleanup jobs (`WHERE active = true AND expires_at < NOW()`).
  - `idx_urls_created_at (created_at)`: ordered pagination/recent links queries.
  - `idx_click_events_short_code_clicked_at (short_code, clicked_at)`: composite index enabling range scans (`WHERE short_code = ? AND clicked_at BETWEEN ? AND ?`) via index-only/range lookup.
  - `idx_click_events_url_id` & `idx_click_events_clicked_at`: FK join performance and global time-window aggregations.
- **LinkForge Code Connection:** `src/main/resources/db/migration/V1__init_schema.sql`.
- **Follow-Up Questions:** Why is column order `(short_code, clicked_at)` better than `(clicked_at, short_code)` for per-link analytics? What happens to insert throughput if you add too many indexes?

### Q21. Why does `UrlRepository.incrementClickCountByShortCode` use a JPQL `UPDATE` instead of `findByShortCode` → `setClickCount(c + 1)` → `save`?
- **Simple Explanation:** Loading, incrementing in Java, and saving back loses clicks when two users redirect at the same time.
- **Interview-Ready Answer:** Read-modify-write in Java suffers lost updates unless wrapped in pessimistic (`SELECT FOR UPDATE`) or optimistic (`@Version`) locking. A single parameterized `UPDATE Url u SET u.clickCount = u.clickCount + 1 WHERE u.shortCode = :shortCode` executes atomically under a PostgreSQL row lock in one network round-trip.
- **LinkForge Code Connection:** `UrlRepository.incrementClickCountByShortCode()` (`src/main/java/com/linkforge/repository/UrlRepository.java`).
- **Follow-Up Questions:** Why does `@Modifying(clearAutomatically = true, flushAutomatically = true)` matter if the same persistence context reads the entity afterward? What is the bottleneck of synchronous `UPDATE`s on hot links at massive scale?

### Q22. Why did LinkForge switch from `ddl-auto: update` in production to Flyway + `ddl-auto: validate`?
- **Simple Explanation:** Hibernate `ddl-auto: update` can make unsafe or incomplete schema changes in production; Flyway applies versioned, repeatable SQL migrations.
- **Interview-Ready Answer:** Hibernate's `update` cannot safely handle column renames, constraint drops, or data backfills and risks unexpected DDL locks during rolling deploys. Flyway tracks immutable checksummed SQL scripts in `flyway_schema_history`, while `ddl-auto: validate` verifies at startup that JPA entity mappings match the actual database schema.
- **LinkForge Code Connection:** `V1__init_schema.sql`, `application-prod.yml` (`ddl-auto: validate`).
- **Follow-Up Questions:** Why did Supabase deployment require the **Session Pooler (port 5432)** instead of the Transaction Pooler (port 6543) for Flyway?

### Q23. Why are `click_events.url_id` (`BIGINT` FK) and `click_events.short_code` (`VARCHAR(32)`) both present on `ClickEvent`?
- **Simple Explanation:** `url_id` enforces referential integrity to `urls.id`, while `short_code` lets analytics queries filter directly without joining `urls`.
- **Interview-Ready Answer:** Joining every analytics query against `urls` adds join overhead; keeping `short_code` denormalized alongside an immutable surrogate `BIGINT` foreign key (`fk_click_events_url`) gives both strict relational integrity and fast single-table composite index scans on `(short_code, clicked_at)`.
- **LinkForge Code Connection:** `ClickEvent.java` and `ClickEventRepository.findByShortCodeAndClickedAtBetweenOrderByClickedAtDesc()`.
- **Follow-Up Questions:** What trade-off would arise if `short_code` were mutable? (Updating both tables or cascading updates).

### Q24. Why does `application-prod.yml` set `hikari.maximum-pool-size: 5` instead of 50 or 100?
- **Simple Explanation:** Opening too many database connections wastes memory and exhausts Supabase free-tier connection limits.
- **Interview-Ready Answer:** PostgreSQL spawns a backend process per connection, and free-tier poolers cap total connections. A small pool of 5 connections queues queries efficiently with minimal context switching and fits comfortably inside Render's 512 MB RAM container limit.
- **LinkForge Code Connection:** `src/main/resources/application-prod.yml`.
- **Follow-Up Questions:** How does `spring.jpa.open-in-view: false` help a 5-connection pool sustain higher concurrency?

---

## Section 5: Redis (Questions 25–29)

### Q25. Walk through the cache-aside pattern implemented in `UrlService.resolveRedirectUrl`.
- **Simple Explanation:** Check Redis first; on a miss, read PostgreSQL, store the result in Redis for next time, and return it.
- **Interview-Ready Answer:** `UrlService` queries `UrlCacheService.get(shortCode)` first without opening a JDBC transaction. On hit, it validates expiration and returns the cached URL; on miss, it queries PostgreSQL, validates `active` and `expiresAt`, populates Redis with `linkforge:url:{shortCode}`, and redirects.
- **LinkForge Code Connection:** `UrlService.resolveRedirectUrl()` and `UrlCacheService`.
- **Follow-Up Questions:** How does cache-aside differ from read-through and write-through caching? Why doesn't LinkForge cache on `POST /api/v1/urls`?

### Q26. Why does `UrlCacheService.computeEffectiveTtl` cap TTL at `min(1 hour, expiresAt - now)`?
- **Simple Explanation:** If a link expires in 10 minutes, caching it for 1 hour would waste Redis memory or serve a dead link after expiration.
- **Interview-Ready Answer:** Bounding TTL to the remaining URL lifetime guarantees the cache never outlives the source-of-truth expiration, while the 1-hour ceiling evicts cold links automatically to keep Redis memory bounded. `UrlCacheService.get()` also checks `cached.expiresAt()` in memory as defense-in-depth against clock/sub-second TTL boundaries.
- **LinkForge Code Connection:** `UrlCacheService.computeEffectiveTtl()` (`src/main/java/com/linkforge/service/UrlCacheService.java`).
- **Follow-Up Questions:** What happens if a caller creates a link that expires in 500ms? (Spring Data Redis uses millisecond-precision `PSETEX` via `Duration`).

### Q27. Why does `UrlService.updateUrl` evict the Redis key using `TransactionSynchronization.afterCommit()`?
- **Simple Explanation:** If you delete the Redis key before PostgreSQL commits, another thread could read the old value and re-cache stale data.
- **Interview-Ready Answer:** Evicting inside an active transaction before commit creates a race window where a concurrent reader queries the pre-commit DB state and repopulates Redis with stale `active`/`expiresAt` data, or if the transaction rolls back, the cache was evicted unnecessarily. Registering `afterCommit` (with direct eviction fallback when no transaction synchronization is active) ensures Redis eviction runs only after durable DB commit.
- **LinkForge Code Connection:** `UrlService.evictAfterCommit()` (`src/main/java/com/linkforge/service/UrlService.java`).
- **Follow-Up Questions:** What can still happen if the app crashes right between PostgreSQL commit and `afterCommit` Redis deletion? How does the 1-hour TTL bound that inconsistency?

### Q28. How does LinkForge ensure a Redis outage does not take down URL redirection?
- **Simple Explanation:** All Redis calls catch runtime exceptions, log a warning, and transparently fall back to PostgreSQL.
- **Interview-Ready Answer:** `UrlCacheService` wraps `opsForValue().get`, `opsForValue().set`, and `delete` in `try/catch (RuntimeException)` blocks with `2000ms` timeouts, returning `Optional.empty()` on read failures and suppressing write/evict failures so `UrlService` serves redirects from PostgreSQL without exposing internal Redis errors. Additionally, Render's health probe targets `/actuator/health/liveness` rather than `/actuator/health` (which includes `RedisHealthIndicator`).
- **LinkForge Code Connection:** `UrlCacheService`, `UrlShorteningIntegrationTest`, and `Dockerfile` `HEALTHCHECK`.
- **Follow-Up Questions:** What is the risk of a thundering herd (cache stampede) when Redis fails over to PostgreSQL at high traffic? How would you mitigate it?

### Q29. What happens to `click_count` in LinkForge during a Redis cache hit, and what is the performance trade-off?
- **Simple Explanation:** Redis avoids the PostgreSQL `SELECT`, but LinkForge still executes a synchronous PostgreSQL `UPDATE` to increment `click_count`.
- **Interview-Ready Answer:** Synchronous `incrementClickCountByShortCode` preserves exact, strongly consistent counts in `GET /api/v1/urls/{shortCode}`, at the cost of one DB write per redirect. At higher scale, buffering increments in Redis (`INCR`) and flushing periodically—or emitting async click events to Kafka/SQS—decouples redirect latency from PostgreSQL write throughput.
- **LinkForge Code Connection:** `UrlService.resolveRedirectUrl()` and `UrlRepository.incrementClickCountByShortCode()`.
- **Follow-Up Questions:** What happens if you buffer clicks in Redis and Redis restarts without AOF/RDB persistence?

---

## Section 6: System Design (Questions 30–35)

### Q30. Why is LinkForge built as a modular monolith instead of separate microservices for shortening, redirecting, and analytics?
- **Simple Explanation:** For an early-stage service on free-tier hosting, one deployable process avoids network hops, distributed transactions, and extra operational overhead.
- **Interview-Ready Answer:** Microservices introduce serialization, service discovery, distributed tracing, and multi-container hosting costs that hurt latency and reliability at small scale. Packaging `UrlController`, `RedirectController`, `UrlService`, and `UrlCacheService` as clean modules inside one Spring Boot service keeps in-process calls at nanosecond overhead while preserving clear boundaries to extract a high-QPS redirect service later if needed.
- **LinkForge Code Connection:** Package layout under `com.linkforge.*` and single `Dockerfile`.
- **Follow-Up Questions:** Which component would you extract first if read traffic grew 100x over write traffic?

### Q31. Why did LinkForge avoid a distributed lock (like Redisson) when generating unique short codes?
- **Simple Explanation:** Checking a distributed lock on every URL creation adds latency and a Redis single point of failure when the PostgreSQL `UNIQUE` constraint already guarantees uniqueness.
- **Interview-Ready Answer:** With 56.8B codes and low collision probability, optimistic generation + PostgreSQL's `UNIQUE` index (`uk_urls_short_code`) + bounded retry requires only 1 DB write in the common case, zero Redis coordination on writes, and continues working even if Redis is completely down.
- **LinkForge Code Connection:** `UrlService.createShortUrl()` and `UrlCollisionConcurrencyTest`.
- **Follow-Up Questions:** When *would* a distributed lock or centralized key-generation service (KGS) become worthwhile?

### Q32. Identify the top bottlenecks if LinkForge scaled from 10 RPS to 50,000 RPS on `GET /{shortCode}`.
- **Simple Explanation:** Synchronous PostgreSQL `UPDATE` on every redirect, Hikari's 5-connection pool, single-instance Redis, and Render's single free-tier container would saturate quickly.
- **Interview-Ready Answer:**
  1. **Synchronous DB write on read path:** `incrementClickCountByShortCode` turns every `GET` into a PostgreSQL `UPDATE` row lock.
  2. **Hikari pool size (`5`):** Connection queue saturation under bursty traffic.
  3. **Cache penetration (404 flood):** Unknown random codes miss Redis and hit PostgreSQL every time (mitigated with negative caching or a Bloom filter).
  4. **Hot-key / single-region network latency:** Mitigated via read replicas / multi-region Redis / CDN edge redirects.
- **LinkForge Code Connection:** `UrlService.resolveRedirectUrl()`, `application-prod.yml`.
- **Follow-Up Questions:** How does negative caching (caching `"NOT_FOUND"` briefly) protect PostgreSQL from a flood of invalid short codes?

### Q33. How would you design the unfinished `ClickEvent` analytics pipeline cleanly without slowing down redirects?
- **Simple Explanation:** Publish click events to an asynchronous queue or in-memory buffer and batch-insert them into `click_events` in the background.
- **Interview-Ready Answer:** Instead of executing a second synchronous `INSERT INTO click_events` during `GET /{shortCode}`, push lightweight `{shortCode, clickedAt}` events into a bounded queue (or Kafka/SQS) and batch-insert using JDBC batching (`rewriteBatchedInserts=true`) to leverage `idx_click_events_short_code_clicked_at` efficiently.
- **LinkForge Code Connection:** `ClickEvent.java`, `ClickEventRepository.java`, `V1__init_schema.sql`.
- **Follow-Up Questions:** What happens if the async queue fills up during a traffic spike—drop analytics events or block redirects?

### Q34. How does `UrlValidator` protect LinkForge from open-redirect abuse and injection, and what is still missing?
- **Simple Explanation:** It blocks non-HTTP/HTTPS schemes like `javascript:` and `file:`, embedded credentials, invalid ports, and oversized strings.
- **Interview-Ready Answer:** `UrlValidator` enforces a strict scheme allowlist (`http`, `https`), valid URI/URL parsing, non-blank host, port `1..65535`, no `userInfo` (`user:pass@`), and max length `2048`. Missing defenses for production scale include rate limiting (`429`), domain reputation/blocklists for phishing URLs, and DNS-resolution checks against private/metadata IPs if the backend ever fetched target URLs.
- **LinkForge Code Connection:** `UrlValidator.validateAndNormalize()` (`src/main/java/com/linkforge/util/UrlValidator.java`).
- **Follow-Up Questions:** Why is rejecting `javascript:alert(1)` critical even though the redirect uses HTTP `302 Location`?

### Q35. Why does LinkForge return HTTP `302 Found` instead of `301 Moved Permanently` for short-link redirection?
- **Simple Explanation:** `301` tells browsers to cache the redirect permanently and bypass LinkForge on repeat clicks, breaking analytics and link deactivation.
- **Interview-Ready Answer:** With `301 Moved Permanently`, browsers and proxies cache the `Location` target indefinitely, causing subsequent clicks to skip `GET /{shortCode}`—so `clickCount` stops updating and `PATCH /api/v1/urls/{shortCode}` (`active=false`) won't stop cached clients. `302 Found` ensures clients keep hitting LinkForge for accurate tracking and lifecycle enforcement.
- **LinkForge Code Connection:** `RedirectController.redirect()` (`HttpStatus.FOUND`).
- **Follow-Up Questions:** When might a URL shortener intentionally choose `301` or `307`/`308` instead?

---

## Section 7: Testing & Deployment (Questions 36–40)

### Q36. Explain the difference between `@WebMvcTest`, `@DataJpaTest`, and `@SpringBootTest` in LinkForge's test suite.
- **Simple Explanation:** `@WebMvcTest` tests only web controllers, `@DataJpaTest` tests only JPA repositories/SQL, and `@SpringBootTest` boots the full application.
- **Interview-Ready Answer:** Testing slices keep feedback fast: `UrlControllerTest` and `RedirectControllerTest` use `@WebMvcTest` with `@MockitoBean UrlService` to verify routing, validation, and `GlobalExceptionHandler`; `UrlRepositoryTest` uses `@DataJpaTest` against Flyway + H2 `MODE=PostgreSQL` to verify constraints and atomic updates; `UrlShorteningIntegrationTest` uses `@SpringBootTest` + `MockMvc` for end-to-end wiring.
- **LinkForge Code Connection:** `UrlControllerTest`, `RedirectControllerTest`, `UrlRepositoryTest`, `UrlShorteningIntegrationTest`.
- **Follow-Up Questions:** Why do `@DataJpaTest` tests roll back automatically after each test method, and why did `UrlService.createShortUrl` need `saveAndFlush` in tests?

### Q37. How did you verify multi-threaded short-code collision handling deterministically in tests?
- **Simple Explanation:** Using a `CountDownLatch` to release threads simultaneously and mocking `ShortCodeGenerator` to force all threads onto `"col001"` first.
- **Interview-Ready Answer:** Standard multithreaded tests can miss race conditions if threads execute sequentially. `UrlCollisionConcurrencyTest` uses two `CountDownLatch` barriers (ready + start) across 4 threads while `@MockitoBean ShortCodeGenerator` forces all 4 threads to try `"col001"` simultaneously, proving `uk_urls_short_code` allows exactly 1 winner and the remaining 3 recover via bounded retry.
- **LinkForge Code Connection:** `UrlConcurrencyIntegrationTest` and `UrlCollisionConcurrencyTest`.
- **Follow-Up Questions:** What are the limitations of testing PostgreSQL constraints and Flyway migrations on H2 `MODE=PostgreSQL` vs. Testcontainers?

### Q38. How does LinkForge's multi-stage `Dockerfile` reduce image size and improve security?
- **Simple Explanation:** Stage 1 compiles the JAR with Maven and JDK 21; Stage 2 copies only the compiled JAR onto a slim JRE image and runs as a non-root user.
- **Interview-Ready Answer:** Separating `maven:3.9-eclipse-temurin-21-alpine` (build) from `eclipse-temurin:21-jre-alpine` (runtime) strips Maven, the JDK compiler, source code, and cached `~/.m2` dependencies from the final image, while `COPY pom.xml` + `mvn dependency:go-offline` maximizes Docker layer caching. Running as non-root `USER linkforge` minimizes container-escape blast radius.
- **LinkForge Code Connection:** `Dockerfile` and `.dockerignore`.
- **Follow-Up Questions:** Why does `Dockerfile` cap `MaxRAMPercentage=65.0` and `MaxMetaspaceSize=140m` instead of letting the JVM use 80–90% of a 512 MB container?

### Q39. How does `LinkForge` adapt to cloud environment differences across Render, Supabase, and Upstash?
- **Simple Explanation:** Environment variables control ports, profiles, database SSL, and Redis TLS without changing code or rebuilding the Docker image.
- **Interview-Ready Answer:** `application.yml` and `application-prod.yml` bind Render's dynamic `PORT`, require `DATABASE_URL` + `sslmode=require` over Supabase's IPv4 Session Pooler (`5432`), enable `REDIS_SSL` for Upstash TLS, and disable Swagger UI in `prod` (`SWAGGER_ENABLED=false`)—following Twelve-Factor App configuration principles.
- **LinkForge Code Connection:** `application.yml`, `application-prod.yml`, `.env.example`.
- **Follow-Up Questions:** Why does `Dockerfile` pass `-Duser.timezone=UTC` when running on Render?

### Q40. If you added a CI/CD pipeline (GitHub Actions) for LinkForge tomorrow, what stages would you include?
- **Simple Explanation:** Run unit/slice tests on every pull request, run Testcontainers against real PostgreSQL and Redis, build the Docker image, and only then deploy to Render.
- **Interview-Ready Answer:** A production CI/CD workflow would run: (1) `./mvnw verify` (unit + SpotBugs/Checkstyle + Testcontainers with real `postgres:16` and `redis:7`), (2) `docker build` + vulnerability scan (Trivy), (3) push tagged image to container registry or trigger Render deploy hook only on `main` after checks pass, and (4) post-deploy smoke test against `/actuator/health/liveness`.
- **LinkForge Code Connection:** `pom.xml`, `Dockerfile`, `.mvn/wrapper/maven-wrapper.properties`.
- **Follow-Up Questions:** Why should database migrations be backward-compatible (expand-and-contract) in zero-downtime CI/CD deployments?
