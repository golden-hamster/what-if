import http from 'k6/http';
import { check, fail } from 'k6';
import { SharedArray } from 'k6/data';
import { Rate, Trend } from 'k6/metrics';

const baseUrl = __ENV.BASE_URL || 'http://localhost:8080';
const strategy = __ENV.STRATEGY || 'keyset';
const pageSize = Number(__ENV.PAGE_SIZE || 500);
const pageDepthDays = Number(__ENV.PAGE_DEPTH_DAYS || 100);
const preAllocatedVUs = Number(__ENV.PRE_ALLOCATED_VUS || 20);
const maxVUs = Number(__ENV.MAX_VUS || 50);
const rampStartRate = Number(__ENV.RAMP_START_RATE || 1);
const rampTargetRate = Number(__ENV.RAMP_TARGET_RATE || 20);
const rampDuration = __ENV.RAMP_DURATION || '3m';
const summaryPath = __ENV.SUMMARY_PATH;

const fixtures = new SharedArray('simulation pagination fixtures', () => {
  if (!__ENV.DATA_FILE) {
    throw new Error('DATA_FILE is required.');
  }
  return JSON.parse(open(__ENV.DATA_FILE));
});

const paginationDuration = new Trend('pagination_duration', true);
const paginationFailure = new Rate('pagination_failure');
const paginationResponseBytes = new Trend('pagination_response_bytes');

export const options = {
  scenarios: {
    deepHistoricalPage: {
      executor: 'ramping-arrival-rate',
      startRate: rampStartRate,
      timeUnit: '1s',
      preAllocatedVUs,
      maxVUs,
      stages: [{ target: rampTargetRate, duration: rampDuration }],
      gracefulStop: '30s',
    },
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  systemTags: ['status', 'method', 'name', 'scenario'],
};

export default function () {
  if (fixtures.length === 0) {
    fail('No pagination fixture is available.');
  }

  const fixture = fixtures[(__VU - 1) % fixtures.length];
  const cursorProperty = `cursor${pageDepthDays}DaysAgo`;
  const cursor = fixture[cursorProperty];
  if (!cursor) {
    fail(`Fixture ${fixture.simulationId} has no ${pageDepthDays}-day cursor.`);
  }

  const response = http.get(
    `${baseUrl}/api/simulations/${fixture.simulationId}/candles?limit=${pageSize}&before=${encodeURIComponent(cursor)}`,
    {
      headers: {
        Authorization: `Bearer ${fixture.token}`,
      },
      tags: {
        name: `simulation-candle-pagination-${pageDepthDays}-days-ago`,
        strategy,
      },
    },
  );

  let candleCount = 0;
  if (response.status === 200) {
    try {
      candleCount = response.json()?.data?.candlesByTimeframe?.['1m']?.length || 0;
    } catch (error) {
      candleCount = 0;
    }
  }

  const valid = check(response, {
    'historical page returns 200': (result) => result.status === 200,
    'historical page returns requested candles': () => candleCount === pageSize,
  });
  paginationDuration.add(response.timings.duration);
  paginationFailure.add(!valid);
  paginationResponseBytes.add(response.body?.length || 0);
}

export function handleSummary(data) {
  if (!summaryPath) {
    return {};
  }
  return {
    [summaryPath]: JSON.stringify(data, null, 2),
  };
}
