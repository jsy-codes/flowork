# Flowork

> GitHub은 코드 기여를 측정한다. Flowork는 팀 기여를 측정한다.

채팅, Task, 활동 기록을 하나의 흐름으로 통합해 팀 기여 구조를 자동 생성하는 협업 플랫폼입니다.

---

## 목차

- [프로젝트 소개](#프로젝트-소개)
- [주요 기능](#주요-기능)
- [기술 스택](#기술-스택)
- [시스템 아키텍처](#시스템-아키텍처)
- [ERD](#erd)
- [API 명세](#api-명세)
- [실행 방법](#실행-방법)
- [배포](#배포)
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
- Redis 캐싱으로 집계 성능 최적화
- CSV Export로 기여 리포트 다운로드

### 인증
- JWT 기반 Stateless 인증 (Access Token + Refresh Token)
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
  └── contrib:summary:{roomId}  — 기여 집계 캐시

MySQL
  └── user / chat_room / message / mention / task / activity_log
```

---

## ERD

| 테이블 | 주요 컬럼 |
|---|---|
| user | id, username, email, password, role, created_at |
| chat_room | id, name, type, created_at |
| chat_room_member | id, chat_room_id, user_id, role, joined_at |
| message | id, chat_room_id, sender_id, content, created_at |
| mention | id, message_id, mentioner_id, mentioned_id, created_at |
| task | id, title, assignee_id, message_id, status, created_at, completed_at |
| activity_log | id, user_id, type, reference_id, created_at |

---

## API 명세

### 인증
| Method | URL | 설명 |
|---|---|---|
| POST | `/api/auth/signup` | 회원가입 |
| POST | `/api/auth/login` | 로그인 → 토큰 발급 |
| POST | `/api/auth/refresh` | Access Token 재발급 |

### 채팅방
| Method | URL | 설명 |
|---|---|---|
| GET | `/api/rooms` | 내 채팅방 목록 |
| POST | `/api/rooms` | 채팅방 생성 |
| POST | `/api/rooms/{id}/join` | 채팅방 참가 |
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
```

**2. 백엔드 실행**
```bash
cd flowork
./gradlew bootRun
# http://localhost:8080
```

**3. 프론트엔드 실행**
```bash
cd frontend
npm install
npm run dev
# http://localhost:5173
```

### 환경변수 설정

`application.yml`
```yaml
jwt:
  secret: your-secret-key-at-least-32-characters
  access-token-expiration-ms: 1800000
  refresh-token-expiration-ms: 604800000
```

`frontend/.env.local`
```
VITE_API_URL=http://localhost:8080/api
```

---

## 배포

### Docker Compose 운영 배포

```bash
# 루트 디렉토리
cp .env.example .env
# .env 파일 값 설정 후

docker-compose -f docker-compose.prod.yml up -d --build
```

### 환경변수 (.env)
```
MYSQL_ROOT_PASSWORD=
MYSQL_DATABASE=flowork
MYSQL_USERNAME=
MYSQL_PASSWORD=
JWT_SECRET=
```

### AWS EC2 배포 순서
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
flowork/                          # 백엔드 (Spring Boot)
├── src/main/java/com/flowork/
│   ├── common/config/            # Redis, Async 설정
│   ├── domain/
│   │   ├── activity/             # ActivityLog 이벤트 수집
│   │   ├── chat/                 # 채팅방, 메시지, 멘션
│   │   ├── contribution/         # 기여 집계 대시보드
│   │   ├── task/                 # Task 관리
│   │   └── user/                 # 사용자, 인증
│   └── security/                 # JWT, Spring Security
│
frontend/                         # 프론트엔드 (React + Vite)
├── src/
│   ├── api/                      # Axios 인스턴스, API 함수
│   ├── store/                    # Zustand 전역 상태
│   ├── hooks/                    # useWebSocket
│   ├── pages/                    # 라우팅 페이지
│   └── components/               # 재사용 컴포넌트
│       ├── chat/
│       ├── task/
│       └── dashboard/
│
docker-compose.yml                # 로컬 개발용
docker-compose.prod.yml           # 운영 배포용
```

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