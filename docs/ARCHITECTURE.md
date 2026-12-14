# 시스템 구조와 기술적 의사결정

기준: 2026-12-10, `36f8bc6`의 코드. 현재 동작을 설명하며 [PLAN.md](PLAN.md)는 초기 목표로 보존한다. 의사결정 이유는 현 구조의 목적과 제약을 정리한 것이며, 근거 없는 과거 발언을 인용하지 않는다.

## 구조

```mermaid
flowchart LR
  WEB[반응형 웹] --> SESSION[세션 인증 및 CSRF]
  PHONE[단축어 / Android 실험 앱] --> TOKEN[기기 Bearer 인증]
  SESSION --> CTRL[Controller]
  TOKEN --> INGEST[IngestionService]
  CTRL --> LEDGER[LedgerService / 계획 계산]
  INGEST --> LEDGER
  LEDGER --> REPO[JPA Repository]
  REPO --> DB[(MySQL 또는 H2)]
  CTRL --> AI[AiCoach: 기본 비활성]
  AI -. 동의한 월별 집계만 .-> EXTERNAL[OpenAI Responses API]
```

브라우저 UI와 API는 같은 Spring Boot 앱이 제공한다. `src/main/resources/static`의 HTML·CSS·JavaScript가 실제 화면이며 별도 프런트엔드 빌드 시스템은 없다. Thymeleaf 의존성은 있으나 현재 화면의 주 구현 방식이 아니다. Bootstrap·Chart.js·Gemini는 초기 기획이고 현재 채택된 구현으로 기록하지 않는다.

## 코드 지도

| 위치 | 책임 |
| --- | --- |
| `src/main/java/pfs/PfsApplication.java` | 실행 진입점 |
| `src/main/java/pfs/app/AccountController.java`, `SecurityConfig.java`, `DeviceTokenFilter.java` | 계정·세션·기기 인증 |
| `LedgerController.java`, `LedgerService.java` | 거래 API·검증·저장·조회·수정·삭제 |
| `IngestionRequest.java`, `IngestionService.java` | 수집 시각·기존 요청 호환·중복 의심·잠금 |
| `PlanningController.java`, `SettlementController.java` | 통계·예산·목표·반복 규칙·정산 |
| `AiCoach.java`, `AiController.java` | 외부 AI 연결과 동의 확인 |
| `Models.java`, `Accounts.java`, `Entries.java` 및 나머지 Repository | 엔티티 및 조회 |
| `src/main/java/pfs/transaction/` | legacy-test 프로필 전용 이전 결제 API |
| `src/main/resources/db/migration/{h2,mysql}/` | 공급자별 Flyway 스키마 |
| `src/test/java/pfs/` | 통합·계약·보존·모의 AI 테스트 |
| `mobile/android/` | 별도 Gradle Android 앱; 순수 Java 파서는 서버 테스트에 포함 |
| `scripts/`, `deploy/` | 로컬 실행·조회·백업·이전 및 배포 준비 |

## 기술 스택

Java 17, Spring Boot 4.2.0, Gradle Wrapper 9.9.2, Spring MVC/Security/Data JPA, Hibernate, Flyway, Jackson, MySQL Connector/J, H2를 사용한다. 정확한 직접 의존성은 `build.gradle`, 실제 해석 버전은 Gradle 결과를 확인한다. Android는 SDK 35/min 26, AGP 8.9.2, WorkManager 2.10.1이며 APK는 미검증이다.

## 데이터 구조

모든 회원별 테이블의 `owner_id`는 accounts를 참조한다. JPA는 owner ID 스칼라 값을 사용하고 SQL 마이그레이션이 외래 키를 생성한다.

| 테이블 | 주요 필드·제약 |
| --- | --- |
| accounts | 자동 증가 id, 고유 email, password_hash, display_name, created_at, settlement_time |
| devices | owner_id, name, 고유 token_hash, revoked, created_at |
| ledger_entries | id, version, owner_id, amount(NUMERIC(12,0)), merchant, kind/category/source, occurred_at/received_at, note, settled/deleted, 고유 dedup_key, payload_hash |
| ledger_entries의 V3 확장 | captured_at, time_basis, capture_group, duplicate_suspected, duplicate_of_id; owner+group+capture 인덱스 |
| monthly_budgets | owner_id+month_key 고유 조합, amount |
| saving_goals | title, target_amount, saved_amount, target_date |
| recurring_rules | merchant, amount, kind, category, day_of_month, starts_on, active |
| flyway_schema_history | 마이그레이션 적용 기록 |

`duplicate_of_id`는 비교 대상의 ID이며 현재 FK 제약이 없다. legacy `payments`는 이전 H2 데이터이며 `legacy_h2_payments`는 이전 도구가 만드는 보존 테이블로, 새 Flyway DB에 항상 존재하는 테이블이 아니다. 이전 익명 거래를 임의의 새 사용자에게 배정하지 않는다.

## 결정 기록

| 결정 | 이유 | 결과·한계 |
| --- | --- | --- |
| 단일 Spring 앱+정적 UI | 작은 팀의 실행·배포 단순화 | 별도 SPA 프레임워크 미사용 |
| 웹 세션/CSRF와 기기 토큰 분리 | 브라우저 수정 보호 및 전송 전용 최소 권한 | 기기 키로 거래 조회·수정 불가; 사용자 ID는 인증에서 결정 |
| BCrypt(12), 기기 키 SHA-256 | 비밀번호 평문 및 재사용 가능한 기기 키 원문 저장 방지 | 기기 키는 최초 발급 응답에만 표시; 자동 만료는 없음 |
| MySQL 로컬 전환, H2 유지 | 파일 잠금 없이 서버와 조회 도구 동시 접근; 가벼운 테스트 유지 | 새 PC에는 MySQL 설정 필요; 두 DB는 자동 동기화하지 않음 |
| Flyway, ddl-auto=none | 구조 변경을 명시적으로 관리하고 데이터 보존 | 공급자별 마이그레이션 모두 검증 필요 |
| 원 단위 BigDecimal | 부동소수점 오차 없이 정수 KRW 관리 | 다중 통화 미지원 |
| UTC 시각·한국시간 집계 | 전송 시각 표준화와 한국 월 경계 일치 | 운영 세션 시간대는 별도 검증 필요 |
| 논리 삭제·고유 재전송 키 보존 | 삭제한 요청의 재전송이 새 거래를 만들지 않게 함 | 복원·보존 기간 정책 미구현 |
| eventId 선택, 서버 DB ID 사용 | 단축어 UUID 설정 부담 제거 | eventId 없으면 동일 요청도 새 행; 정확히 한 번 보장 안 함 |
| 수집 시각과 실제 거래 시각 분리 | 실행 시각을 실제 결제 시각으로 오인하지 않게 함 | 실제 시각 없으면 occurredAt에 수집 시각을 대입하고 근거 표기 |
| 유사 거래 표시, 자동 삭제 안 함 | 같은 금액의 정상 연속 거래 보존 | 표시된 거래도 집계 포함; 수동 검토 필요 |
| 사용자 계정 행 쓰기 잠금 | 동일 사용자·여러 기기·서버의 수신 경쟁 제어 | 계정별 직렬 처리로 처리량 제한; 타임아웃 가능 |
| 외부 AI 기본 비활성·동의 후 집계만 | 개인정보 전송 최소화, 계산은 Java에서 수행 | 모의 응답만 검증, 실제 모델 품질·요금 미검증 |

### 수신 시간과 중복 정책

`occurredAt`은 거래/원장 시각, `capturedAt`은 기기 수집 시각, `receivedAt`은 서버 수신 시각이다. `paidAt`은 capturedAt 호환 이름이지 실제 결제 시각의 증거가 아니다. 수신 시 occurredAt → capturedAt → 서버 현재 시각 순서로 원장 시각을 정하고 timeBasis로 근거를 남긴다. 기존·수동 거래의 timeBasis는 null일 수 있다. 기존 값을 추정해 역채우지 않는다.

eventId가 있으면 사용자+기기(또는 수동/반복 범위)+출처+ID를 해시하여 중복을 판별한다. 내용이 같으면 기존 행, 다르면 409다. 없는 경우 사용자·출처·거래 유형·금액·정규화 가맹점(NFKC, 공백, 소문자)이 같고 capturedAt 차이가 ±120초이면 중복 의심으로 표시한다. 삭제되지 않은 후보 중 가장 작은 ID를 참조한다. 후보 조회 전 신규 captureGroup을 지정하지 않아 자기 자신과 일치하는 문제를 방지한다.

### 계산 정책

순지출=지출-환불, balance=수입-순지출이며 이체는 제외한다. balance는 실제 계좌 잔액이 아니다. 저축 목표의 남은 금액을 이번 달부터 목표 월까지의 월수(최소 1)로 나눠 올림한다. 투자 수익이나 성공 확률을 예측하지 않는다. 반복 거래는 최근 12개월과 당월 중 이미 도래한 날만 사용자가 적용하며 없는 날짜는 말일로 조정한다. 정산 알림은 열린 화면의 주기 조회이며 서버 푸시가 아니다.

## 프로필과 환경

| 프로필/방법 | 연결·제약 |
| --- | --- |
| 직접 실행 기본 local | H2 `data/pfs`, localhost, 기본 8080 |
| Start-PFS.ps1 기본 | mysql-local, localhost:8081, 로컬 설정 필요 |
| Start-PFS.ps1 -Database h2 | local, localhost:8081 |
| -Phone | 바인딩 0.0.0.0; LAN 허용일 뿐 인터넷 접속 보장 아님 |
| prod | DB_URL/DB_USERNAME/DB_PASSWORD, PORT 기본 8080, Secure 쿠키 |
| test/legacy-test | 테스트 전용; 실제 서비스에서 legacy-test 사용 금지 |

로컬 MySQL은 `pfs_local`과 `PFS_MYSQL_USER/PFS_MYSQL_PASSWORD`를 사용한다. Start-PFS는 무시된 `work/mysql-local.json`의 username/password를 읽는다. 조회는 viewerUsername/viewerPassword를 사용한다. 저장소에는 키 이름과 준비 절차만 기록하고 값은 로컬에서 별도로 설정한다. 조회/백업 스크립트는 127.0.0.1:3306과 DB 이름을 고정 사용하므로 다른 환경에서는 검토가 필요하다.

`deploy/compose.yaml`은 MySQL 8.4+앱+Caddy 2 HTTPS 구성이며 준비 단계다. DB는 호스트에 공개하지 않고 프록시의 80/443만 공개한다. 외부 도메인·DNS·TLS·복구·보안 검증은 별도 작업이다. 외부에서 노트북에 수신하려면 HTTPS 터널 또는 외부 배포가 필요하며 현재 LAN 주소만으로 LTE/다른 Wi-Fi에서 접속할 수 없다.

## 문서 운영

### 후속 결정: 무료 외부 수신 (2026-12-10, 미커밋)

사용자의 외부 접속·무료 주소 요구에 따라 Tailscale Funnel을 수신 전용 Java 게이트웨이 앞에 연결한다. 공유기 설정 없이 HTTPS를 제공하기 위한 선택이다. 웹앱·DB 전체 대신 health/ingest만 노출하고 기존 Controller는 유지한다. Funnel은 베타·대역폭 제한이 있으며 외부 검증은 미완료다. 기기·tailnet 이름 변경 시 주소가 바뀔 수 있다. 운영 복구와 절전 대응은 별도 과제다. [외부 연결 안내](REMOTE_ACCESS.md)를 따른다.

게이트웨이는 `scripts/IngestGateway.java`, 127.0.0.1:8082 → PFS:8081이다. 서비스 내부 변경이 아닌 외부 노출 경계를 추가한 것이다.

규칙은 AGENTS.md, 현재 상태는 PROGRESS.md, 변경 기록은 CHANGELOG.md, 기술 결정은 이 문서, API 계약은 API.md가 기준이다. DEVELOPMENT/MYSQL_LOCAL/INGEST_API는 상세 안내로 보존한다. 과거 TEST_REPORT·PDF·PLAN의 날짜와 전제를 확인하며 최신 계약과 충돌하면 API.md 및 코드를 우선하고 충돌을 기록한다.
