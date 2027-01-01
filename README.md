# Distributed Rate Limiter

[![Build and Test](https://github.com/i-Amit29/distributed-rate-limiter/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/i-Amit29/distributed-rate-limiter/actions/workflows/ci.yml)

A distributed rate-limiting service built with Java 21, Spring Boot, Redis, and Lua scripts. It implements Token Bucket and Sliding Window algorithms and supports multiple application instances behind an Nginx load balancer.

The application uses Redis as shared storage so that rate-limit state is consistent across instances. It also includes configurable Redis failure strategies, monitoring, load testing, automated CI, and Docker Compose deployment.

## Architecture

```mermaid
flowchart TD
    Client[Client Requests] --> Nginx[Nginx Load Balancer :8082]

    Nginx --> App1[Spring Boot Instance 1]
    Nginx --> App2[Spring Boot Instance 2]

    App1 --> Redis[(Shared Redis)]
    App2 --> Redis

    Prometheus[Prometheus :9090] -->|Scrapes metrics| App1
    Prometheus -->|Scrapes metrics| App2

    Grafana[Grafana :3000] --> Prometheus
```

Both application instances use the same Redis datastore, allowing requests to share rate-limit state regardless of which instance handles them.

## Features

- **Token Bucket:** Configurable bucket capacity and token refill rate.
- **Sliding Window:** Configurable maximum requests within a time window.
- **Atomic Redis operations:** Lua scripts execute rate-limiting operations atomically.
- **Distributed state:** Multiple Spring Boot instances share rate-limit state through Redis.
- **Load balancing:** Nginx distributes incoming requests across application instances.
- **Rate-limit headers:** Responses include limit and remaining-capacity headers.
- **Failure handling:** Configurable FAIL_OPEN and FAIL_CLOSED strategies for Redis outages.
- **Monitoring:** Micrometer metrics exposed to Prometheus and visualized in Grafana.
- **Load testing:** k6 scripts measure request throughput and latency.
- **Containerization:** Multi-stage Docker build and Docker Compose deployment.
- **Persistent storage:** Redis data is stored in a Docker volume with AOF persistence enabled.
- **Continuous Integration:** GitHub Actions automatically builds the project and runs tests on pushes and pull requests targeting `main`.

## Technology Stack

| Category | Technologies |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot 4.2.0 |
| Rate Limiting | Token Bucket, Sliding Window |
| Datastore | Redis 7 |
| Atomic Operations | Redis Lua scripts |
| Load Balancer | Nginx |
| Containerization | Docker, Docker Compose |
| Metrics | Micrometer, Prometheus |
| Visualization | Grafana |
| Load Testing | k6 |
| API Testing | Postman |
| Build Tool | Maven Wrapper |
| CI | GitHub Actions |
| Version Control | Git, GitHub |

## Getting Started

### Prerequisites

- Docker Desktop with Docker Compose
- Git

Java 21 is also required if you want to run Maven tests directly on your machine.

### Clone the repository

```bash
git clone https://github.com/i-Amit29/distributed-rate-limiter.git

cd distributed-rate-limiter
```

### Start the complete application

```bash
docker compose up -d --build
```

Docker Compose builds the Spring Boot image and starts:

- Two Spring Boot application instances
- Redis
- Nginx
- Prometheus
- Grafana

Check container status:

```bash
docker compose ps
```

View application logs:

```bash
docker compose logs -f app1 app2
```

### Stop the application

```bash
docker compose down
```

Named volumes are preserved when using this command.

**Important:** `docker compose down -v` removes the Compose-managed persistent volumes, including Redis and monitoring data.

## Application Endpoints

The APIs are accessed through Nginx at `http://localhost:8082`.

| Method | Endpoint | Algorithm |
|---|---|---|
| GET | `/api/hello` | Token Bucket |
| GET | `/api/sliding-window/hello` | Sliding Window |
| GET | `/actuator/health` | Application health |

### Example requests

Token Bucket:

```bash
curl -i http://localhost:8082/api/hello
```

Sliding Window:

```bash
curl -i http://localhost:8082/api/sliding-window/hello
```

### Rate-limit response headers

Successful requests include:

```text
X-RateLimit-Limit
X-RateLimit-Remaining
```

When the rate limit is exceeded, the application returns HTTP `429 Too Many Requests` and includes a `Retry-After` header.

If Redis becomes unavailable while using FAIL_CLOSED, the application returns HTTP `503 Service Unavailable`.

## Rate-Limiting Configuration

The default configuration is maintained in:

`src/main/resources/application.yml`

| Setting | Default |
|---|---:|
| Token Bucket capacity | 10 |
| Token refill rate | 1 token/second |
| Sliding Window maximum requests | 5 |
| Sliding Window duration | 60,000 ms |
| Redis failure strategy | FAIL_CLOSED |

### Redis failure strategies

**FAIL_CLOSED**

When Redis is unavailable, requests are rejected with HTTP 503. This prioritizes rate-limit enforcement.

**FAIL_OPEN**

When Redis is unavailable, requests bypass rate limiting and continue to the application. This prioritizes availability but temporarily removes rate-limit enforcement.

The strategy can be overridden at application startup:

```bash
--rate-limiter.redis.failure-strategy=FAIL_OPEN
```

The default remains FAIL_CLOSED.

## Monitoring

The project uses Micrometer to expose application metrics.

### Prometheus

Open:

http://localhost:9090

Prometheus scrapes both application instances through their Docker service names:

```text
app1:8080/actuator/prometheus
app2:8080/actuator/prometheus
```

### Grafana

Open:

http://localhost:3000

The monitoring dashboard tracks:

1. Token Bucket — Allowed Requests
2. Token Bucket — Rejected Requests
3. Sliding Window — Allowed Requests
4. Sliding Window — Rejected Requests
5. Redis Failures (last 5m)

Important metrics include:

```text
rate_limiter_requests_total
rate_limiter_redis_failures_total
```

## Redis Persistence

Redis runs with Append Only File (AOF) persistence enabled.

Its `/data` directory is mounted to a Docker named volume, allowing Redis data to survive container recreation.

The Redis volume is managed by Docker Compose and is preserved by:

```bash
docker compose down
```

## Testing

Run the automated test suite using the Maven Wrapper.

**Windows PowerShell:**

```powershell
.\mvnw.cmd test
```

For a clean build and full Maven verification:

```powershell
.\mvnw.cmd -B clean verify
```

**Linux/macOS:**

```bash
./mvnw test
```

For a clean build and full verification:

```bash
./mvnw -B clean verify
```

**Redis requirement:** Redis 7 must be available at `localhost:6379` when running integration tests locally.

The integration tests cover Redis-backed Token Bucket and Sliding Window operations, including concurrent requests and expiration behavior.

The project has **41 passing automated tests**, covering:

- Rate-limiting algorithms
- Application context
- Rate-limit filters
- Client IP resolution
- Redis failure handling
- Metrics
- Redis integration

## Continuous Integration

The project uses GitHub Actions to automate builds and tests.

Workflow file:

`.github/workflows/ci.yml`

The workflow runs on:

- Pushes to `main`
- Pull requests targeting `main`
- Manual workflow dispatch

### CI pipeline

1. Checks out the repository.
2. Sets up Java 21 using Temurin.
3. Caches Maven dependencies.
4. Starts a Redis 7 service container.
5. Waits for Redis health checks.
6. Runs `./mvnw -B clean verify`.

GitHub Actions provides a temporary Redis service container for integration tests, so the workflow does not depend on a manually running Redis instance.

### Latest CI result

The first successful workflow run completed on commit:

`910efc2`

Workflow:

[Build and Test — GitHub Actions](https://github.com/i-Amit29/distributed-rate-limiter/actions)

## Load Testing

The project includes a k6 load-testing script:

`k6/rate-limit-test.js`

Run it against the Dockerized application:

```bash
k6 run k6/rate-limit-test.js
```

The script sends requests through Nginx and tracks allowed and rejected responses separately for both algorithms.

### Sample local benchmark

| Virtual Users | Duration | Total Requests | Requests/sec | Average Latency | p95 Latency |
|---:|---:|---:|---:|---:|---:|
| 5 | 15s | 1,264 | 84.01 | 8.77 ms | 14.28 ms |
| 10 | 30s | 5,132 | 170.45 | 8.08 ms | 17.75 ms |
| 20 | 30s | 10,464 | 347.59 | 6.99 ms | 16.16 ms |
| 30 | 30s | 16,146 | 536.14 | 5.54 ms | 12.58 ms |
| 40 | 30s | 21,566 | 716.70 | 5.34 ms | 12.86 ms |
| 50 | 30s | 25,066 | 832.37 | 9.32 ms | 26.31 ms |

**Benchmark note:** These measurements are from a local test environment. Total request throughput includes both successful HTTP 200 responses and rate-limited HTTP 429 responses. It should not be interpreted as successful business-request throughput.

Detailed results and methodology are available in [`docs/load-test-results.md`](docs/load-test-results.md).

## Project Structure

```text
distributed-rate-limiter/
│
├── .github/
│   └── workflows/
│       └── ci.yml
│
├── src/
│   ├── main/
│   │   ├── java/com/ratelimiter/
│   │   │   ├── algorithm/
│   │   │   ├── config/
│   │   │   ├── filter/
│   │   │   ├── metrics/
│   │   │   └── redis/
│   │   └── resources/
│   │       └── application.yml
│   │
│   └── test/
│
├── docs/
│   └── load-test-results.md
│
├── k6/
│   └── rate-limit-test.js
│
├── monitoring/
│   └── prometheus.yml
│
├── nginx/
│   └── nginx.conf
│
├── Dockerfile
├── .dockerignore
├── docker-compose.yml
├── pom.xml
└── mvnw
```

## Future Improvements

- Add application-container health checks and startup readiness conditions.
- Add distributed tracing.
- Expand load testing with multiple independent client identities.
- Explore additional rate-limiting algorithms and policies.

## Author

**Amit Ahirwar**

Computer Science and Engineering

Indian Institute of Information Technology, Kota

- GitHub: https://github.com/i-Amit29
- LinkedIn: https://www.linkedin.com/in/amit-ahirwar-7a6014324
- LeetCode: https://leetcode.com/u/Amit1805/