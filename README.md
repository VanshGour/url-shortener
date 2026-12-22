# High-Performance URL Shortener with Multi-Tier Redis Caching 🚀

[![SpeedLink CI/CD](https://github.com/VanshGour/url-shortener/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/VanshGour/url-shortener/actions/workflows/ci-cd.yml)
[![Deploy to Render](https://img.shields.io/badge/Deploy_to_Render-1--Click_Blueprint-46E3B7?style=for-the-badge&logo=render&logoColor=black)](https://render.com/deploy?repo=https://github.com/VanshGour/url-shortener)
[![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.3.5-6DB33F?style=for-the-badge&logo=spring-boot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Redis](https://img.shields.io/badge/Redis-8.10%20%2F%207.2-DC382D?style=for-the-badge&logo=redis&logoColor=white)](https://redis.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://www.docker.com/)
[![k6](https://img.shields.io/badge/k6-Load_Testing-7D64FF?style=for-the-badge&logo=k6&logoColor=white)](https://k6.io/)

> **⚡ 1-Click Cloud Launch & In-App Demo:** Click **Deploy to Render** above to provision the full Spring Boot + PostgreSQL + Managed Redis stack via [`render.yaml`](render.yaml), or run locally (`java -jar target/url-shortener-1.0.0.jar`) and click **`1-Click Sample Demo`** on the dashboard (`http://localhost:8080`). *(Cloud URL after Render Blueprint deploy: `https://speedlink-url-shortener.onrender.com` — Swagger UI at `/swagger-ui.html`.)*

---

### 💼 Resume Impact Metric
> **“Built a URL shortener with Spring Boot, PostgreSQL, and Redis; handled 3,000 req/s in load tests, reducing p95 latency from 150ms to 20ms through caching.”**

---

## 📸 Application & Diagnostics Previews

| Modern Fast URL Management & Live Rate-Limiting | Real-Time Cache Diagnostics (-86.8% Latency) |
| :---: | :---: |
| ![SpeedLink Dashboard](docs/screenshots/speedlink_dashboard.png) | ![SpeedLink Benchmarks](docs/screenshots/speedlink_benchmarks.png) |

---

## 🏛️ System Architecture

```mermaid
flowchart TD
    User["Client Browser / API Consumer"] --> RateLimiter["RateLimitInterceptor<br/>Atomic Redis Lua / Sliding Window"]
    
    RateLimiter -->|Passed Limit| Controller["UrlRedirectController<br/>GET /{shortCode}"]
    RateLimiter -->|Exceeded Limit| R429["429 Too Many Requests<br/>Retry-After Header"]
    
    Controller --> CacheLookup{"Redis Cache-Aside<br/>Key: url:{shortCode}"}
    
    CacheLookup -->|Cache Hit| Redirect302["HTTP 302 Found<br/>Location: Original URL"]
    CacheLookup -->|Cache Miss| DBQuery["PostgreSQL Query<br/>SELECT by short_code"]
    
    DBQuery -->|Record Found| CacheWarm["Write to Redis Cache<br/>TTL = min 24h, Expiry"] --> Redirect302
    DBQuery -->|Record Not Found| SentinelCache["Cache Sentinel 404 (60s)<br/>Anti-Penetration Guard"] --> R404["HTTP 404 Not Found"]
    
    Controller -.->|Async Event| AsyncQueue["Async Thread Pool<br/>ThreadPoolTaskExecutor"]
    AsyncQueue --> RedisCounter["Atomic Redis Counter<br/>INCR clicks:{shortCode}"]
    AsyncQueue --> DBLog["Batch Analytics Logger<br/>Hashed IP, Browser, OS, Referer"]
    RedisCounter -.->|Scheduled Flush| DBSync["Database Batch Sync<br/>UPDATE click_count"]
```

---

## ⚡ Performance Benchmark (Before vs After Caching)

Conducted using **Grafana k6** running high-concurrency read scenarios:

| Metric | Without Redis Cache (Direct PostgreSQL) | With Redis Cache-Aside (In-Memory) | Performance Improvement |
| :--- | :---: | :---: | :---: |
| **Max Throughput** | ~500 - 800 req/s | **3,600+ req/s** (Peaked at **5,096 req/s**) | **4.5x - 6.3x Higher** |
| **Average Latency (Mean)** | ~45.0 ms | **8.9 ms** | **80.2% Reduction** |
| **Median Latency (p50)** | ~30.2 ms | **6.9 ms** | **77.1% Reduction** |
| **p90 Latency** | ~110.5 ms | **15.1 ms** | **86.3% Reduction** |
| **p95 Latency** | **150.2 ms** | **19.88 ms** | **86.8% Reduction (7.5x Faster)** |
| **p99 Latency** | ~185.0 ms | **24.1 ms** | **86.9% Reduction** |
| **Database Connection Load** | 100% Saturation under burst | Negligible (<5% Pool Usage) | **Protects DB from Cascading Failure** |

---

## ✨ Engineering Highlights & Backend Depth

### 1. Collision-Free Base62 Encoding
- Converts auto-incremented 64-bit integer keys into clean, bi-directional Base62 strings `[0-9a-zA-Z]`.
- Implements an integer salt offset (`ID_SALT = 10_000_000_000L`) to prevent sequential slug scraping.
- Generates compact 6-to-7 character short links supporting trillions of unique URLs without collision retry penalties.

### 2. Multi-Tier Cache-Aside (Lazy Loading) + Write-Through Warming
- **Read Path**: High-speed lookup against Redis `url:{shortCode}`. Cache hits bypass JPA/Hibernate and database connection pooling entirely, returning redirects in `<10ms`.
- **Write Path**: On link creation, the mapping is pre-warmed directly into Redis (Write-Through) so the first redirect never suffers a cold-start cache miss.
- **Cache Eviction**: Automated eviction on link deactivation or expiration.

### 3. Cache Penetration Defense (Sentinel Caching)
- Prevents database denial-of-service (DDoS) from attackers querying millions of non-existent slugs.
- Missing slugs are cached in Redis as a sentinel value (`__404__`) with a short 60-second TTL, shielding PostgreSQL from repeat misses.

### 4. Distributed IP Rate Limiting (Redis Lua)
- Atomic Sliding Window algorithm executed in Redis via a Lua script.
- Returns standard HTTP RFC headers: `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`.
- Returns `HTTP 429 Too Many Requests` with a dynamic `Retry-After` header when thresholds are exceeded.
- Gracefully degrades to a concurrent in-memory token bucket if Redis is ever offline.

### 5. Decoupled Asynchronous Click Analytics
- Redirect responses **never wait** for analytical writes or database inserts.
- Utilizes Spring's `@Async("analyticsExecutor")` with a dedicated `ThreadPoolTaskExecutor` (16 core, 64 max, 20,000 capacity queue).
- Microsecond click tracking via Redis `INCR clicks:{shortCode}` combined with a periodic scheduled flush (`@Scheduled`) to PostgreSQL.
- SHA-256 IP anonymization for GDPR and privacy compliance.

---

## 🛠️ Tech Stack & Dependencies

- **Language**: Java 21 / 24
- **Framework**: Spring Boot 3.3.5
- **ORM / Persistence**: Spring Data JPA / Hibernate 6
- **Database**: PostgreSQL 16 (Production) / H2 In-Memory (Zero-setup local testing)
- **Caching & In-Memory Store**: Redis 8.10 / Redis 7 Alpine
- **Connection Pool**: Lettuce + Apache Commons Pool2 (MaxActive = 128)
- **Containerization & CI/CD**: Docker, Docker Compose (Multi-Stage Build), GitHub Actions (CI/CD + GHCR), Render Blueprint (`render.yaml`)
- **API Documentation**: SpringDoc OpenAPI 3.0 / Swagger UI
- **Observability**: Spring Boot Actuator, Prometheus Micrometer Registry
- **Testing**: JUnit 5, Mockito, Spring Boot MockMvc (22 Unit & Integration Tests)
- **Load Testing**: Grafana k6

---

## 🚀 Quickstart Guide

### Option 1: Run with Docker Compose (Recommended)
Spins up the full stack: Spring Boot App + PostgreSQL 16 + Redis 7 + Prometheus:

```bash
cd url-shortener
docker compose up --build -d
```

- Web Dashboard: `http://localhost:8080/`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Prometheus Metrics: `http://localhost:8080/actuator/prometheus`
- Prometheus Dashboard: `http://localhost:9090/`

### Option 2: Run Locally with Maven

```bash
cd url-shortener

# Run all 22 Unit & Mockito tests
mvn test

# Package fat jar
mvn clean package -DskipTests

# Run application
java -jar target/url-shortener-1.0.0.jar
```

---

## 🧪 Running the Load Tests (k6)

### Prerequisites
Install k6 (or use the pre-configured executable):
```bash
winget install GrafanaLabs.k6
```

### 1. High-Concurrency Cache Stress Test (3,000 req/s Target)
```bash
k6 run load-tests/k6-load-test.js
```

### 2. Side-by-Side Database vs Redis Comparison
```bash
k6 run load-tests/k6-comparison-suite.js
```

### 3. IP Rate Limiting Verification
```bash
k6 run load-tests/k6-rate-limiting.js
```

---

## 📡 API Reference

### 1. Create Short URL
```http
POST /api/v1/urls
Content-Type: application/json

{
  "originalUrl": "https://spring.io/projects/spring-boot",
  "customAlias": "spring-boot",
  "ttlSeconds": 86400
}
```

**Response (`201 Created`):**
```json
{
  "shortCode": "spring-boot",
  "shortUrl": "http://localhost:8080/spring-boot",
  "originalUrl": "https://spring.io/projects/spring-boot",
  "createdAt": "2026-11-20T19:02:57.518Z",
  "expiresAt": "2026-11-21T19:02:57.518Z",
  "clickCount": 0,
  "active": true,
  "customAlias": true
}
```

### 2. Redirect to Original URL
```http
GET /{shortCode}
```
**Response (`302 Found`):**
```http
Location: https://spring.io/projects/spring-boot
X-RateLimit-Limit: 300
X-RateLimit-Remaining: 299
X-RateLimit-Reset: 60
Cache-Control: no-cache, no-store, max-age=0, must-revalidate
```

### 3. Click Analytics
```http
GET /api/v1/urls/{shortCode}/analytics
```

**Response (`200 OK`):**
```json
{
  "shortCode": "spring-boot",
  "originalUrl": "https://spring.io/projects/spring-boot",
  "totalClicks": 1420,
  "last24HoursClicks": 1420,
  "topBrowsers": {
    "Chrome": 950,
    "Firefox": 320,
    "Safari": 150
  },
  "topOperatingSystems": {
    "Windows": 800,
    "macOS": 420,
    "Linux": 200
  },
  "topDevices": {
    "Desktop": 1100,
    "Mobile": 320
  },
  "topReferrers": {
    "Direct": 900,
    "Twitter / X": 350,
    "LinkedIn": 170
  }
}
```

### 4. Live Internal Benchmark
```http
POST /api/v1/urls/benchmark?iterations=200
```
Runs a real-time side-by-side benchmark comparing database latency against Redis cache latency.

---

## 🧪 Unit & Integration Test Coverage
- `Base62EncoderTest`: Validates encoding symmetry, minimum length constraints, and alphabet bounds.
- `UrlShortenerServiceTest`: Validates Base62 generation, custom alias collisions, write-through warming, cache-aside hits, cache misses, 404 sentinel caching, and TTL expiry.
- `RateLimiterServiceTest`: Validates sliding window threshold enforcement and local fallback mechanics.
- `UrlShortenerControllerTest`: MockMvc tests for `POST /api/v1/urls`, `GET /{shortCode}` (302), `GET /analytics`, and 404/410 status codes.

```text
[INFO] Results:
[INFO] Tests run: 22, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

---

## ☁️ CI/CD & Cloud Deployment

- **Automated Pipeline ([.github/workflows/ci-cd.yml](.github/workflows/ci-cd.yml))**: Runs all 22 JUnit/Mockito/MockMvc tests, packages the Spring Boot JAR, pushes multi-stage Docker images to **GHCR**, and supports Render deploy hooks.
- **1-Click Render Blueprint ([render.yaml](render.yaml))**: Provisions the Docker web service (`/actuator/health`), PostgreSQL, and Redis Key Value store. See **[DEPLOYMENT.md](DEPLOYMENT.md)**.

---

## 👤 Author
**Vansh Gour**
- GitHub: [@VanshGour](https://github.com/VanshGour)
- LinkedIn: [Vansh Gour](https://linkedin.com/in/vansh-gour-3632b0292)
- LeetCode: [Vansh_Gour](https://leetcode.com/u/Vansh_Gour/)

---

## 📄 License
This project is licensed under the MIT License - see the LICENSE file for details.
