// k6 load test for the SDUI BFF
// Run: k6 run load_test.js --vus 50 --duration 60s
// With summary: k6 run --out json=results.json load_test.js

import http from "k6/http";
import { check, sleep, group } from "k6";
import { Rate, Trend, Counter } from "k6/metrics";
import { randomItem } from "https://jslib.k6.io/k6-utils/1.4.0/index.js";

// ─────────────────────────────────────────────
// CUSTOM METRICS
// ─────────────────────────────────────────────

const errorRate = new Rate("error_rate");
const compositionTime = new Trend("composition_time_ms", true);
const payloadSize = new Trend("payload_size_bytes", true);
const cacheHitRate = new Rate("cache_hit_rate");
const screenRequestsTotal = new Counter("screen_requests_total");

// ─────────────────────────────────────────────
// TEST SCENARIOS
// ─────────────────────────────────────────────

export const options = {
  scenarios: {
    // Scenario 1: Steady load — simulates normal traffic
    steady_load: {
      executor: "constant-vus",
      vus: 50,
      duration: "60s",
      tags: { scenario: "steady" },
    },
    // Scenario 2: Ramp up — simulates morning rush / app release spike
    ramp_up: {
      executor: "ramping-vus",
      startVUs: 0,
      stages: [
        { duration: "20s", target: 100 },  // ramp to 100 users
        { duration: "30s", target: 100 },  // hold at 100
        { duration: "10s", target: 0 },    // ramp down
      ],
      startTime: "70s", // starts after steady_load
      tags: { scenario: "ramp_up" },
    },
    // Scenario 3: Spike — simulates viral moment
    spike: {
      executor: "constant-vus",
      vus: 500,
      duration: "10s",
      startTime: "130s",
      tags: { scenario: "spike" },
    },
  },

  thresholds: {
    // 95th percentile response time < 200ms
    http_req_duration: ["p(95)<200", "p(99)<500"],
    // Error rate < 1%
    error_rate: ["rate<0.01"],
    // Composition time < 100ms (server-side, extracted from response header)
    composition_time_ms: ["p(95)<100"],
    // All requests must complete
    http_req_failed: ["rate<0.01"],
  },
};

// ─────────────────────────────────────────────
// VIRTUAL USER BEHAVIOUR
// ─────────────────────────────────────────────

const BASE_URL = __ENV.BASE_URL || "http://localhost:8080";

// Realistic user pool — varied IDs to exercise personalization + cache segmentation
const USER_IDS = Array.from({ length: 1000 }, (_, i) => `load_test_user_${i}`);
const PLATFORMS = ["android", "ios"];
const APP_VERSIONS = ["1.0.0", "1.1.0", "2.0.0"];

export default function () {
  const userId = randomItem(USER_IDS);
  const platform = randomItem(PLATFORMS);
  const appVersion = randomItem(APP_VERSIONS);

  const headers = {
    "X-User-ID": userId,
    "X-Platform": platform,
    "X-App-Version": appVersion,
    "X-Schema-Version": "2.1.0",
    "Accept-Encoding": "gzip",
  };

  group("home_screen", () => {
    const res = http.get(`${BASE_URL}/v1/screen/home`, {
      headers,
      tags: { name: "home_screen" },
    });

    screenRequestsTotal.add(1);

    const success = check(res, {
      "status is 200": (r) => r.status === 200,
      "has schema_version": (r) => {
        try {
          const body = JSON.parse(r.body);
          return body.schema_version !== undefined;
        } catch {
          return false;
        }
      },
      "has screen object": (r) => {
        try {
          const body = JSON.parse(r.body);
          return body.screen && body.screen.type === "container";
        } catch {
          return false;
        }
      },
      "response time < 200ms": (r) => r.timings.duration < 200,
      "payload < 50KB uncompressed": (r) => r.body.length < 50 * 1024,
    });

    errorRate.add(!success);
    payloadSize.add(res.body.length);

    // Extract server-side composition time from custom header (if present)
    const serverTime = res.headers["X-Composition-Time-Ms"];
    if (serverTime) {
      compositionTime.add(parseFloat(serverTime));
    }

    // Check cache header to measure cache hit rate
    const cacheStatus = res.headers["X-Cache-Status"] || "";
    cacheHitRate.add(cacheStatus === "HIT");
  });

  // Simulate pagination — user scrolls to end of a recommendation row
  group("pagination", () => {
    // Only 20% of users paginate (realistic scroll behaviour)
    if (Math.random() > 0.2) return;

    const res = http.get(
      `${BASE_URL}/v1/recommendations/row_recs_scifi?page=2&page_size=10`,
      {
        headers,
        tags: { name: "pagination" },
      }
    );

    check(res, {
      "pagination status 200": (r) => r.status === 200,
      "pagination has items": (r) => {
        try {
          const body = JSON.parse(r.body);
          return Array.isArray(body.items);
        } catch {
          return false;
        }
      },
    });
  });

  // Simulate experiment event reporting — all users report exposures
  group("experiment_events", () => {
    const payload = JSON.stringify({
      exposures: [{
        user_id: userId,
        experiment_name: "hero_banner_experiment",
        variant: Math.random() > 0.5 ? "variant_b" : "control",
        platform,
        app_version: appVersion,
        occurred_at: new Date().toISOString(),
      }],
    });

    const res = http.post(
      `${BASE_URL}/v1/experiments/events`,
      payload,
      {
        headers: { ...headers, "Content-Type": "application/json" },
        tags: { name: "experiment_events" },
      }
    );

    check(res, {
      "events accepted": (r) => r.status === 202,
    });
  });

  // Think time: 1-3s between requests (realistic user behaviour)
  sleep(1 + Math.random() * 2);
}

// ─────────────────────────────────────────────
// SETUP — runs once before all VUs start
// ─────────────────────────────────────────────

export function setup() {
  // Verify server is up before starting load test
  const res = http.get(`${BASE_URL}/health`);
  if (res.status !== 200) {
    throw new Error(`Server health check failed: ${res.status}`);
  }
  console.log("Server is healthy — starting load test");
  return { startedAt: new Date().toISOString() };
}

// ─────────────────────────────────────────────
// TEARDOWN — runs once after all VUs finish
// ─────────────────────────────────────────────

export function teardown(data) {
  console.log(`Load test complete. Started at: ${data.startedAt}`);
}
