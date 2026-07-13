import http from 'k6/http';
import { check, fail } from 'k6';
import { SharedArray } from 'k6/data';
import { Rate, Trend } from 'k6/metrics';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const duration = __ENV.DURATION || '60s';
const preAllocatedVUs = Number(__ENV.PRE_ALLOCATED_VUS || 20);
const maxVUs = Number(__ENV.MAX_VUS || 50);
const testMode = __ENV.TEST_MODE || 'constant';
const summaryPath = __ENV.SUMMARY_PATH;
const rampStartRate = Number(__ENV.RAMP_START_RATE || 1);
const rampTargetRate = Number(__ENV.RAMP_TARGET_RATE || 20);
const rampDuration = __ENV.RAMP_DURATION || '3m';

const fixtures = new SharedArray('simulation reconnect fixtures', () => {
  if (!__ENV.DATA_FILE) {
    throw new Error('DATA_FILE is required.');
  }
  return JSON.parse(open(__ENV.DATA_FILE));
});

const reconnectDuration = new Trend('reconnect_duration', true);
const reconnectFailure = new Rate('reconnect_failure');
const reconnectResponseBytes = new Trend('reconnect_response_bytes');

export const options = {
  scenarios: {
    simulationReconnect:
      testMode === 'linear-ramp'
        ? {
            executor: 'ramping-arrival-rate',
            startRate: rampStartRate,
            timeUnit: '1s',
            preAllocatedVUs,
            maxVUs,
            stages: [{ target: rampTargetRate, duration: rampDuration }],
            gracefulStop: '30s',
          }
        : {
            executor: 'constant-arrival-rate',
            rate: Number(__ENV.RATE || 1),
            timeUnit: '1s',
            duration,
            preAllocatedVUs,
            maxVUs,
            gracefulStop: '30s',
          },
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  systemTags: ['status', 'method', 'name', 'scenario'],
};

export default function () {
  if (__VU > fixtures.length) {
    fail(`VU ${__VU} has no dedicated simulation fixture.`);
  }

  const fixture = fixtures[__VU - 1];
  const response = http.get(`${baseUrl}/api/simulations/${fixture.simulationId}/candles`, {
    headers: {
      Authorization: `Bearer ${fixture.token}`,
    },
    tags: {
      name: 'simulation-candle-reconnect',
    },
  });

  let hasCandles = false;
  if (response.status === 200) {
    try {
      hasCandles = response.json()?.data?.candlesByTimeframe?.['1m']?.length > 0;
    } catch (error) {
      hasCandles = false;
    }
  }

  const valid = check(response, {
    'reconnect returns 200': (result) => result.status === 200,
    'reconnect returns candles': () => hasCandles,
  });
  reconnectDuration.add(response.timings.duration);
  reconnectFailure.add(!valid);
  reconnectResponseBytes.add(response.body?.length || 0);
}

export function handleSummary(data) {
  if (!summaryPath) {
    return {};
  }
  return {
    [summaryPath]: JSON.stringify(data, null, 2),
  };
}
