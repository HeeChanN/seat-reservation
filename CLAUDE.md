# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

This is a **Seat Reservation Concurrency Lab** - an experimental platform designed to compare different concurrency control strategies (DB locks, distributed locks, queues) for handling high-contention seat reservation scenarios. The goal is to measure and compare correctness (overselling prevention, state consistency) and performance (TPS, latency, lock wait times) across different strategies.

**Key Principle**: All strategies must use the same API contracts and experiment runner so results are comparable. Switching strategies should only require changing a configuration, not rewriting the experiment.

## Claude Code Ground Rules (Java / Spring Boot)

> These rules exist to prevent common time-wasters and ensure changes remain reviewable and comparable across strategies.

### 0) Primary goal
- Optimize for **shipping working code** with **minimal, reviewable changes**.
- If multiple options exist, pick the **simplest mainstream** approach first.

### 1) Do not change build configuration casually
- Do not modify `build.gradle`, `settings.gradle`, Gradle plugins, Java toolchain, or dependency versions unless explicitly required.
- Never “upgrade versions” as a drive-by improvement.
- If a new dependency is required, add only the minimum and explain why.

### 2) Respect existing project structure and conventions
- Follow the existing package/module layout exactly; do not invent new modules.
- Keep clear boundaries: `controller` → `service` → `repository` → `domain`.
- Do not rename/move files unless explicitly requested.

### 3) Spring Boot 3 / Jakarta correctness
- Use `jakarta.*` imports where applicable; do not introduce `javax.*` imports.
- Keep JPA/Hibernate usage compatible with Spring Boot 3.

### 4) API contracts must be stable and explicit
- Do **not** expose JPA Entities directly in API responses.
- Use request/response DTOs with validation annotations.
- Keep response and error formats consistent across endpoints.

### 5) Transaction boundaries: be deliberate
- Do not put `@Transactional` on controllers.
- Prefer `@Transactional` at service/use-case level with the smallest effective scope.
- Avoid holding DB locks across slow operations (I/O, sleeps, external calls).

### 6) Concurrency & locking rules (critical)
- When implementing locking (optimistic/pessimistic/distributed), the behavior must be:
    - measurable (metrics/logs),
    - deterministic (clear success/failure conditions),
    - safe (no silent partial success).
- For optimistic locking: handle conflicts explicitly (retry policy or conflict response).
- For pessimistic locking: use `SELECT ... FOR UPDATE` only where required and document why.
- Strategy switching must remain transparent: **same API + same experiment runner + same report shape**.

### 7) Database dialect awareness (MySQL 8)
- Write SQL compatible with MySQL 8; do not assume Postgres syntax/features.
- Consider indexes for hot queries and lock behavior.

### 8) Tests must be deterministic
- Concurrency tests must use coordination primitives (CountDownLatch/CyclicBarrier) and fixed seeds.
- Avoid flaky timing assertions; prefer state-based assertions and timeouts.
- Add tests for critical invariants (oversell prevention, expired holds cannot confirm).

### 9) Keep changes scoped and reviewable
- Only change files necessary for the requested task.
- Avoid sweeping refactors unless explicitly requested.
- Provide a concise summary of what changed and why.

### 10) Do not introduce heavy infrastructure unless asked
- Do not add Spring Security, complex observability stacks, or extra runtime dependencies unless required by the task.

### 11) Schema management rule
- **Do NOT use Flyway**.
- Assume **MySQL is installed locally** (no Docker/MySQL container setup required).
- Manage schema changes via **versioned SQL scripts** committed to the repo (append-only), e.g. `db/schema/001_init.sql`, `db/schema/002_add_index.sql`.
- When schema changes are needed:
    - add a new numbered SQL file (do not rewrite old ones),
    - document how to apply it (e.g., `mysql -u ... -p < db/schema/002_add_index.sql` or a Gradle/Make target),
    - keep scripts compatible with the project's MySQL version.
### 12) If uncertain, search within the repo first
- Before adding new abstractions, search for existing patterns/utilities and reuse them.
- If requirements are ambiguous, make the smallest reasonable assumption and document it.

## Commands

### Build & Run
```bash
# Build the project
./gradlew build

# Run the application
./gradlew bootRun

# Run tests
./gradlew test

# Run a single test class
./gradlew test --tests com.example.seat_reservation.SeatReservationApplicationTests

# Clean build
./gradlew clean build
```

### Database Setup
The project uses MySQL 8 installed locally. Configure connection details in `src/main/resources/application.yaml`:
```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/seat_reservation
    username: testuser
    password: test13579
```

Schema initialization uses SQL scripts (not Flyway). Create the database and run initialization scripts manually:
```bash
# Create database in MySQL
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS seat_reservation"

# Run schema initialization (when schema.sql is created)
mysql -u root -p seat_reservation < src/main/resources/db/schema.sql
```

## Architecture

### Domain Model & State Machine

**Core Entities**:
- **Show**: A performance/event with available seats
- **Seat**: Individual seat with status (AVAILABLE → HELD → CONFIRMED)
- **Hold**: Temporary reservation with TTL (time-to-live)
- **Reservation**: Final confirmed booking
- **Idempotency**: Tracks request idempotency keys to prevent duplicate operations

**Seat State Transitions**:
- `AVAILABLE → HELD`: User selects seat, creates hold with expiration time
- `HELD → CONFIRMED`: Payment succeeds, finalizes reservation
- `HELD → AVAILABLE`: Cancellation, payment failure, or TTL expiration
- `* → BLOCKED`: Admin blocks seat

**Invariants** (must never be violated):
1. No seat can have 2+ concurrent HELD/CONFIRMED states
2. CONFIRMED can only transition from HELD
3. Expired holds cannot be confirmed (expiresAt must be checked)
4. Duplicate requests with same idempotency key must be handled idempotently

### Concurrency Strategy Plugin System

The core architectural pattern is **strategy interchangeability**:

**Interface**: `SeatReservationStrategy`
- Each strategy implements the same interface for hold/confirm/cancel operations
- Runtime switching via `StrategyRegistry` (using `AtomicReference`)

**Planned Strategies** (Phase 1):
1. `NAIVE_DB`: No concurrency control (baseline to demonstrate race conditions)
2. `JVM_REENTRANT_LOCK_DB`: Per-seat `ReentrantLock` (only works in single instance)
3. `DB_CONDITIONAL_UPDATE`: Uses `UPDATE ... WHERE status='AVAILABLE'` (lightweight, effective)
4. `DB_PESSIMISTIC_LOCK`: Uses `SELECT ... FOR UPDATE` (demonstrates lock wait behavior)

**Future Strategies** (Phase 2+):
- `DB_OPTIMISTIC_LOCK`: Version-based with retry policy
- Distributed locks (Redis/Redisson)
- Queue-based approaches

### Repository Layer Queries

`SeatRepository` provides strategy-specific query methods:
- `naiveHoldUpdate(...)`: No WHERE condition (demonstrates race conditions)
- `conditionalHoldUpdate(...)`: `WHERE status='AVAILABLE'` (atomic compare-and-set)
- `confirmUpdate(...)`: `WHERE status='HELD' AND hold_id=? AND hold_expires_at > NOW()`
- `cancelUpdate(...)`: `WHERE status='HELD' AND hold_id=?`
- `findByIdForUpdate(...)`: Pessimistic lock (`@Lock(PESSIMISTIC_WRITE)`)

Success/failure determined by `affectedRows` count (1 = success, 0 = conflict/failure).

### Experiment Runner

**Purpose**: Execute controlled concurrent load tests against a strategy and generate comparison reports.

**Key Parameters**:
- `threads`: Number of concurrent users
- `requestsPerThread`: Requests per thread
- `seatCount`: Total seats available
- `hotSeatRatio`: Percentage of "hot" seats to create contention
- `ttlMs`: Hold expiration time
- `confirmRatio`: Percentage of holds to confirm
- `seed`: Random seed for reproducibility

**Output**: JSON report with:
- Success/failure/conflict/timeout counts
- Latency percentiles (p50/p95/p99)
- Strategy name and configuration
- Invariant violation detection

### Idempotency Handling

All mutating operations (especially HOLD) require an `Idempotency-Key` header:
- Stored in `idempotency` table with unique constraint on `(scope, idem_key)`
- Duplicate requests return cached response
- Prevents double-booking from retry storms

### TTL Expiration

A scheduled job scans for `HELD` seats where `expiresAt < NOW()` and returns them to `AVAILABLE`.

## Development Phases

This project follows a structured phase plan (see TASK_LIST.md for details):

- **Phase 1** (Current): DB-based strategies, basic experiment runner, idempotency
- **Phase 2**: Hold/Reservation table separation, optimistic locking, fairness metrics
- **Phase 3**: Distributed locks (Redis), fault injection
- **Phase 4**: Multi-instance testing (docker-compose with load balancer)
- **Phase 5**: Queue-based approaches
- **Phase 6**: UI (seat map, real-time updates via SSE/WebSocket)
- **Phase 7**: Observability (Prometheus/Grafana), load testing automation

## Code Organization

```
src/main/java/com/example/seat_reservation/
├── SeatReservationApplication.java          # Spring Boot entry point
├── domain/
│   ├── entity/                              # JPA entities (Show, Seat, Hold, etc.)
│   └── enums/                               # SeatStatus, HoldStatus
├── repository/                              # Spring Data JPA repositories
├── service/
│   ├── strategy/                            # SeatReservationStrategy interface & implementations
│   ├── SeatInitService.java                 # Seat initialization
│   ├── HoldService.java                     # HOLD use case
│   ├── ConfirmService.java                  # CONFIRM use case
│   └── TtlExpirationScheduler.java          # Background TTL cleanup
├── experiment/
│   ├── ExperimentRunner.java                # Concurrent load test orchestration
│   └── ExperimentReport.java                # Result aggregation & metrics
├── controller/                              # REST API (SeatController, ReservationController)
├── config/                                  # Spring configuration, error handling
└── filter/                                  # MDC request ID filter
```

## Important Constraints

### DO NOT Use Flyway
Schema management uses SQL scripts (e.g., `src/main/resources/db/schema.sql`), not Flyway migrations. Execute schema changes manually against the local MySQL database.

### Strategy Switching Must Be Transparent
When implementing new strategies:
- API contracts must remain identical
- Experiment runner must work without modification
- Reports must have consistent structure for comparison

### Error Codes Must Be Consistent
Regardless of strategy, return the same HTTP status for the same scenario:
- `409 Conflict`: Seat already held/confirmed, lock timeout
- `410 Gone`: Hold expired
- `404 Not Found`: Seat/hold doesn't exist
- `400 Bad Request`: Invalid request (missing idempotency key, etc.)

### Metrics & Observability
Use Micrometer for metrics:
- Counters: `hold_success`, `hold_conflict`, `confirm_success`, `confirm_expired`
- Timers: `hold_latency`, `confirm_latency`, `lock_wait_time`

All logs must include `requestId` via MDC for traceability.

## Testing Strategy

### Unit Tests
Focus on state transition logic and invariant validation (e.g., expired holds cannot confirm).

### Integration Tests (Testcontainers)
Execute concurrent HOLD requests against the same seat:
- `NAIVE_DB`: Should demonstrate race conditions (multiple successes)
- `CONDITIONAL/PESSIMISTIC`: Should ensure exactly 1 success

Use `CountDownLatch` to synchronize thread start for maximum contention.

### Experiment Reports as Tests
Experiments double as regression tests - save baseline reports and compare on changes.
