import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 1, // Single client IP generating high burst
  iterations: 80,
};

const BASE_URL = __ENV.TARGET_URL || 'http://localhost:8080';

export default function () {
  const payload = JSON.stringify({
    originalUrl: 'https://example.org/test-' + __ITER,
  });

  const params = {
    headers: { 'Content-Type': 'application/json' },
  };

  const res = http.post(`${BASE_URL}/api/v1/urls`, payload, params);

  // First 20 should succeed (limit = 20 / min for URL creations), subsequent should return 429
  if (__ITER < 20) {
    check(res, {
      'allowed under threshold': (r) => r.status === 201,
      'has remaining header': (r) => r.headers['X-Ratelimit-Remaining'] !== undefined,
    });
  } else {
    check(res, {
      'rate limited': (r) => r.status === 429,
      'has retry-after header': (r) => r.headers['Retry-After'] !== undefined,
    });
  }
}
