# Seat Reservation Concurrency Lab

실험적 플랫폼: 높은 경합 환경에서 좌석 예약 시스템의 **동시성 제어 전략을 비교**합니다.

## 📋 프로젝트 개요

**Phase 2 완료**: DB 기반 동시성 제어 전략 5종 구현 및 성능 비교 시스템

### 핵심 기능

- **5가지 동시성 제어 전략**
  - `NAIVE_DB`: 동시성 제어 없음 (race condition 재현용)
  - `JVM_REENTRANT_LOCK_DB`: JVM 레벨 Lock (단일 인스턴스 전용)
  - `DB_CONDITIONAL_UPDATE`: 조건부 UPDATE (경량, 권장)
  - `DB_PESSIMISTIC_LOCK`: SELECT FOR UPDATE (강한 일관성)
  - `DB_OPTIMISTIC_LOCK`: @Version 기반 낙관적 락 + 자동 재시도 (Phase 2)

- **런타임 전략 전환**: API 호출로 즉시 전략 변경 가능
- **실험 러너**: 동시 부하 테스트 + 성능/정합성 리포트
- **완전한 예약 플로우**: HOLD → CONFIRM/CANCEL, TTL 자동 만료
- **Idempotency 지원**: 중복 요청 자동 처리
- **Micrometer 메트릭**: 실시간 모니터링

---

## 🚀 빠른 시작

### 1. 사전 요구사항

- **Java 17+**
- **MySQL 8.0+** (로컬 설치 필요)
- **Gradle** (Wrapper 포함)

### 2. MySQL 데이터베이스 설정

```bash
# MySQL 접속
mysql -u root -p

# 데이터베이스 생성
CREATE DATABASE IF NOT EXISTS seat_reservation CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

# 사용자 생성 및 권한 부여
CREATE USER IF NOT EXISTS 'testuser'@'localhost' IDENTIFIED BY 'Test13579';
GRANT ALL PRIVILEGES ON seat_reservation.* TO 'testuser'@'localhost';
FLUSH PRIVILEGES;

# 스키마 초기화
USE seat_reservation;
SOURCE db/001_init_schema.sql;
```

**또는** 제공된 스크립트 사용:
```bash
mysql -u root -p < db/000_setup.sql
mysql -u testuser -pTest13579 seat_reservation < db/001_init_schema.sql
```

### 3. 애플리케이션 빌드 및 실행

```bash
# 빌드
./gradlew build

# 실행
./gradlew bootRun
```

서버가 `http://localhost:8080`에서 시작됩니다.

### 4. Swagger UI 접속

브라우저에서 다음 주소로 이동:
```
http://localhost:8080/swagger-ui.html
```

모든 API를 Swagger UI에서 직접 테스트할 수 있습니다.

---

## 📖 사용 가이드

### 기본 예약 플로우

#### 1. Show 생성
```bash
curl -X POST http://localhost:8080/api/v1/shows \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Rock Concert 2026",
    "venue": "Seoul Arena",
    "showDate": "2026-12-31T20:00:00"
  }'
```

#### 2. 좌석 초기화
```bash
curl -X POST http://localhost:8080/api/v1/seats/init \
  -H "Content-Type: application/json" \
  -d '{
    "showId": 1,
    "rows": 10,
    "cols": 10,
    "section": "A"
  }'
```

#### 3. 좌석 목록 조회
```bash
curl "http://localhost:8080/api/v1/seats?showId=1"
```

#### 4. 좌석 HOLD (예약 시도)
```bash
curl -X POST http://localhost:8080/api/v1/reservations/hold \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: user1-attempt1" \
  -d '{
    "seatId": 1,
    "ttlSeconds": 300
  }'
```

**중요**: `Idempotency-Key` 헤더는 필수입니다!

#### 5. 예약 확정 (CONFIRM)
```bash
curl -X POST http://localhost:8080/api/v1/reservations/confirm \
  -H "Content-Type: application/json" \
  -d '{
    "seatId": 1,
    "holdId": "<hold 응답에서 받은 holdId>"
  }'
```

#### 6. 예약 취소 (CANCEL)
```bash
curl -X DELETE "http://localhost:8080/api/v1/reservations/hold/1?holdId=<holdId>"
```

---

## 🧪 실험 실행 가이드

### 전략 비교 실험

#### 1. 현재 전략 확인
```bash
curl http://localhost:8080/api/v1/strategy
```

#### 2. 전략 변경
```bash
curl -X POST http://localhost:8080/api/v1/strategy \
  -H "Content-Type: application/json" \
  -d '{"strategyName": "DB_CONDITIONAL_UPDATE"}'
```

#### 3. 빠른 실험 실행
```bash
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=DB_CONDITIONAL_UPDATE"
```

#### 4. 커스텀 실험 실행
```bash
curl -X POST http://localhost:8080/api/v1/experiments/run \
  -H "Content-Type: application/json" \
  -d '{
    "showId": 1,
    "threads": 100,
    "requestsPerThread": 10,
    "hotSeatRatio": 0.2,
    "confirmRatio": 0.8,
    "ttlSeconds": 300,
    "strategyName": "DB_CONDITIONAL_UPDATE"
  }'
```

### 실험 결과 해석

응답 예시:
```json
{
  "success": true,
  "data": {
    "strategyUsed": "DB_CONDITIONAL_UPDATE",
    "durationMs": 5234,
    "holdSuccess": 50,
    "holdConflict": 950,
    "holdTimeout": 0,
    "confirmSuccess": 40,
    "holdLatency": {
      "p50": 12.5,
      "p95": 45.2,
      "p99": 78.9
    },
    "throughputHoldsPerSecond": 191.2,
    "holdSuccessRate": 0.05
  }
}
```

**주요 지표**:
- `holdSuccessRate`: 성공률 (0.05 = 5%)
- `holdConflict`: 경합으로 인한 실패 (정상)
- `holdLatency.p99`: 99% 요청의 지연시간
- `throughputHoldsPerSecond`: 초당 처리량

### 전략별 비교 실험

```bash
# 1. NAIVE_DB (기준선)
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=NAIVE_DB"

# 2. JVM_REENTRANT_LOCK_DB
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=JVM_REENTRANT_LOCK_DB"

# 3. DB_CONDITIONAL_UPDATE (권장)
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=DB_CONDITIONAL_UPDATE"

# 4. DB_PESSIMISTIC_LOCK
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=DB_PESSIMISTIC_LOCK"

# 5. DB_OPTIMISTIC_LOCK (Phase 2)
curl -X POST "http://localhost:8080/api/v1/experiments/quick?showId=1&strategyName=DB_OPTIMISTIC_LOCK"
```

각 결과를 비교하여 **latency, throughput, 정합성, 재시도 효율**을 분석하세요.

---

## 📊 메트릭 모니터링

### Actuator Endpoints

```bash
# Health check
curl http://localhost:8080/actuator/health

# All metrics
curl http://localhost:8080/actuator/metrics

# Specific metric
curl http://localhost:8080/actuator/metrics/seat.hold.success
curl http://localhost:8080/actuator/metrics/seat.hold.latency
```

### 주요 메트릭

- `seat.hold.success`: HOLD 성공 카운트
- `seat.hold.conflict`: HOLD 충돌 카운트
- `seat.hold.timeout`: Lock 타임아웃 카운트
- `seat.hold.latency`: HOLD 지연시간 (percentiles)
- `seat.confirm.success`: CONFIRM 성공 카운트
- `seat.confirm.expired`: 만료된 HOLD 확정 시도

---

## 🧪 테스트 실행

```bash
# 전체 테스트
./gradlew test

# 특정 테스트 클래스
./gradlew test --tests "SeatTest"
./gradlew test --tests "ConfirmServiceTest"

# 테스트 리포트 확인
# build/reports/tests/test/index.html
```

---

## 🏗️ 프로젝트 구조

```
seat-reservation/
├── src/main/java/com/example/seat_reservation/
│   ├── config/                  # 설정 (OpenAPI, Metrics, Error Handler)
│   ├── controller/              # REST API Controllers
│   ├── domain/
│   │   ├── entity/              # JPA Entities (Show, Seat, Idempotency)
│   │   └── enums/               # Enums (SeatStatus)
│   ├── dto/                     # Request/Response DTOs
│   ├── exception/               # Custom Exceptions
│   ├── experiment/              # Experiment Runner & Report
│   ├── filter/                  # Request ID Filter (MDC)
│   ├── repository/              # Spring Data JPA Repositories
│   └── service/
│       ├── strategy/            # 전략 패턴 구현 (핵심!)
│       ├── HoldService          # HOLD 유스케이스
│       ├── ConfirmService       # CONFIRM 유스케이스
│       ├── SeatInitService      # 좌석 초기화
│       ├── IdempotencyService   # 멱등성 처리
│       ├── MetricsService       # Micrometer 메트릭
│       └── TtlExpirationScheduler  # TTL 스케줄러
├── src/test/java/               # 단위 테스트
├── db/                          # SQL 스키마 파일
├── CLAUDE.md                    # 프로젝트 가이드 (개발자용)
├── TASK_LIST.md                 # Phase별 작업 목록
└── README.md                    # 이 파일
```

---

## 🎯 전략 선택 가이드

| 전략 | 장점 | 단점 | 추천 상황 |
|------|------|------|-----------|
| **NAIVE_DB** | 단순함 | Race condition 발생 | 학습/데모용만 |
| **JVM_REENTRANT_LOCK** | 빠름, 세밀한 제어 | 단일 인스턴스만 작동 | 프로토타입, 로컬 개발 |
| **DB_CONDITIONAL_UPDATE** | 경량, 확장성 좋음, 빠른 실패 | Optimistic 실패 시 재시도 필요 | **높은 경합 환경 권장** |
| **DB_PESSIMISTIC_LOCK** | 강한 일관성, 재시도 불필요 | Lock 대기 시간, 처리량 감소 | 금융/결제 등 엄격한 경우 |
| **DB_OPTIMISTIC_LOCK** | Lock 대기 없음, 자동 재시도 | 재시도 overhead, 극한 경합 시 실패 | **중간 경합 환경 권장** |

---

## 📚 추가 리소스

- **API 문서**: http://localhost:8080/swagger-ui.html
- **Actuator**: http://localhost:8080/actuator
- **개발자 가이드**: [CLAUDE.md](./CLAUDE.md)
- **작업 목록**: [TASK_LIST.md](./TASK_LIST.md)

---

## 🐛 트러블슈팅

### MySQL 연결 실패
```
Error: Access denied for user 'testuser'@'localhost'
```
→ `db/000_setup.sql`을 root 계정으로 실행하세요.

### Idempotency-Key 누락
```
400 Bad Request: Idempotency-Key header is required
```
→ HOLD 요청 시 `Idempotency-Key` 헤더를 추가하세요.

### Hold 만료
```
410 Gone: Hold expired
```
→ HOLD 후 TTL(기본 300초) 내에 CONFIRM하세요.

---

## 📝 라이선스

MIT License - 학습/실험용 프로젝트

---

## ✨ 다음 단계 (Phase 3+)

- [x] **Optimistic Lock 전략 추가** ✅ (Phase 2 완료)
- [ ] Hold/Reservation 테이블 분리
- [ ] Redis 분산 락 전략
- [ ] 멀티 인스턴스 환경 테스트
- [ ] 큐 기반 전략
- [ ] UI (좌석맵, 실시간 업데이트)
- [ ] Prometheus + Grafana 대시보드

---

**Made with [Claude Code](https://claude.com/claude-code)** 🤖
