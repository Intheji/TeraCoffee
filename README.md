# TeraCoffee

TeraCoffee는 카페 메뉴 조회, 포인트 충전, 주문/결제, 인기 메뉴 조회를 제공하는 간단한 주문 시스템입니다.

이번 과제에서 가장 신경 쓴 부분은 단순히 API를 만드는 것보다, 여러 서버에서 동시에 요청이 들어와도 포인트 잔액과 주문 데이터가 틀어지지 않도록 처리하는 것이었습니다. 특히 결제가 포인트로만 이루어지기 때문에, 포인트 차감은 주문 성공 여부와 직접 연결되는 핵심 데이터라고 보고 설계했습니다.

## 구현 범위

| 요구사항 | 구현 내용 |
| --- | --- |
| 메뉴 목록 조회 | 활성화된 메뉴의 ID, 이름, 가격 조회 |
| 포인트 충전 | 사용자 식별값과 충전 금액을 받아 포인트 적립 |
| 주문/결제 | 사용자 식별값과 메뉴 ID를 받아 포인트 차감 후 주문 생성 |
| 주문 내역 전송 | 주문 이벤트를 outbox에 저장한 뒤 커밋 이후 Mock 데이터 플랫폼으로 전송 |
| 인기 메뉴 조회 | 최근 7일간 결제 완료 주문 기준 상위 3개 메뉴 조회 |
| 동시성 제어 | 포인트 지갑 row에 비관적 락 적용 |
| 데이터 일관성 | 주문, 포인트 차감, 포인트 이력, 주문 이벤트 저장을 하나의 트랜잭션으로 처리 |
| 테스트 | API 통합 테스트와 포인트/주문 동시성 테스트 작성 |

## 기술 스택

| 구분 | 사용 기술 |
| --- | --- |
| Language | Java 21 |
| Framework | Spring Boot 4.0.6 |
| Web | Spring Web MVC |
| Persistence | Spring Data JPA |
| Database | MySQL |
| Test | JUnit 5, AssertJ, MockMvc, Testcontainers |
| Build | Gradle |

## 패키지 구조

```text
com.teracoffee
├── menu
│   ├── controller
│   ├── service
│   ├── repository
│   ├── entity
│   ├── dto
│   └── config
├── point
│   ├── controller
│   ├── service
│   ├── repository
│   ├── entity
│   └── dto
├── order
│   ├── controller
│   ├── service
│   ├── repository
│   ├── entity
│   └── dto
├── event
│   ├── client
│   └── outbox
└── global
    ├── exception
    └── response
```

처음부터 패키지를 너무 잘게 나누기보다는, 과제의 핵심 도메인인 `menu`, `point`, `order`, `event`를 기준으로 나누었습니다. 공통 예외와 응답은 `global`에 두어 각 도메인에서 같은 방식으로 사용할 수 있게 했습니다.

## API 명세

### 메뉴 목록 조회

```http
GET /api/v1/menus
```

**Response**

```json
[
  {
    "menuId": 1,
    "name": "아메리카노",
    "price": 2800
  },
  {
    "menuId": 2,
    "name": "카페라떼",
    "price": 3000
  }
]
```

### 포인트 충전

```http
POST /api/v1/points/charges
Content-Type: application/json
```

**Request**

```json
{
  "userId": "user-1",
  "amount": 10000
}
```

**Response**

```json
{
  "userId": "user-1",
  "chargedAmount": 10000,
  "balance": 10000
}
```

### 주문/결제

```http
POST /api/v1/orders
Content-Type: application/json
```

**Request**

```json
{
  "userId": "user-1",
  "menuId": 1
}
```

**Response**

```json
{
  "orderId": 1,
  "userId": "user-1",
  "menuId": 1,
  "menuName": "아메리카노",
  "paymentAmount": 2800,
  "status": "PAID"
}
```

### 인기 메뉴 조회

```http
GET /api/v1/menus/popular
```

**Response**

```json
[
  {
    "menuId": 1,
    "name": "아메리카노",
    "price": 2800,
    "orderCount": 10
  },
  {
    "menuId": 2,
    "name": "카페라떼",
    "price": 3000,
    "orderCount": 7
  },
  {
    "menuId": 3,
    "name": "바닐라라떼",
    "price": 3200,
    "orderCount": 5
  }
]
```

## ERD

```mermaid
erDiagram
    menus {
        bigint id PK
        varchar name
        int price
        boolean active
    }

    point_wallets {
        bigint id PK
        varchar user_id UK
        bigint balance
    }

    point_histories {
        bigint id PK
        varchar user_id
        varchar type
        bigint amount
        bigint balance_after
        datetime created_at
    }

    orders {
        bigint id PK
        varchar user_id
        bigint menu_id
        varchar menu_name
        bigint payment_amount
        varchar status
        datetime ordered_at
    }

    order_outboxes {
        bigint id PK
        bigint order_id
        varchar event_type
        text payload
        varchar status
        int retry_count
        datetime created_at
        datetime sent_at
    }
```

## 설계 의도

### 메뉴

메뉴는 `menus` 테이블에 저장하고, 조회 API에서는 활성화된 메뉴만 내려주도록 했습니다. 메뉴 이름이나 가격은 주문 이후에 바뀔 수 있으므로, 주문 시점의 메뉴명과 결제 금액은 `orders`에도 함께 저장했습니다.

이렇게 하면 나중에 메뉴 가격이 변경되더라도 과거 주문 내역과 인기 메뉴 집계가 주문 당시의 데이터를 기준으로 유지됩니다.

### 포인트

포인트는 `point_wallets`를 현재 잔액 테이블로 두고, `point_histories`에는 충전과 사용 이력을 남겼습니다.

처음에는 포인트 충전과 주문 결제가 단순히 잔액을 더하고 빼는 기능처럼 보였지만, 동시에 같은 사용자의 요청이 들어오면 잔액이 잘못 계산될 수 있다고 판단했습니다. 그래서 포인트 잔액을 변경할 때는 항상 같은 사용자의 지갑 row를 잠근 뒤 처리하도록 했습니다.

### 주문

주문은 메뉴 조회, 지갑 조회, 포인트 차감, 포인트 사용 이력 저장, 주문 저장 순서로 처리됩니다. 이 과정 중 하나라도 실패하면 주문이 성공했다고 볼 수 없기 때문에 하나의 트랜잭션으로 묶었습니다.

잔액 부족, 존재하지 않는 메뉴, 존재하지 않는 포인트 지갑 같은 상황은 비즈니스 예외로 분리해 공통 에러 응답으로 내려주도록 했습니다.

### 주문 이벤트 전송

요구사항에는 주문 내역을 데이터 수집 플랫폼으로 실시간 전송하는 로직이 필요했습니다.

외부 시스템 전송은 실패할 수 있기 때문에 주문 트랜잭션 안에서 직접 외부 API를 호출하는 방식은 피했습니다. 대신 주문 이벤트를 `order_outboxes`에 먼저 저장하고, 주문 트랜잭션이 커밋된 이후 Mock 데이터 플랫폼으로 전송하도록 했습니다.

현재 구현은 Mock 전송이지만, 실제 운영 환경에서는 `DataPlatformClient` 구현체를 Kafka Producer로 교체할 수 있도록 분리했습니다. 이 경우에도 주문 데이터와 이벤트 저장의 일관성을 위해 outbox 구조는 유지하는 것이 좋다고 판단했습니다.

## 동시성 전략

이 과제에서 가장 중요하게 본 부분은 같은 사용자의 포인트 잔액이 동시에 변경되는 상황입니다.

예를 들어 잔액이 3,000P인 사용자가 2,800P짜리 메뉴를 동시에 두 번 주문하면, 두 요청이 모두 같은 잔액을 보고 성공 처리될 수 있습니다. 이 경우 실제로는 한 번만 성공해야 하는데 주문이 두 번 생성되고 잔액이 음수가 될 수 있습니다.

이를 막기 위해 `point_wallets`의 사용자별 row를 `PESSIMISTIC_WRITE` 락으로 조회한 뒤 잔액 검증과 차감을 수행했습니다.

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select w from PointWallet w where w.userId = :userId")
Optional<PointWallet> findByUserIdForUpdate(@Param("userId") String userId);
```

DB row lock을 선택한 이유는 다음과 같습니다.

- 애플리케이션 메모리 기반 락은 서버가 여러 대일 때 공유되지 않습니다.
- 포인트 잔액은 DB가 최종 원본 데이터이므로 DB 기준으로 제어하는 것이 단순하고 명확합니다.
- 락 범위가 전체 테이블이 아니라 사용자별 지갑 row라서, 서로 다른 사용자의 주문은 동시에 처리될 수 있습니다.

물론 같은 사용자의 요청이 몰리면 해당 사용자 row에서는 대기가 발생할 수 있습니다. 하지만 포인트 결제에서는 처리량보다 잔액 정합성이 우선이라고 판단했습니다.

## 데이터 일관성 전략

주문 결제 시 하나의 트랜잭션 안에서 처리하는 작업은 다음과 같습니다.

1. 주문 가능한 메뉴 조회
2. 사용자 포인트 지갑 조회 및 row lock 획득
3. 포인트 잔액 검증
4. 포인트 차감
5. 포인트 사용 이력 저장
6. 주문 저장
7. 주문 이벤트 outbox 저장

이 중 하나라도 실패하면 전체 트랜잭션이 롤백됩니다.

외부 데이터 플랫폼 전송은 트랜잭션 커밋 이후에 수행합니다. 주문이 롤백되었는데 외부에는 주문 이벤트가 전송되는 상황을 피하기 위해서입니다.

## 인기 메뉴 집계

인기 메뉴는 최근 7일간 `PAID` 상태의 주문만 집계합니다.

```text
기준: ordered_at >= 현재 시각 - 7일
대상: status = PAID
정렬: 주문 수 내림차순, 메뉴 ID 오름차순
개수: 상위 3개
```

동일한 주문 수일 때는 메뉴 ID 기준으로 정렬해 응답 순서가 매번 달라지지 않도록 했습니다.

## 예외 응답

공통 예외 응답 형식은 다음과 같습니다.

```json
{
  "code": "INSUFFICIENT_POINT",
  "message": "포인트 잔액이 부족합니다.",
  "errors": []
}
```

주요 에러 코드는 다음과 같습니다.

| code | HTTP Status | 설명 |
| --- | --- | --- |
| INVALID_INPUT | 400 | 요청 값이 올바르지 않은 경우 |
| MENU_NOT_FOUND | 404 | 주문 가능한 메뉴가 없는 경우 |
| POINT_WALLET_NOT_FOUND | 404 | 포인트 지갑이 없는 경우 |
| INSUFFICIENT_POINT | 400 | 포인트 잔액이 부족한 경우 |
| ORDER_EVENT_NOT_FOUND | 404 | 저장된 주문 이벤트를 찾을 수 없는 경우 |
| EVENT_PAYLOAD_CONVERT_FAILED | 500 | 주문 이벤트 payload 변환에 실패한 경우 |
| INTERNAL_SERVER_ERROR | 500 | 처리하지 못한 서버 오류 |

## 테스트

테스트는 크게 API 기능 검증과 동시성 검증으로 나누었습니다.

### API 통합 테스트

- 활성화된 메뉴 목록 조회
- 포인트 충전 성공
- 잘못된 충전 금액 요청 실패
- 주문 결제 성공
- 잔액 부족 시 주문 실패
- 최근 7일 기준 인기 메뉴 3개 조회

### 동시성 테스트

- 동시에 포인트를 충전해도 최종 잔액이 정확한지 검증
- 동시에 주문해도 포인트 잔액이 음수가 되지 않는지 검증

동시성 테스트에서는 여러 스레드를 같은 시점에 출발시켜 실제 동시 요청에 가깝게 검증했습니다. 테스트 DB는 Testcontainers를 사용해 MySQL 환경에서 실행되도록 했습니다.

## 실행 방법

### 1. MySQL 데이터베이스 생성

```sql
CREATE DATABASE teracoffee;
```

### 2. 환경 변수 설정

프로젝트 루트에 `.env` 파일을 만들고 DB 계정을 설정합니다.

```env
DB_USERNAME=...
DB_PASSWORD=...
```

`.env` 파일은 개인 환경 정보이므로 Git에 포함하지 않습니다. 예시는 `.env.example`에만 남겨두었습니다.

### 3. 애플리케이션 실행

```bash
./gradlew bootRun
```

Windows 환경에서는 다음 명령을 사용할 수 있습니다.

```bash
./gradlew.bat bootRun
```

### 4. 테스트 실행

```bash
./gradlew test
```

Windows 환경에서는 다음 명령을 사용할 수 있습니다.

```bash
./gradlew.bat test
```

테스트는 Testcontainers를 사용하므로 Docker Desktop이 실행 중이어야 합니다. 별도로 `docker compose up`을 실행할 필요는 없습니다.

## 트러블슈팅 메모

### 동시 포인트 충전 테스트 실패

동시성 테스트를 작성하면서 동시에 포인트를 충전했을 때 최종 잔액 검증이 실패한 적이 있었습니다.

처음에는 포인트 충전 요청마다 먼저 `INSERT IGNORE`로 지갑 생성을 시도하고, 그 다음 지갑을 락으로 조회했습니다. 단일 요청에서는 문제가 없었지만 이미 지갑이 있는 상황에서도 모든 요청이 insert를 먼저 시도하면서 불필요한 unique key 경합이 생겼습니다.

이후에는 먼저 지갑을 `PESSIMISTIC_WRITE` 락으로 조회하고, 지갑이 없을 때만 생성하도록 흐름을 바꾸었습니다. 이 과정을 통해 락을 사용하는 것뿐 아니라, 락을 잡기 전 어떤 쿼리가 먼저 실행되는지도 중요하다는 점을 확인했습니다.

## 향후 개선할 점

- outbox 전송 실패 이벤트 재시도 스케줄러 추가
- Kafka Producer 구현체 추가
- 인기 메뉴 집계 결과 캐싱 또는 별도 통계 테이블 도입
- 주문 중복 방지를 위한 idempotency key 검토