import http from 'k6/http';
import { check, fail } from 'k6';
import { SharedArray } from 'k6/data';
import { Rate, Trend } from 'k6/metrics';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const advanceCount = Number(__ENV.ADVANCE_COUNT || 100);
const duration = __ENV.DURATION || '60s';
const stageDuration = __ENV.STAGE_DURATION || '60s';
const preAllocatedVUs = Number(__ENV.PRE_ALLOCATED_VUS || 50);
const maxVUs = Number(__ENV.MAX_VUS || 200);
const testMode = __ENV.TEST_MODE || 'constant';
const summaryPath = __ENV.SUMMARY_PATH;
const rampStartRate = Number(__ENV.RAMP_START_RATE || 5);
const rampTargetRate = Number(__ENV.RAMP_TARGET_RATE || 300);
const rampDuration = __ENV.RAMP_DURATION || '6m';

const fixtures = new SharedArray('simulation fixtures', () => {
  if (!__ENV.DATA_FILE) {
    throw new Error('DATA_FILE is required.');
  }
  return JSON.parse(open(__ENV.DATA_FILE));
});

const advanceDuration = new Trend('advance_duration', true);
const advanceFailure = new Rate('advance_failure');

function createScenario() {
  if (testMode === 'linear-ramp') {
    return {
      executor: 'ramping-arrival-rate',
      startRate: rampStartRate,
      timeUnit: '1s',
      preAllocatedVUs,
      maxVUs,
      stages: [{ target: rampTargetRate, duration: rampDuration }],
      gracefulStop: '30s',
    };
  }

  if (testMode === 'ramp') {
    const rates = (__ENV.RAMP_RATES || '5,10,20,40,80')
      .split(',')
      .map((rate) => Number(rate.trim()));
    return {
      executor: 'ramping-arrival-rate',
      startRate: rates[0],
      timeUnit: '1s',
      preAllocatedVUs,
      maxVUs,
      stages: rates.map((rate) => ({ target: rate, duration: stageDuration })),
      gracefulStop: '30s',
    };
  }

  return {
    executor: 'constant-arrival-rate',
    rate: Number(__ENV.RATE || 5),
    timeUnit: '1s',
    duration,
    preAllocatedVUs,
    maxVUs,
    gracefulStop: '30s',
  };
}

export const options = {
  scenarios: {
    simulationAdvance: createScenario(),
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  systemTags: ['status', 'method', 'name', 'scenario'],
};

export default function () {
  if (__VU > fixtures.length) {
    fail(`VU ${__VU} has no dedicated simulation fixture.`);
  }

  const fixture = fixtures[__VU - 1];
  const idempotencyKey = `perf-${__VU}-${__ITER}-${Date.now()}-${Math.random()}`;
  const response = http.post(
    `${baseUrl}/api/simulations/${fixture.simulationId}/advance`,
    JSON.stringify({ count: advanceCount }),
    {
      headers: {
        Authorization: `Bearer ${fixture.token}`,
        'Content-Type': 'application/json',
        'Idempotency-Key': idempotencyKey,
      },
      tags: {
        name: 'simulation-advance',
        fixture: __ENV.FIXTURE_SCENARIO || 'unknown',
      },
    },
  );

  let validBody = false;
  if (response.status === 200) {
    try {
      const body = response.json();
      validBody = body?.data?.candlesByTimeframe?.['1m']?.length === advanceCount;
    } catch (error) {
      validBody = false;
    }
  }

  const valid = check(response, {
    'advance returns 200': (result) => result.status === 200,
    'advance returns requested candles': () => validBody,
  });
  advanceDuration.add(response.timings.duration);
  advanceFailure.add(!valid);
}

export function handleSummary(data) {
  if (!summaryPath) {
    return {};
  }
  return {
    [summaryPath]: JSON.stringify(data, null, 2),
  };
}
