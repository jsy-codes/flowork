# Flowork

[![CI](https://github.com/jsy-codes/flowork/actions/workflows/ci.yml/badge.svg)](https://github.com/jsy-codes/flowork/actions/workflows/ci.yml)

> GitHub은 코드 기여를 측정한다. Flowork는 팀 기여를 측정한다.

채팅, Task, 활동 기록을 하나의 흐름으로 통합해 팀 기여 구조를 자동 생성하는 협업 플랫폼입니다.

---

## 한눈에 보기

- **무엇을**: 채팅, Task, 활동 기록을 하나로 묶어 팀원별 기여를 자동 집계하는 협업 플랫폼
- **어떻게**: Spring Boot + STOMP 실시간 채팅, 커밋 후 비동기 이벤트로 활동 로그 수집, Redis 캐시 집계
- **무엇을 신경 썼나**: 집계 숫자가 틀리지 않도록 방 단위 분리 · 상태 기준 계산 · 롤백 시 로그 없음을 통합 테스트로 고정 ([설계 결정](#설계-결정), [테스트](#테스트))
- **직접 돌려 보기**: `docker-compose up -d` → `./gradlew bootRun` → 데모 계정으로 로그인 ([실행 방법](#실행-방법))

---

## 목차

- [프로젝트 소개](#프로젝트-소개)
- [주요 기능](#주요-기능)
- [기술 스택](#기술-스택)
- [시스템 아키텍처](#시스템-아키텍처)
- [화면](#화면)
- [설계 결정](#설계-결정)
- [ERD](#erd)
- [API 명세](#api-명세)
- [실행 방법](#실행-방법)
- [테스트](#테스트)
- [배포](#배포)
- [회고](#회고)
- [프로젝트 구조](#프로젝트-구조)

---

## 프로젝트 소개

기존 협업 도구들은 각자의 측정 대상에 집중합니다.

| 도구 | 측정하는 것 | 측정 못 하는 것 |
|---|---|---|
| GitHub | 코드 커밋, PR | 커뮤니케이션, 비개발 기여 |
| Jira | 작업 완료 | 대화 맥락, 협업 흐름 |
| Slack | 메시지 | 기여 구조, Task 연결 |
| **Flowork** | **팀 기여 전체** | — |

**Flowork는 협업하는 것 자체가 기여 기록이 됩니다.**

대화 → Task 생성 → 실행 → 완료의 전 과정이 ActivityLog로 자동 수집되어,
추가 관리 없이도 팀 기여 구조가 누적됩니다.

---

## 주요 기능

### 실시간 채팅
- WebSocket(STOMP/SockJS) 기반 실시간 메시지 송수신
- 채팅방 단위 메시지 분리 관리
- cursor 기반 채팅 내역 페이지네이션

### 멘션 시스템
- `@username` 형태 멘션 파싱 및 실시간 알림
- 멘션 이벤트 ActivityLog 자동 기록

### Task 관리
- 채팅 메시지와 연결된 Task 생성
- 상태 관리: `PENDING` → `IN_PROGRESS` → `COMPLETED`
- Task 완료 시 소요 시간 자동 계산

### 팀 기여 대시보드
- 멤버별 활동 breakdown (메시지 수, 멘션 수, Task 생성/완료)
- 팀 건강도 지표 (완료율, 평균 소요 시간, 활동 멤버 수)
- 집계 결과를 Redis에 캐싱 (TTL 10분, 쓰기 커밋 후 방 단위 무효화)
- CSV Export로 기여 리포트 다운로드

### 인증
- JWT 기반 Stateless 인증 (Access Token + Refresh Token)
- Refresh Token 회전(1회용)·재사용 감지·로그아웃 시 폐기 (Redis 저장)
- WebSocket 연결 시 JWT 검증 (StompChannelInterceptor)

---

## 기술 스택

| 분류 | 기술 |
|---|---|
| Backend | Java 17, Spring Boot 4.x |
| 인증 | Spring Security, JWT (jjwt 0.12.5) |
| 실시간 | Spring WebSocket, STOMP, SockJS |
| Database | MySQL 8.0, Spring Data JPA |
| Cache | Redis 7, Spring Data Redis |
| Frontend | React 19, Vite |
| 상태관리 | Zustand |
| HTTP | Axios |
| 차트 | Recharts |
| Infra | Docker, Docker Compose |

---

## 시스템 아키텍처

```mermaid
flowchart LR
    FE["React + Vite"] -- "REST" --> API["Spring Boot"]
    FE -- "STOMP / SockJS" --> API
    API --> DB[("MySQL")]
    API --> R[("Redis")]
    API -. "이벤트 발행" .-> AL["ActivityLogService"]
    AL -- "AFTER_COMMIT + @Async 저장" --> DB
    AL -- "캐시 무효화" --> R
```

구성 요소 상세

```
Frontend (React + Vite)
  ├── REST API (Axios)          → Spring Boot
  └── WebSocket (STOMP/SockJS)  → Spring Boot

Spring Boot Backend
  ├── JwtAuthenticationFilter   — HTTP 요청 JWT 검증
  ├── StompChannelInterceptor   — WebSocket CONNECT JWT 검증
  ├── ChatMessageController     — 실시간 메시지 처리
  ├── ActivityLogService        — 이벤트 비동기 수집 (@Async + ApplicationEvent)
  └── ContributionService       — 기여 집계 (Redis 캐싱)

Redis
  ├── users:online:{userId}     — 온라인 상태
  ├── read:{roomId}:{userId}    — 읽음 처리
  ├── contrib:summary:{roomId}  — 기여 집계 캐시
  └── refresh:{jti}             — 발급한 Refresh Token (회전·폐기용)

MySQL
  └── user / chat_room / message / mention / task / activity_log
```

---

## 화면

| 로그인 | 채팅 |
|---|---|
| ![login](docs/images/login.png) | ![chat](docs/images/chatRoom.png) |

| 팀 기여 대시보드 | CSV Export |
|---|---|
| ![dashboard](docs/images/dashboard.png) | ![csv](docs/images/csvExport.png) |

---

## 설계 결정

**1. 기여도는 방(room) 단위로 집계한다**
`ActivityLog`에 `room_id`를 두고 `GROUP BY (user_id, type)` 한 번으로 방 멤버 전체를 집계합니다.
같은 유저가 여러 방에 있어도 다른 방의 활동이 섞이지 않습니다. 멤버 수만큼 쿼리가 늘어나는 N+1도 없습니다.

**2. 되돌릴 수 있는 지표는 로그가 아니라 현재 상태로 계산한다**
Task를 완료했다가 진행중으로 되돌릴 수 있으므로, "완료 Task 수"는 로그를 세지 않고 현재 `COMPLETED` 상태인 Task에서 계산합니다.
`ActivityLog`는 이력(append-only)으로만 남깁니다.

**3. 로그는 커밋 이후에 비동기로 기록한다**
`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`로 기록하므로 트랜잭션이 롤백되면 유령 로그가 남지 않고,
로그 저장이 실패해도 메시지·Task 처리에는 영향이 없습니다. 이벤트에는 ID와 enum만 담아 비동기 시점의 Lazy 로딩 문제를 피했습니다.

**4. 캐시는 쓰기 이후에 무효화하고, Redis 장애 시 DB로 대체한다**
집계 결과는 Redis에 캐싱(TTL 10분)합니다. 로그 저장과 Task 상태 변경이 커밋된 뒤에 해당 방의 캐시만 지웁니다.
`CacheErrorHandler`로 Redis 장애 시에도 DB 조회로 응답합니다.

**5. Refresh Token은 1회용으로 회전하고, 재사용되면 전부 폐기한다**
Refresh Token에 jti를 넣고 Redis에 기록합니다. 재발급할 때마다 새 토큰을 주고 쓴 토큰은 `GETDEL`로 지워서, 같은 토큰으로 동시에 요청해도 한쪽만 성공합니다.
서명은 유효한데 저장소에 없는 토큰이 오면 탈취 후 재사용으로 보고 그 유저의 Refresh Token을 모두 폐기합니다. 프론트는 동시에 여러 요청이 401을 받아도 refresh를 한 번만 보냅니다.
로그아웃은 Refresh Token을 폐기하고, Access Token은 stateless라 만료(30분)까지 유효합니다.

**6. 메시지와 멘션은 한 트랜잭션, 알림은 커밋 후에 보낸다**
메시지와 멘션을 같은 트랜잭션에서 저장하고, 멘션 알림(STOMP)과 활동 로그는 `AFTER_COMMIT` 이벤트로 보냅니다. 롤백된 메시지에 알림이 나가지 않습니다.

**7. 방 참가는 초대 코드로만 한다**
방 id는 순차 숫자라 추측할 수 있으므로, 방 id만으로는 참가할 수 없고 멤버에게 받은 초대 코드가 필요합니다. 코드가 유출되면 방장이 재발급해서 이전 코드를 무효화합니다.

**8. 점수가 아니라 breakdown을 공개한다**
단일 점수 대신 메시지·멘션·Task 생성/완료를 항목별로 보여 줘서, 점수 최적화 행동이 드러나도록 했습니다.

---

## ERD

| 테이블 | 주요 컬럼 |
|---|---|
| user | id, username, email, password, role, created_at |
| chat_room | id, name, type, invite_code, created_at |
| chat_room_member | id, chat_room_id, user_id, role, joined_at |
| message | id, chat_room_id, sender_id, content, created_at |
| mention | id, message_id, mentioner_id, mentioned_id, created_at |
| task | id, title, chat_room_id, assignee_id, message_id, status, created_at, completed_at |
| activity_log | id, user_id, room_id, type, reference_id, created_at |

---

## API 명세

### 인증
| Method | URL | 설명 |
|---|---|---|
| POST | `/api/auth/signup` | 회원가입 |
| POST | `/api/auth/login` | 로그인 → 토큰 발급 |
| POST | `/api/auth/refresh` | 토큰 재발급 (Refresh Token 회전) |
| POST | `/api/auth/logout` | 로그아웃 (Refresh Token 폐기) |

### 채팅방
| Method | URL | 설명 |
|---|---|---|
| GET | `/api/rooms` | 내 채팅방 목록 |
| POST | `/api/rooms` | 채팅방 생성 |
| POST | `/api/rooms/join` | 초대 코드로 채팅방 참가 |
| POST | `/api/rooms/{id}/invite-code` | 초대 코드 재발급 (방장) |
| GET | `/api/rooms/{id}/members` | 멤버 목록 |
| GET | `/api/rooms/{id}/messages` | 채팅 내역 (cursor 페이지네이션) |

### Task
| Method | URL | 설명 |
|---|---|---|
| POST | `/api/tasks` | Task 생성 |
| PATCH | `/api/tasks/{id}/status` | 상태 변경 |
| GET | `/api/rooms/{id}/tasks` | 채팅방 Task 목록 |
| GET | `/api/tasks/my` | 내 Task 목록 |

### 기여 대시보드
| Method | URL | 설명 |
|---|---|---|
| GET | `/api/rooms/{id}/contributions` | 멤버별 기여 breakdown |
| GET | `/api/rooms/{id}/health` | 팀 건강도 지표 |
| GET | `/api/rooms/{id}/contributions/export` | CSV Export |

### WebSocket (STOMP)
| 구분 | 경로 | 설명 |
|---|---|---|
| 연결 | `/ws` | SockJS 엔드포인트 |
| 발행 | `/pub/chat.send` | 메시지 전송 |
| 구독 | `/topic/room.{roomId}` | 채팅방 메시지 수신 |
| 구독 | `/topic/user.{userId}` | 개인 멘션 알림 수신 |

---

## 실행 방법

### 사전 요구사항
- Java 17
- Node.js 20
- Docker, Docker Compose

### 로컬 개발 환경

**1. 인프라 실행 (MySQL + Redis)**
```bash
docker-compose up -d
# MySQL: localhost:3308, Redis: localhost:6380
```

**2. 백엔드 실행**
```bash
./gradlew bootRun
# http://localhost:8080
```
로컬 실행 시 데모 데이터가 자동 생성됩니다. (`DataInitializer`, prod/test 프로필에서는 실행되지 않음)

| 계정 | 이메일 | 비밀번호 |
|---|---|---|
| alice | alice@flowork.dev | password1234 |
| bob | bob@flowork.dev | password1234 |
| carol | carol@flowork.dev | password1234 |

**3. 프론트엔드 실행**
```bash
cd frontend
npm install
npm run dev
# http://localhost:5173
```

### 환경변수 설정

`application.yml`의 값은 **로컬 개발 전용 기본값**이며, 아래 환경변수로 덮어씁니다. (운영은 `.env`, 배포 항목 참고)

| 환경변수 | 설명 | 로컬 기본값 |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | MySQL 접속 정보 | localhost:3308 / root / 개발용 |
| `REDIS_HOST` | Redis 호스트 | localhost (포트 6380) |
| `JWT_SECRET` | JWT 서명 키 (32자 이상) | 개발용 값 |
| `CORS_ALLOWED_ORIGINS` | REST·WebSocket 공통 허용 출처 (쉼표 구분) | `http://localhost:5173` (운영 기본값은 비움 = 같은 출처만) |

프론트엔드는 기본으로 같은 출처의 `/api`, `/ws`를 호출합니다. 로컬은 Vite dev server가, 운영은 nginx가 백엔드(8080)로 프록시하므로 별도 설정이 필요 없습니다.
백엔드를 다른 주소에 둘 때만 `frontend/.env.local`에 `VITE_API_URL`, `VITE_WS_URL`을 지정합니다.

---

## 테스트

MySQL/Redis 없이 실행됩니다. (H2 in-memory + 테스트용 로컬 캐시)

```bash
./gradlew test
```

| 검증 내용 |
|---|
| 완료 Task 수가 현재 상태를 따른다 (완료 → 되돌리면 차감, 로그 이력은 유지) |
| 같은 유저가 두 방에 있어도 기여 집계가 방별로 분리된다 |
| 팀 건강도(health)도 방 단위로 집계된다 |
| 트랜잭션이 롤백되면 `activity_log`에 기록이 남지 않는다 |
| 방 멤버가 아닌 유저는 Task 담당자로 지정할 수 없다 |
| 방 활동 집계(`/activity`)는 이 방의 로그와 멤버만 보여 준다 |
| 빈 메시지·1000자 초과 메시지는 거절되고, 채팅 내역 size는 1~100으로 제한된다 |
| 회원가입 username(영문·숫자·밑줄 2~20자)과 비밀번호(8~64자) 검증 |
| CSV Export 값은 수식 실행(CSV injection)이 되지 않도록 이스케이프된다 |
| Flyway 마이그레이션 스키마가 JPA 엔티티와 일치한다 (`ddl-auto=validate`) |
| Flyway 도입 전 DB도 baseline 후 V2부터 적용되어 기동되고, 기존 방에 초대 코드가 채워진다 |
| 방 참가는 초대 코드로만 되고, 재발급하면 이전 코드는 무효가 된다 (재발급은 방장만) |
| Refresh Token은 한 번만 쓸 수 있고, 재사용되면 그 유저의 Refresh Token이 모두 폐기된다 |
| 로그아웃한 Refresh Token으로는 재발급할 수 없고 다른 기기 토큰은 유지된다 |
| 메시지·멘션은 함께 커밋되고, 롤백되면 멘션 알림이 나가지 않는다 |
| 이미 완료된 Task를 다시 완료로 바꿔도 소요 시간이 바뀌지 않는다 |
| CORS는 설정된 출처만 허용한다 (WebSocket과 같은 목록) |

---

## 배포

### Docker Compose 운영 배포

```bash
# 루트 디렉토리
cp .env.example .env
# .env 파일 값 설정 후

docker-compose -f docker-compose.prod.yml up -d --build
```

운영 DB 스키마는 Flyway(`src/main/resources/db/migration`)가 기동 시 생성하고, JPA는 `ddl-auto: validate`로 엔티티와 일치하는지만 검증합니다. 로컬은 개발 편의를 위해 `ddl-auto: update`를 씁니다.

### 환경변수 (.env)
```
MYSQL_ROOT_PASSWORD=
MYSQL_DATABASE=flowork
MYSQL_USERNAME=
MYSQL_PASSWORD=
JWT_SECRET=
```

### AWS EC2 배포 순서 (가이드, 실제 배포는 하지 않음)
```
1. EC2 인스턴스 생성 (Ubuntu 22.04, t2.micro 이상)
2. Docker, Docker Compose 설치
3. git clone
4. .env 파일 작성
5. docker-compose -f docker-compose.prod.yml up -d --build
```

---

## 프로젝트 구조

```
.                                 # 백엔드 (Spring Boot)
├── src/main/java/com/flowork/flowork/
│   ├── common/
│   │   ├── config/               # Redis, Cache, Async 설정
│   │   └── init/                 # 로컬 데모 데이터 (DataInitializer)
│   ├── domain/
│   │   ├── activity/             # ActivityLog 이벤트 수집
│   │   ├── chat/                 # 채팅방, 메시지, 멘션
│   │   ├── contribution/         # 기여 집계 + 캐시 무효화(evictor)
│   │   ├── task/                 # Task 관리
│   │   └── user/                 # 사용자, 인증
│   ├── security/                 # JWT, Spring Security, STOMP 인증
│   └── socket/config/            # WebSocket 설정
├── src/test/                     # 통합 테스트 (H2)
│
├── frontend/                     # 프론트엔드 (React + Vite)
│   └── src/
│       ├── api/                  # Axios 인스턴스, API 함수
│       ├── store/                # Zustand 전역 상태
│       ├── hooks/                # useWebSocket
│       ├── pages/                # 라우팅 페이지
│       └── components/           # chat / task / dashboard
│
├── docs/images/                  # 화면·검증 캡처
├── docker-compose.yml            # 로컬 개발용 (MySQL, Redis)
└── docker-compose.prod.yml       # 운영 배포용
```

---

## 회고

### 겪은 문제와 해결
| 문제 | 원인 | 해결 | 검증 |
|---|---|---|---|
| 방마다 기여가 섞여 집계됨 | `ActivityLog`에 방 정보가 없었음 | `roomId` 추가, `GROUP BY` 1회 집계 | 통합 테스트 + MySQL 직접 확인 |
| 완료했다가 되돌려도 완료 수가 안 줄어듦 | 로그 개수로 완료 수를 셌음 | 현재 Task 상태로 계산, 로그는 이력으로만 유지 | 통합 테스트 |
| 롤백돼도 로그가 남을 수 있음 | 커밋 전에 이벤트를 처리함 | `AFTER_COMMIT` + `fallbackExecution` | 롤백 테스트 |
| 팀 건강도(health)가 모든 방을 합산 | 위와 같은 방 단위 누락, 멤버별 N+1 | 방 단위 쿼리 2회로 변경 | 통합 테스트 + MySQL 직접 확인 |

### 배운 점
- 화면이 정상이어도 **숫자는 틀릴 수 있습니다.** 그래서 집계 결과 자체를 테스트로 고정했습니다.
- 같은 종류의 누락(방 단위 분리)이 두 곳에 있었습니다. 하나를 고치면 같은 패턴을 전수 확인해야 합니다.
- 이벤트와 비동기는 **트랜잭션 경계**와 함께 설계해야 합니다. 커밋 전후 어느 쪽에서 실행되느냐로 결과가 달라집니다.
- 로그 기반 집계는 소급되지 않습니다. 로그를 도입하기 전 데이터는 집계에 잡히지 않습니다.

### 한계와 다음 단계
- 아직 실제 서버에 배포하지 않았습니다. (Docker 배포 파일까지 준비)
- 통합 테스트는 H2로 돌립니다. MySQL 고유 동작은 직접 확인했고, 이후 Testcontainers로 옮길 계획입니다.
- Redis 장애 시 DB로 대체하는 동작과 쿼리 수 전후 비교는 아직 측정하지 않았습니다.

---

## 개발 기간

**12주** (기획 설계 → 환경 구축 → 핵심 기능 → 부가 기능 → 대시보드 → 배포 준비)

| 주차 | 내용 |
|---|---|
| 1~2주 | 요구사항 분석, ERD 설계, API 명세 |
| 3주 | Spring Boot 초기화, Docker, Redis 연동 |
| 4주 | JWT 인증 시스템 |
| 5주 | ChatRoom CRUD, WebSocket 연결 |
| 6주 | 실시간 메시지, 읽음 처리 |
| 7주 | 멘션 시스템, ActivityLog 연동 |
| 8주 | Task 관리 |
| 9주 | ActivityLog 파이프라인 완성 |
| 10주 | 기여 집계 API, Redis 캐싱 |
| 11주 | 대시보드 UI, CSV Export |
| 12주 | 배포 준비, README |