import http from 'k6/http';
import { check } from 'k6';
import { Trend } from 'k6/metrics';

const cachedLatency = new Trend('redis_cache_p95', true);

export const options = {
  vus: 30,
  duration: '10s',
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export function setup() {
  const payload = JSON.stringify({
    originalUrl: 'https://docs.spring.io/spring-boot/docs/current/reference/html/',
    customAlias: 'k6-benchmark',
    ttlSeconds: 3600,
  });

  http.post(`${BASE_URL}/api/v1/urls`, payload, {
    headers: { 'Content-Type': 'application/json' },
  });

  return { code: 'k6-benchmark' };
}

export default function (data) {
  // Simulate distinct client IPs per virtual user so rate limiting per IP is cleanly respected
  const clientIp = `10.0.${Math.floor(__VU / 256)}.${__VU % 256}`;

  const res = http.get(`${BASE_URL}/${data.code}`, {
    redirects: 0,
    headers: {
      'X-Forwarded-For': clientIp,
    },
  });

  cachedLatency.add(res.timings.duration);

  check(res, {
    'status is 302 or allowed': (r) => r.status === 302 || r.status === 429,
    'status is 302': (r) => r.status === 302,
  });
}
