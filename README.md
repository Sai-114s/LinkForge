# LinkForge

> A Java 21 + Spring Boot 3 modular-monolith URL shortening backend powered by PostgreSQL, Flyway, and Redis cache-aside resolution.

## 1. Project Overview

LinkForge converts long HTTP/HTTPS URLs into compact 6-character Base62 short links, resolves short codes with low-latency HTTP `302` redirects using a Redis cache-aside layer backed by PostgreSQL, tracks redirect click counts atomically, and exposes metadata and status-management APIs.

## 2. Problem Statement

Long URLs are hard to share, break across messaging platforms, and provide no visibility into click activity. Naively querying a relational database on every redirect creates unnecessary read load and latency spikes under bursty traffic, while naive random short-code generation risks duplicate-key race conditions under concurrent writes. LinkForge addresses these challenges with:
- Cryptographically random Base62 short codes (`SecureRandom`) backed by a PostgreSQL `UNIQUE` constraint and bounded retry logic.
- Cache-aside lookups in Redis (`linkforge:url:{shortCode}`) with expiration-aware TTLs and automatic PostgreSQL fallback when Redis is unavailable.
- Deterministic database schema management via Flyway migrations.

## 3. Features

### Implemented
- **User Authentication & JWT Security (`/api/v1/auth/register`, `/login`, `/me`):** BCrypt password hashing, stateless HMAC-SHA256 JWT authentication, and CORS configuration.
- **User-Specific URL Ownership (`GET/POST /api/v1/urls`, `GET/PATCH/DELETE /api/v1/urls/{shortCode}`):** Authenticated users manage their own private links with pagination, sorting, search, status/expiration updates, and deletion.
- **Short URL Creation:** Validates HTTP/HTTPS URLs (rejecting empty, malformed, oversized, credential-embedded, and unsafe scheme URLs like `javascript:` / `file:`), generates 6-character Base62 codes with up to 5 collision retries, and returns full short URLs built from `APP_BASE_URL`.
- **Public HTTP 302 Redirection (`GET /{shortCode}`):** Checks Redis first, falls back to PostgreSQL on cache miss or Redis outage, validates active status and expiration, atomically increments `click_count`, records `ClickEvent` rows, and redirects via `302 Found`.
- **Click Analytics (`GET /api/v1/urls/{shortCode}/analytics`):** Owner-restricted analytics returning total clicks, created/last-clicked timestamps, and daily click counts backed by `click_events`.
- **Redis-Backed Rate Limiting:** Protects `/api/v1/auth/register` (5/IP/hr), `/api/v1/auth/login` (10/IP/15m), and `/api/v1/urls` (30/user/hr) with HTTP `429` responses and Bucket4j in-memory fallback.
- **React + TypeScript SaaS Frontend (`frontend/`):** Landing page, login/register, dashboard, link management table, Recharts analytics view, and settings.
- **Centralized Error Handling & OpenAPI Docs:** Consistent `ApiErrorResponse` payloads via `@RestControllerAdvice` plus Swagger UI (`/swagger-ui/index.html`) and Actuator probes (`/actuator/health`).
- **Cloud-Ready Packaging:** Multi-stage Dockerfiles for backend and Nginx-served frontend, Flyway migrations (`V1`–`V3`), AWS EC2 + RDS Compose stack (`docker-compose.aws.yml`), and Render/Supabase/Upstash support.

### Planned / Remaining
- **Custom Vanity Aliases & Refresh Tokens:** Custom user-defined short codes and refresh-token rotation are not implemented yet.

## 4. Technology Stack

- **Language & Runtime:** Java 21 (`--release 21`)
- **Framework:** Spring Boot 3.5.16 (Spring Web, Spring Data JPA, Spring Data Redis, Bean Validation, Spring Boot Actuator)
- **Database & Migrations:** PostgreSQL (Supabase-ready with `sslmode=require`), Flyway (`flyway-core`, `flyway-database-postgresql`)
- **Caching:** Redis via Lettuce (Upstash TLS-ready)
- **API Documentation:** Springdoc OpenAPI 2.8.17 (Swagger UI)
- **Testing:** JUnit 5, Mockito, Spring Boot Test, MockMvc, H2 (in-memory PostgreSQL mode for tests)
- **Containerization:** Multi-stage Docker (`maven:3.9-eclipse-temurin-21-alpine` → `eclipse-temurin:21-jre-alpine`)

## 5. Architecture Diagram

```mermaid
flowchart LR
    Browser["Browser / React SPA"] -->|"Port 80 (Nginx Reverse Proxy)"| Nginx["Nginx Frontend Container"]
    Nginx -->|"/api/v1/auth/*"| AuthCtrl["AuthController"]
    Nginx -->|"/api/v1/urls/*"| UrlCtrl["UrlController"]
    Nginx -->|"GET /{shortCode}"| RedirCtrl["RedirectController"]
    AuthCtrl --> Sec["JwtAuthenticationFilter & RateLimitFilter"]
    UrlCtrl --> Sec
    Sec --> Service["UrlService & AuthService"]
    RedirCtrl --> Service
    Service --> Cache["UrlCacheService & RateLimitService"]
    Cache --> Redis[("Redis")]
    Service --> Repo["JPA Repositories (Url, User, ClickEvent)"]
    Repo --> Postgres[("PostgreSQL (RDS / Local)")]
```

## 6. Database Schema

Managed by Flyway ([V1__init_schema.sql](file:///d:/sai%20notes%20and%20projects/projects/url%20shortner/src/main/resources/db/migration/V1__init_schema.sql)) with Hibernate `ddl-auto: validate`:

| Table | Columns | Constraints & Indexes |
| --- | --- | --- |
| `urls` | `id` (PK), `original_url` (`VARCHAR(2048)`), `short_code` (`VARCHAR(32)`), `created_at`, `expires_at`, `click_count`, `active` | `uk_urls_short_code` (`UNIQUE(short_code)`), `idx_urls_active_expires_at`, `idx_urls_created_at` |
| `click_events` | `id` (PK), `url_id` (FK), `short_code` (`VARCHAR(32)`), `clicked_at` | `fk_click_events_url` (`url_id -> urls.id`), `idx_click_events_url_id`, `idx_click_events_short_code_clicked_at`, `idx_click_events_clicked_at` |

## 7. API Endpoint Documentation

| Method | Path | Description | Status Codes |
| --- | --- | --- | --- |
| `POST` | `/api/v1/urls` | Create a new short URL | `201`, `400`, `415`, `500` |
| `GET` | `/{shortCode}` | Redirect to original URL (`Location` header) | `302`, `404`, `410` |
| `GET` | `/api/v1/urls/{shortCode}` | Retrieve short URL details & click count | `200`, `404` |
| `PATCH` | `/api/v1/urls/{shortCode}` | Update `active` status or `expiresAt` (evicts Redis) | `200`, `400`, `404` |
| `GET` | `/api/v1/system/status` | Foundational service status | `200` |
| `GET` | `/actuator/health` | Health summary (`/liveness` and `/readiness` probes) | `200`, `503` |
| `GET` | `/swagger-ui.html` | Swagger UI (enabled in `dev`) | `200` |

## 8. Example Requests and Responses

### Create Short URL (`POST /api/v1/urls`)

Request:
```json
{
  "originalUrl": "https://example.com/products/electronics"
}
```

Response (`201 Created`):
```json
{
  "shortCode": "aB92xK",
  "shortUrl": "http://localhost:8080/aB92xK",
  "originalUrl": "https://example.com/products/electronics",
  "createdAt": "2026-12-10T10:30:00",
  "expiresAt": null
}
```

### Get URL Details (`GET /api/v1/urls/aB92xK`)

Response (`200 OK`):
```json
{
  "shortCode": "aB92xK",
  "shortUrl": "http://localhost:8080/aB92xK",
  "originalUrl": "https://example.com/products/electronics",
  "createdAt": "2026-12-10T10:30:00",
  "expiresAt": null,
  "clickCount": 1,
  "active": true
}
```

### Validation / Error Response (`400 Bad Request` / `404` / `410`)

```json
{
  "timestamp": "2026-12-10T10:31:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Only HTTP and HTTPS URLs are allowed",
  "path": "/api/v1/urls",
  "validationErrors": {}
}
```

## 9. Local Installation Instructions

### Prerequisites
- JDK 21+
- PostgreSQL 15+ (running on `localhost:5432`, database `linkforge`)
- Redis 7+ (optional for resilience; if absent, LinkForge logs a warning and falls back to PostgreSQL)

### Run Locally
```bash
# Linux / macOS
./mvnw spring-boot:run
```

```powershell
# Windows PowerShell
.\mvnw.cmd spring-boot:run
```

## 10. Docker Instructions

```bash
docker build -t linkforge:latest .
docker run -p 8080:8080 \
  -e SPRING_PROFILES_ACTIVE=prod \
  -e PORT=8080 \
  -e DATABASE_URL="jdbc:postgresql://host.docker.internal:5432/linkforge?sslmode=disable" \
  -e DATABASE_USERNAME=linkforge \
  -e DATABASE_PASSWORD=your_password \
  -e REDIS_HOST=host.docker.internal \
  -e REDIS_PORT=6379 \
  -e REDIS_SSL=false \
  -e APP_BASE_URL=http://localhost:8080 \
  linkforge:latest
```

## 11. Cloud Deployment Instructions (Render + Supabase + Upstash)

> **Free-Tier Limits vs. Guaranteed Availability:** Free-tier plans do not provide SLAs. Render Free Web Services sleep after ~15 minutes of inactivity (30–60s cold starts) and limit RAM to 512 MB; Supabase Free limits storage/connections and pauses inactive projects; Upstash Free caps daily commands.

1. **Create Supabase Project:** Create a project on [Supabase](https://supabase.com/), open **Connect → Session Pooler (port `5432`)** (required for IPv4 compatibility on Render and Flyway advisory locks), and note `DATABASE_URL` (`jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`), `DATABASE_USERNAME` (`postgres.<project-ref>`), and `DATABASE_PASSWORD`.
2. **Create Upstash Redis:** Create a free Redis database with TLS enabled on [Upstash](https://upstash.com/) in the same region and copy `REDIS_HOST`, `REDIS_PORT` (`6379`), and `REDIS_PASSWORD`.
3. **Connect GitHub to Render:** Push the repo (ensuring `.env` is excluded), create a **Web Service** on [Render](https://render.com/), choose **Docker** runtime and **Free** tier, and set Health Check Path to `/actuator/health/liveness`.
4. **Configure Environment Variables:** Set `SPRING_PROFILES_ACTIVE=prod`, `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_SSL=true`, and `APP_BASE_URL=https://<your-service>.onrender.com`.
5. **Deploy & Verify:** Trigger deploy, confirm Flyway runs `V1__init_schema.sql` in logs, and verify `/actuator/health`, `POST /api/v1/urls`, and `GET /{shortCode}`.

### AWS Free Tier Deployment (EC2 + RDS)

LinkForge also includes `docker-compose.aws.yml`, `frontend/Dockerfile`, `frontend/nginx.conf`, and `.env.aws.example` for single-command deployment on an AWS Free Tier EC2 instance (`t3.micro` / `t2.micro`) with Amazon RDS PostgreSQL (`db.t4g.micro`):

1. **Amazon RDS (PostgreSQL):** Create a Free Tier PostgreSQL instance (`db.t4g.micro`), note the endpoint, and use **Actions → Set up EC2 connection** to allow port `5432` from your EC2 instance.
2. **Amazon EC2 (Ubuntu 24.04, `t3.micro`):** Open ports `22` (SSH), `80` (HTTP), and `443` (HTTPS), install `docker.io` and `docker-compose-v2`, and clone this repository.
3. **Configure & Start:** Copy `.env.aws.example` to `.env.aws`, set `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `APP_BASE_URL`, `CORS_ALLOWED_ORIGINS`, and `JWT_SECRET`, then run:
   ```bash
   docker compose --env-file .env.aws -f docker-compose.aws.yml up -d --build
   ```
4. **Architecture:** Nginx (`linkforge-frontend`) serves the React SPA on port `80` and reverse-proxies `/api/`, `/actuator/`, `/swagger-ui/`, `/v3/api-docs`, and `/{shortCode}` redirects to `linkforge-app:8080`, backed by `linkforge-redis` and Amazon RDS.

## 12. Environment Variables

| Variable | Description | Default (`dev`) | Required (`prod`) |
| --- | --- | --- | --- |
| `SPRING_PROFILES_ACTIVE` | Active Spring profile (`dev` or `prod`) | `dev` | Yes (`prod`) |
| `PORT` | HTTP server port (set by Render) | `10000` | No (`10000`) |
| `DATABASE_URL` | JDBC PostgreSQL connection URL | `jdbc:postgresql://localhost:5432/linkforge` | Yes |
| `DATABASE_USERNAME` | PostgreSQL username | `linkforge` | Yes |
| `DATABASE_PASSWORD` | PostgreSQL password | *(empty)* | Yes |
| `DB_SSL_MODE` | Hikari PostgreSQL SSL mode | *(driver default)* | No (`require`) |
| `REDIS_URL` | Optional full Redis URL (e.g. Upstash `rediss://default:password@host:6379`) | *(unset)* | Recommended (or `REDIS_HOST`) |
| `REDIS_HOST` | Redis hostname (used when `REDIS_URL` is unset) | `localhost` | Yes (if `REDIS_URL` unset) |
| `REDIS_PORT` | Redis port | `6379` | No (`6379`) |
| `REDIS_PASSWORD` | Redis password | *(empty)* | No |
| `REDIS_SSL` | Enable TLS for Redis (`true` for Upstash) | `false` | No (`false`) |
| `REDIS_CACHE_ENABLED` | Toggle Redis cache-aside lookup | `true` | No (`true`) |
| `LINKFORGE_CACHE_TTL` | Default cache TTL | `1h` | No (`1h`) |
| `APP_BASE_URL` | Public base URL for generated `shortUrl` | `http://localhost:8080` | Yes |
| `LINKFORGE_SHORT_CODE_LENGTH` | Base62 short-code length | `6` | No (`6`) |
| `SWAGGER_ENABLED` | Enable OpenAPI / Swagger UI in `prod` | `true` (`dev`) | No (`false`) |

## 13. Testing Instructions

The automated suite runs unit, `@WebMvcTest`, `@DataJpaTest` (with Flyway + H2 `MODE=PostgreSQL`), concurrency, and `@SpringBootTest` integration tests:

```powershell
.\mvnw.cmd clean verify
```

To benchmark repeated `GET /{shortCode}` latency against live PostgreSQL + Redis with caching toggled (`REDIS_CACHE_ENABLED=false` vs `true`), run [benchmark-redirect.ps1](file:///d:/sai%20notes%20and%20projects/projects/url%20shortner/scripts/benchmark-redirect.ps1) or [benchmark-redirect.sh](file:///d:/sai%20notes%20and%20projects/projects/url%20shortner/scripts/benchmark-redirect.sh).

## 14. API Examples (`curl`)

```bash
# Create short URL
curl -i -X POST http://localhost:8080/api/v1/urls \
  -H "Content-Type: application/json" \
  -d '{"originalUrl": "https://example.com/products/electronics"}'

# Redirect (inspect HTTP 302 Location header)
curl -i http://localhost:8080/aB92xK

# Get URL metadata and click count
curl -i http://localhost:8080/api/v1/urls/aB92xK

# Deactivate link and evict Redis cache
curl -i -X PATCH http://localhost:8080/api/v1/urls/aB92xK \
  -H "Content-Type: application/json" \
  -d '{"active": false}'
```

## 15. Limitations

- **Click Counter Write Amplification:** Cache hits skip the PostgreSQL `SELECT`, but still execute a synchronous `UPDATE urls SET click_count = click_count + 1` on every redirect.
- **No Click-Event Recording Yet:** `ClickEvent` rows are not written on redirect and no time-series analytics endpoints exist yet.
- **No SSRF IP-Range Filtering or Rate Limiting:** `UrlValidator` validates scheme/syntax/host/port/credentials, but does not resolve DNS to block private/loopback IP ranges or rate-limit requests.
- **No Automated CI/CD or Testcontainers:** Tests validate against H2 `MODE=PostgreSQL` and mocked Redis; no GitHub Actions workflow is configured yet.
- **LocalDateTime Without Timezone:** Timestamps use `LocalDateTime` (`TIMESTAMP WITHOUT TIME ZONE`), relying on `-Duser.timezone=UTC` in Docker for consistency.

## 16. Future Enhancements

1. Persist `ClickEvent` records asynchronously (buffered batch writes or message queue) and expose time-series analytics endpoints.
2. Buffer `click_count` increments in Redis (`INCR`) and flush periodically to PostgreSQL to eliminate DB writes on the redirect hot path.
3. Add Bucket4j/Redis token-bucket rate limiting, custom short-code aliases, and user authentication.
4. Add Testcontainers integration tests for real PostgreSQL + Redis and a GitHub Actions CI workflow.
5. Migrate `LocalDateTime` fields to `Instant` / `TIMESTAMPTZ` for explicit timezone safety.
