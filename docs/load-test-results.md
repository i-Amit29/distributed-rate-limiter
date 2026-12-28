# Distributed Rate Limiter - Load Test Results



## 1. Overview



This report documents the load-testing experiments performed on the Distributed Rate Limiter using Grafana k6.



The objective was to evaluate how the Token Bucket and Sliding Window algorithms behave under concurrent HTTP traffic and verify that rate limits remain enforced as concurrency increases.



## 2. Testing Environment



| Component | Configuration |

|---|---|

| Java | 21 |

| Spring Boot | 4.2.0 |

| Redis | 7 |

| Load balancer | Nginx |

| Load-testing tool | Grafana k6 2.4.0 |

| Monitoring | Prometheus and Grafana |

| Application instances | 2 (ports 8080 and 8081) |

| Nginx entry point | localhost:8082 |



## 3. Rate Limiter Configuration



### Token Bucket



- Bucket capacity: 10 tokens

- Refill rate: 1 token per second

- Each request consumes one token.



### Sliding Window



- Maximum requests: 5

- Window duration: 60 seconds

- Each accepted request is recorded in Redis.



## 4. Test Endpoints



| Algorithm | HTTP Method | Endpoint |

|---|---|---|

| Token Bucket | GET | `/api/hello` |

| Sliding Window | GET | `/api/sliding-window/hello` |



All requests were sent through Nginx to exercise the complete application path.



## 5. Load Test Methodology



The k6 script sends requests to both endpoints during each virtual-user iteration.



Each test uses:

- Concurrent virtual users (VUs).

- A fixed test duration.

- HTTP 200 and HTTP 429 as expected response statuses.

- Response-header and JSON-body validation.

- Separate counters for allowed and rejected requests for each algorithm.



The test records:

- Total HTTP requests.

- Requests per second.

- Average response time.

- 95th-percentile response time.

- Allowed and rejected requests per algorithm.

- HTTP failures and validation results.



A delay of at least 60 seconds between tests is recommended to allow previous Sliding Window entries to expire.



## 6. Load Test Results



All tests completed with zero unexpected HTTP statuses and zero HTTP request failures.



| Virtual Users | Duration | Total Requests | Throughput (req/s) | Average Latency | p95 Latency |

|---:|---:|---:|---:|---:|---:|

| 5 | 15s | 1,264 | 84.01 | 8.77 ms | 14.28 ms |

| 10 | 30s | 5,132 | 170.45 | 8.08 ms | 17.75 ms |

| 20 | 30s | 10,464 | 347.59 | 6.99 ms | 16.16 ms |

| 30 | 30s | 16,146 | 536.14 | 5.54 ms | 12.58 ms |

| 40 | 30s | 21,566 | 716.70 | 5.34 ms | 12.86 ms |

| 50 | 30s | 25,066 | 832.37 | 9.32 ms | 26.31 ms |



## 7. Per-Algorithm Results



### Token Bucket



| Virtual Users | Allowed | Rejected |

|---:|---:|---:|

| 5 | 24 | 608 |

| 10 | 39 | 2,527 |

| 20 | 39 | 5,193 |

| 30 | 39 | 8,034 |

| 40 | 39 | 10,744 |

| 50 | 39 | 12,494 |



### Sliding Window



| Virtual Users | Allowed | Rejected |

|---:|---:|---:|

| 5 | 5 | 627 |

| 10 | 5 | 2,561 |

| 20 | 5 | 5,227 |

| 30 | 5 | 8,068 |

| 40 | 5 | 10,778 |

| 50 | 5 | 12,528 |



## 8. Validation Results



All six tests satisfied the configured k6 thresholds:



- Check success rate: 100%.

- HTTP request failure rate: 0%.

- Unexpected HTTP statuses: 0.

- HTTP responses were either 200 or 429.

- Rate-limit headers were validated.

- Rejected responses included a numeric Retry-After header.

- Response bodies contained valid JSON.



## 9. Monitoring Verification



Prometheus collected the rate-limiter metrics from both Spring Boot instances.



Grafana displayed four monitoring panels:



1. Token Bucket - Allowed Requests.

2. Token Bucket - Rejected Requests.

3. Sliding Window - Allowed Requests.

4. Sliding Window - Rejected Requests.



The dashboards showed request activity during the load tests and returned to baseline after traffic stopped.



## 10. Observations and Limitations



1. Both algorithms continued enforcing their configured limits as virtual-user concurrency increased.



2. Token Bucket allowed 39 requests during each 30-second test, while Sliding Window allowed 5. These observations are consistent with their configured capacities and refill/window behavior.



3. Total request throughput increased from 84.01 requests/second at 5 VUs to 832.37 requests/second at 50 VUs.



4. The 50-VU test showed higher response latency than the 40-VU test, indicating that increased concurrency can affect response times.



5. Most test requests were intentionally rejected with HTTP 429. Therefore, total request throughput must not be interpreted as successful business-request throughput.



6. All virtual users originated from the same local test machine and shared the same resolved client identity through Nginx. These experiments evaluate contention on a shared rate-limit quota, not traffic from independent client identities.



7. These measurements were collected in a local Windows development environment. They are not production capacity guarantees. Host resource utilization was not continuously recorded during every test.



## 11. Conclusion



The load tests demonstrated that the Distributed Rate Limiter can process concurrent HTTP traffic while enforcing both Token Bucket and Sliding Window quotas.



The experiments also verified HTTP 429 responses, rate-limit headers, Redis-backed shared enforcement, and Prometheus/Grafana monitoring.



The highest measured total request throughput in these experiments was 832.37 requests per second at 50 virtual users, with a 9.32 ms average response time and a 26.31 ms p95 response time.
