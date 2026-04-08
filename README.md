# room-reservation-concurrency-test

스터디룸 예약에서 동시 요청으로 인한 중복 예약을 방지하기 위해 세 가지 동시성 제어 전략을 비교 검증한 실험 저장소입니다.

## 문제 배경

빈 시간을 먼저 `SELECT`로 확인한 뒤 예약을 `INSERT`하는 구조에서는, 같은 룸·같은 시간대에 요청이 동시에 들어오면 두 트랜잭션 모두 빈방으로 조회해 중복 예약이 저장됩니다(`NoLockReservationStrategy` / `NoLockConcurrencyTest`로 재현).

운영 반영 전 아래 세 가지 전략의 **정합성**, **고경합 동시 처리 성능**, **운영 복잡도**를 동일한 조건에서 비교했습니다.

| 전략 | 구현 클래스 | 직렬화 단위 | 특징 |
|---|---|---|---|
| 기준선 (락 없음) | `NoLockReservationStrategy` | 없음 | 동시 요청 시 중복 예약 발생 재현용 |
| MySQL 행 잠금 | `MySqlRowLockReservationStrategy` | 룸(`room.id`) | `SELECT ... FOR UPDATE`로 룸 행 잠금 후 겹침 조회·저장 |
| Redis 분산 락 | `RedisLockReservationStrategy` | 룸(`lock:room:{id}`) | Redisson `RLock`으로 트랜잭션 바깥에서 진입 직렬화 |
| 30분 슬롯 복합 UNIQUE | `SlotUniqueReservationStrategy` | 슬롯(`room_id, slot_start_at`) | 예약을 30분 슬롯으로 전개해 `PRIMARY KEY` 충돌로 중복 차단 |

## 도메인 가정 및 스키마

- `place` (1) : `room` (N) : `room_reservation` (N) : `room_reservation_slot` (N)
- 예약 시작·종료 시각은 **30분 단위**로 정렬되며, 예약 구간 `[startAt, endAt)`을 오름차순 30분 슬롯으로 전개합니다.
- `room_reservation_slot`은 `PRIMARY KEY (room_id, slot_start_at)`을 가지며, 다중 슬롯 INSERT 시 오름차순 정렬을 유지해 인덱스 락 획득 순서를 일관되게 보장합니다.
- 다중 슬롯 동시 경합에서 InnoDB 중복 키 검사 중 데드락(`CannotAcquireLockException`)이 발생할 수 있어, 이미 겹치는 예약이 커밋됐는지 확인한 뒤 없을 때만 짧은 지터 백오프로 재시도합니다.

## 프로젝트 구조

```text
src/
├── main/
│   ├── java/io/devksh930/concurrency/
│   │   ├── config/          # RedissonClient 설정
│   │   ├── domain/          # ReservationCommand, ReservationResult, ReservationStrategy, TimeSlotSplitter
│   │   ├── repository/      # RoomRepository, ReservationRepository, ReservationSlotRepository (Spring JDBC)
│   │   └── strategy/        # 4가지 예약 전략 구현 (TransactionTemplate으로 락·트랜잭션 경계 명시)
│   └── resources/
│       ├── application.yml
│       └── schema.sql
└── test/
    └── java/io/devksh930/concurrency/
        ├── domain/          # 도메인 단위 테스트
        ├── support/         # Testcontainers(MySQL 8.4 + Redis 7.4) 공통 기반, 동시 실행기
        ├── concurrency/     # 락 없음 중복 재현 + 3전략 동시성 통합 테스트
        └── benchmark/       # 4개 고경합 시나리오 성능 비교 벤치마크 (@Tag("benchmark"))
```

## 실행 방법

Docker가 실행 중인 환경에서 Testcontainers가 MySQL 8.4.3과 Redis 7.4 컨테이너를 자동으로 띄웁니다.

### 단위 테스트 + 동시성 통합 테스트

```bash
./gradlew test
```

검증 항목:
- `NoLockConcurrencyTest`: 락 없는 상태에서 동일 룸·시간대 50건 동시 요청 시 중복 예약 발생 확인
- `ReservationStrategyConcurrencyTest`: 3가지 전략 모두에 대해 아래 4개 케이스 검증
  - 동일 룸 · 동일 시간대 100건 동시 요청 → 정확히 1건 성공, 99건 충돌
  - 동일 룸 · 부분 겹침(`10:00~11:00` vs `10:30~11:30`) 60건 동시 요청 → 정확히 1건 성공, 59건 충돌
  - 동일 룸 · 서로 다른 30분 슬롯 50건 동시 요청 → 50건 모두 성공
  - 서로 다른 50개 룸 · 동일 시간대 동시 요청 → 50건 모두 성공

### 성능 비교 벤치마크

```bash
./gradlew benchmark
```

## 벤치마크 결과

### 측정 환경

- **Runtime**: Java 21, Spring Boot 3.4.4, Spring JDBC (`rewriteBatchedStatements=true`), Redisson 3.45.1
- **Infra**: Testcontainers MySQL 8.4.3 (`innodb_flush_log_at_trx_commit=1`, `sync_binlog=1`), Redis 7.4-alpine
- **Concurrency**: 동시 워커 64, HikariCP pool 64, Redisson pool 64
- **Protocol**: 시나리오당 200~300건 요청, 워밍업 1회 후 5회 측정 평균 (매 라운드 성공·충돌·에러 0건 검증 포함)

### 고경합 시나리오별 측정 수치

| Scenario | Strategy | Total (avg) | TPS | p50 | p95 | p99 |
|---|---|---:|---:|---:|---:|---:|
| `same-room-same-slot` (단일 룸·동일 슬롯 200건) | `mysql-row-lock` | 77.9 ms | 2586.9 | 13.9 ms | 59.6 ms | 66.7 ms |
| `same-room-same-slot` | `redis-lock` | 172.6 ms | 1162.1 | 28.4 ms | 150.0 ms | 161.8 ms |
| `same-room-same-slot` | `slot-unique` | **42.5 ms** | **4770.8** | **9.4 ms** | **35.5 ms** | **38.1 ms** |
| `same-room-partial-overlap` (단일 룸·60분 부분 겹침 200건) | `mysql-row-lock` | **70.0 ms** | 2866.1 | 18.1 ms | **37.2 ms** | **58.3 ms** |
| `same-room-partial-overlap` | `redis-lock` | 151.9 ms | 1319.1 | 16.4 ms | 135.8 ms | 145.6 ms |
| `same-room-partial-overlap` | `slot-unique` | 119.0 ms | **3284.2** | **10.3 ms** | 57.2 ms | 97.2 ms |
| `same-room-different-slots` (단일 룸·다른 슬롯 200건) | `mysql-row-lock` | 356.0 ms | 566.3 | 109.0 ms | **122.2 ms** | **123.4 ms** |
| `same-room-different-slots` | `redis-lock` | 461.0 ms | 439.6 | **4.3 ms** | 415.1 ms | 445.1 ms |
| `same-room-different-slots` | `slot-unique` | **274.1 ms** | **767.6** | 11.9 ms | 216.1 ms | 217.1 ms |
| `hotspot-rooms-mixed` (인기 룸 5개·10슬롯 혼합 300건) | `mysql-row-lock` | **74.2 ms** | **4060.9** | 10.6 ms | **35.8 ms** | **40.5 ms** |
| `hotspot-rooms-mixed` | `redis-lock` | 121.4 ms | 2478.8 | 20.3 ms | 67.3 ms | 92.1 ms |
| `hotspot-rooms-mixed` | `slot-unique` | 235.1 ms | 2068.3 | **7.6 ms** | 135.3 ms | 209.2 ms |

## 결론 및 선택 근거

1. **단일 룸 경합·비충돌 병렬성에서는 `slot-unique`가 강점**
   - 동일 룸·동일 슬롯 극한 경합(`same-room-same-slot`)에서 `slot-unique`가 `mysql-row-lock`보다 **약 1.8배** 빨랐습니다(42.5 ms vs 77.9 ms).
   - 같은 룸의 서로 다른 시간대 요청(`same-room-different-slots`)에서는 룸 단위 락(`mysql-row-lock`, `redis-lock`)이 불필요하게 직렬화되는 반면, `slot-unique`는 슬롯 단위로 병렬 처리해 총 처리량(TPS 767.6 vs 566.3)과 중앙 지연(p50 11.9 ms vs 109.0 ms)에서 유리했습니다.
2. **다중 슬롯 부분 겹침·혼합 경합에서의 트레이드오프**
   - `slot-unique`는 여러 슬롯을 동시에 삽입할 때 InnoDB 중복 키 검사 과정에서 데드락이 발생할 수 있어, 재시도(겹침 확인 단축 + 짧은 지터)가 필수였고 이로 인해 p99 꼬리 지연은 `mysql-row-lock`보다 길었습니다.
   - `redis-lock`은 네트워크 왕복과 룸 직렬화 비용이 더해져 전반적으로 가장 느렸고, Redis 장애·TTL 만료 대응 등 별도 락 인프라 운영 부담이 컸습니다.
3. **최종 선택: 30분 슬롯 복합 UNIQUE 제약 (`slot-unique`)**
   - 별도 분산 락 인프라나 애플리케이션의 명시적 `FOR UPDATE` 잠금 순서 관리 없이도 DB 스키마 제약만으로 중복 예약을 원천 차단할 수 있고, 단일 룸 비충돌 병렬성과 단일 슬롯 경합 성능이 우수해 최종 구조로 선택했습니다(다중 슬롯 데드락 재시도 포함).
