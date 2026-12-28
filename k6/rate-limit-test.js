import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8082';

// Separate metrics for each rate-limiting algorithm.
const tokenBucketAllowed = new Counter('token_bucket_allowed');
const tokenBucketRejected = new Counter('token_bucket_rejected');

const slidingWindowAllowed = new Counter('sliding_window_allowed');
const slidingWindowRejected = new Counter('sliding_window_rejected');

const unexpectedStatuses = new Counter('unexpected_statuses');

http.setResponseCallback(http.expectedStatuses(200, 429));

export const options = {
    vus: 5,
    duration: '15s',

    thresholds: {
        checks: ['rate>0.99'],
        http_req_failed: ['rate==0'],
        unexpected_statuses: ['count==0'],
    },
};

function getHeader(response, targetName) {
    const headerName = Object.keys(response.headers).find(
        name => name.toLowerCase() === targetName.toLowerCase()
    );

    return headerName
        ? response.headers[headerName]
        : undefined;
}

function testEndpoint(path, algorithm, expectedLimit) {

    const response = http.get(`${BASE_URL}${path}`, {
        tags: { algorithm: algorithm },
    });

    // Count successful and rejected requests separately.
    if (response.status === 200) {

        if (algorithm === 'token_bucket') {
            tokenBucketAllowed.add(1);
        } else {
            slidingWindowAllowed.add(1);
        }

    } else if (response.status === 429) {

        if (algorithm === 'token_bucket') {
            tokenBucketRejected.add(1);
        } else {
            slidingWindowRejected.add(1);
        }

    } else {
        unexpectedStatuses.add(1);
    }

    const limit = getHeader(response, 'X-RateLimit-Limit');
    const remaining = getHeader(response, 'X-RateLimit-Remaining');
    const retryAfter = getHeader(response, 'Retry-After');

    check(response, {

        [`${algorithm}: status is 200 or 429`]:
            res => res.status === 200 || res.status === 429,

        [`${algorithm}: correct rate limit header`]:
            () => String(limit) === String(expectedLimit),

        [`${algorithm}: remaining header is numeric`]:
            () => remaining !== undefined &&
                /^\d+$/.test(String(remaining)),

        [`${algorithm}: 429 includes Retry-After`]:
            () => response.status !== 429 ||
                (retryAfter !== undefined &&
                 /^\d+$/.test(String(retryAfter))),

        [`${algorithm}: response body is valid JSON`]:
            () => {
                try {
                    JSON.parse(response.body);
                    return true;
                } catch (error) {
                    return false;
                }
            },
    });
}

export default function () {

    testEndpoint('/api/hello', 'token_bucket', 10);

    testEndpoint(
        '/api/sliding-window/hello',
        'sliding_window',
        5
    );

    sleep(0.1);
}