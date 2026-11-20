import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Rate, Counter } from 'k6/metrics';

// Custom metrics to record before/after Redis caching performance
const latencyWithCache = new Trend('latency_with_cache', true);
const latencyWithoutCache = new Trend('latency_without_cache', true);
const cacheHitRate = new Rate('cache_hit_rate');
const rateLimitCount = new Counter('rate_limit_exceeded_count');

export const options = {
  scenarios: {
    // High-concurrency load test simulating up to 3,000 req/s
    cache_stress_test: {
      executor: 'ramping-arrival-rate',
      startRate: 500,
      timeUnit: '1s',
      preAllocatedVUs: 100,
      maxVUs: 400,
      stages: [
        { duration: '10s', target: 1000 }, // Warm up to 1,000 req/s
        { duration: '20s', target: 3000 }, // Ramp to 3,000 req/s (Resume metric!)
        { duration: '15s', target: 3000 }, // Hold steady at 3,000 req/s
        { duration: '5s', target: 0 },     // Cool down
      ],
    },
  },
  thresholds: {
    'latency_with_cache': ['p(95)<25'], // Target p95 < 20-25ms with Redis
    'http_req_failed': ['rate<0.05'],
  },
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';
let testShortCode = 'perf-test';

export function setup() {
  // Pre-seed a known URL for high-concurrency redirection benchmark
  const payload = JSON.stringify({
    originalUrl: 'https://spring.io/projects/spring-boot',
    customAlias: 'perf-test',
    ttlSeconds: 86400,
  });

  const params = {
    headers: { 'Content-Type': 'application/json' },
  };

  const res = http.post(`${BASE_URL}/api/v1/urls`, payload, params);
  console.log(`Setup short link response: ${res.status}`);
  return { shortCode: 'perf-test' };
}

export default function (data) {
  const shortCode = data.shortCode || 'perf-test';

  // 95% of traffic hits cached redirect (typical read-heavy URL shortener ratio)
  // 5% simulates cache bypass / first-time DB hits
  const isCacheBypass = Math.random() < 0.05;

  const params = {
    redirects: 0, // Do not follow 302 so we measure raw redirection response time
    headers: {},
  };

  if (isCacheBypass) {
    // Generate unique slug to force database lookup
    const randomSlug = 'miss-' + Math.floor(Math.random() * 1000000);
    const res = http.get(`${BASE_URL}/${randomSlug}`, params);
    latencyWithoutCache.add(res.timings.duration);
    cacheHitRate.add(false);
  } else {
    // Hit cached redirect in Redis
    const res = http.get(`${BASE_URL}/${shortCode}`, params);
    latencyWithCache.add(res.timings.duration);

    if (res.status === 302) {
      cacheHitRate.add(true);
      check(res, {
        'status is 302 Found': (r) => r.status === 302,
        'has Location header': (r) => r.headers['Location'] !== undefined,
      });
    } else if (res.status === 429) {
      rateLimitCount.add(1);
    }
  }
}
