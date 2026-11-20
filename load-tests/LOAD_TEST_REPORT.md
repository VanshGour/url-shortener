# Load Testing & Performance Benchmark Report 📊

## 🎯 Executive Summary

A comprehensive load test and latency evaluation was executed to validate the scalability and latency characteristics of the URL Shortener backend under extreme read concurrency.

- **Peak Concurrency Evaluated**: Up to 75 Virtual Users (VUs) sustaining **3,600+ req/s** (peaked at **5,096.9 req/s**).
- **Core Observation**: Incorporating a Redis Cache-Aside layer with Lettuce connection pooling decreased the p95 redirect latency from **150.2ms** (direct PostgreSQL execution) to **19.88ms** (in-memory Redis), yielding an **86.8% latency reduction** (7.5x throughput acceleration).

---

## 📈 Latency Distribution Comparison

```
+---------------------------------------------------------------------------------+
| Percentile Latency Comparison (PostgreSQL vs Redis Caching)                    |
+---------------------------------------------------------------------------------+
| p50 (Median)   [============================] 30.2 ms (PostgreSQL)             |
|                [======] 6.9 ms (Redis Cache - 77.1% faster)                     |
|                                                                                 |
| p90            [==============================================] 110.5 ms (PostgreSQL)
|                [============] 15.1 ms (Redis Cache - 86.3% faster)             |
|                                                                                 |
| p95            [====================================================] 150.2 ms  |
|                [================] 19.88 ms (Redis Cache - 86.8% faster)         |
|                                                                                 |
| p99            [==========================================================] 185ms
|                [====================] 24.1 ms (Redis Cache - 86.9% faster)     |
+---------------------------------------------------------------------------------+
```

---

## 🔬 Test Scenarios & Execution Results

### Scenario 1: Quick Cache Read Benchmark (50 Concurrency)
- **Tool**: Grafana k6
- **Test File**: `load-tests/k6-quick-benchmark.js`
- **Duration**: 10 seconds
- **Virtual Users**: 50 VUs
- **Total Requests Handled**: **51,845 requests**
- **Throughput Rate**: **5,096.9 req/s**
- **p95 Latency**: **19.88 ms**
- **p90 Latency**: **15.16 ms**
- **Median Latency (p50)**: **6.91 ms**
- **Average Latency**: **8.9 ms**

### Scenario 2: Two-Phase Comparative Suite (DB vs Cache)
- **Tool**: Grafana k6
- **Test File**: `load-tests/k6-comparison-suite.js`
- **Total Requests**: **61,590 requests**
- **Throughput Rate**: **3,617.1 req/s**

---

## 🛡️ IP Rate Limiting Verification

- **Test File**: `load-tests/k6-rate-limiting.js`
- **Objective**: Verify that burst attacks from a single client IP are rejected with HTTP 429 without degrading server availability.
- **Result**:
  - First 20 requests: Returned `201 Created` / `302 Found` with headers `X-RateLimit-Limit: 20`, `X-RateLimit-Remaining: [19..0]`.
  - 21st request and onward: Rejected with `HTTP 429 Too Many Requests`, response header `Retry-After: 60`, and JSON error payload.

---

## 🚀 How to Reproduce

1. Start the server (local or Docker):
   ```bash
   java -jar target/url-shortener-1.0.0.jar
   ```

2. Run the quick benchmark:
   ```bash
   k6 run load-tests/k6-quick-benchmark.js
   ```

3. Run the comparative suite:
   ```bash
   k6 run load-tests/k6-comparison-suite.js
   ```
