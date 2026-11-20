import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend } from 'k6/metrics';

const dbLatency = new Trend('db_latency_without_cache', true);
const cacheLatency = new Trend('redis_latency_with_cache', true);

export const options = {
  scenarios: {
    // Scenario 1: Direct Database Lookups (Cache Miss / Bypassed)
    database_test: {
      executor: 'constant-vus',
      vus: 25,
      duration: '8s',
      exec: 'testDatabase',
    },
    // Scenario 2: Redis Cached Lookups
    redis_test: {
      executor: 'constant-vus',
      vus: 50,
      duration: '8s',
      startTime: '9s',
      exec: 'testRedisCache',
    },
  },
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export function setup() {
  const payload = JSON.stringify({
    originalUrl: 'https://docs.spring.io/spring-boot/docs/current/reference/html/',
    customAlias: 'redis-cached-link',
    ttlSeconds: 86400,
  });

  http.post(`${BASE_URL}/api/v1/urls`, payload, {
    headers: { 'Content-Type': 'application/json' },
  });

  return { shortCode: 'redis-cached-link' };
}

export function testDatabase() {
  // Queries non-cached target to force database read and Hibernate entity hydration
  const randomSlug = 'db-' + (__VU * 10000 + __ITER);
  const clientIp = `172.16.${__VU % 250}.1`;

  const res = http.get(`${BASE_URL}/${randomSlug}`, {
    redirects: 0,
    headers: {
      'X-Forwarded-For': clientIp,
    },
  });

  dbLatency.add(res.timings.duration);
}

export function testRedisCache(data) {
  // Hits warm Redis in-memory key
  const clientIp = `192.168.${__VU % 250}.${Math.floor(__ITER / 250) + 1}`;

  const res = http.get(`${BASE_URL}/${data.shortCode}`, {
    redirects: 0,
    headers: {
      'X-Forwarded-For': clientIp,
    },
  });

  cacheLatency.add(res.timings.duration);

  check(res, {
    'status is 302': (r) => r.status === 302,
  });
}
