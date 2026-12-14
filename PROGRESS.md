# PFS 개발 진행 현황

최종 문서 정리: 2026-12-14 (한국시간). 이전 게시 소스 커밋: `36f8bc6`.

## 최신 인계 요약 — 2026-12-14

- 사용자 승인으로 현재 변경을 `feature/transaction-receive`에 커밋·게시하는 작업이다. main 병합은 범위에 포함하지 않는다. 정확한 게시 커밋은 Git 이력과 원격 브랜치에서 확인한다.
- 외부 HTTPS 수신 게이트웨이, Tailscale Funnel 실행 도구, 날짜 오류 진단과 테스트, 한국어 개발 인계 문서를 게시 대상에 포함한다. DB·비밀번호·기기 키·임시 파일은 제외한다.
- 12월 12일 아이폰에서 보낸 가상 거래 ID 10·11의 수신 및 MySQL 저장을 확인했다. capturedAt JSON 항목을 텍스트로 다시 설정한 뒤 수신에 성공했다. 이전 길이 4 오류의 실제 원문은 확보하지 않았으므로 원인을 확정하지 않는다.
- 실제 카드 결제 트리거 및 LTE/5G만 사용한 전송은 검증 완료로 기록하지 않는다. 자동 시작·장애 복구·오프라인 재전송도 미완료다.
- 사용자 요청에 따라 송금 자동 수집은 보류한다. 기존 수동 TRANSFER 거래 기능은 유지한다.
- 최근 실행 검증은 날짜 테스트 4개와 수신 API 테스트 15개, 총 19개 성공 및 bootJar 성공이다. 아래 전체 89개 성공·1개 제외는 12월 10일의 별도 기록이다. 이번 게시 작업에서 테스트를 새로 실행한 것으로 해석하지 않는다.
- 다음 작업: `docs/REMOTE_ACCESS.md` 절차로 모바일 데이터 수신을 확인하고, 단축어 실제 거래 변수·트리거를 검증한다. 이후 `scripts/Start-PFS.ps1`, `scripts/Start-IngestGateway.ps1`, `scripts/Start-PFSTunnel.ps1`의 자동 시작·복구를 설계한다.

아래 Git 상태·미커밋·로그인 대기·오류 확인 요청은 당시 작업 기록이다. 최신 상태는 위 요약과 실제 Git/프로세스 상태를 우선한다.

## 최초 인계 시작점과 Git 상태 (2026-12-10 기록)

- 프로젝트명: PFS(Personal Financial Statement). 회원별 웹 가계부와 목표·정산을 통해 지속적인 재무 관리를 지원한다.
- 현재 브랜치: `feature/transaction-receive`. HEAD와 로컬 원격 추적 브랜치는 `36f8bc6`이다.
- 작업 시작 시 미커밋 변경 없음. 이번 문서 관리 체계는 로컬 변경이며 별도 커밋·push 전이다.
- 로컬 `main`은 `25e04c5`, 캐시된 `origin/main`은 `3845698`. 기능 브랜치의 MVP는 main에 병합하지 않았다. 이번 문서 작업에서 원격 fetch는 하지 않았으므로 다른 사람이 이후 변경했는지는 재확인한다.
- 이전 `36f8bc6` 업로드는 확인되었지만 이번 작업의 원격 push/merge는 승인되지 않았다.
- [AGENTS.md](AGENTS.md) → 이 문서 → [ARCHITECTURE](docs/ARCHITECTURE.md) → [API](docs/API.md) 순으로 읽는다.

## 상태별 구현 범위

| 상태 | 내용 | 근거 |
| --- | --- | --- |
| 구현 완료·로컬 검증 | 회원가입·세션 로그인·로그아웃, 사용자별 권한 | AccountController, SecurityConfig, AppIntegrationTests |
| 구현 완료·로컬 검증 | 거래 CRUD, 논리 삭제, 버전 충돌 검사, 유형·분류 | LedgerController, LedgerService |
| 구현 완료·로컬 검증 | 월별 통계·예산·저축 목표, 규칙 기반 코칭 | PlanningController |
| 구현 완료·한정 범위 | 정산 설정·상태·거래별 처리, 반복 규칙 수동 반영 | SettlementController, PlanningController |
| 구현 완료·서버 테스트 | 기기 키 발급·폐기, 가상 거래 수신, eventId 선택, 수집 시각 및 중복 의심 표시 | IngestionService, IngestionContract |
| 구현 완료·기록 확인 | 로컬 MySQL 전환, H2 원본 보존, 조회·백업 스크립트 | MYSQL_LOCAL.md, scripts/ |
| 진행 중 | 실제 아이폰 거래 트리거·금액 변수·잠금 실행·오프라인 복구 | 서버 수신 테스트와 실제 결제 자동화는 별개 |
| 진행 중 | Android 가상 알림 앱·WorkManager·키 저장 | parser 테스트만 확인; APK·실기기 미검증 |
| 진행 중 | PWA manifest·오프라인 안내, 외부 AI 연결부, 배포 설정 | 실제 설치·외부 AI 호출·공개 운영 미검증 |
| 개발 예정 | 앱 종료 푸시, 반복 거래 스케줄러, 고급 검색·내보내기·복원, 대량 조회 최적화 | 대응 기능 미구현 |

아이폰에서 가상 요청을 보내 MySQL에 저장한 이전 확인 기록은 있으나, 실제 결제 자동 수집 성공 근거는 없다. 학교 보고서의 완료 범위에서 휴대폰 자동 수집은 제외한다.

## 진행 중인 작업

### 2026-12-12 단축어 오류 확인

사용자 승인 후 IngestionRequest 날짜 오류를 개선했다. 필드명·길이·실패 위치·문자 코드만 반환하며 원문·키·거래 본문은 기록하지 않는다. IngestionDateTests 4개와 IngestionApiTests 15개, 합계 19개 성공 및 bootJar 성공. 이번 실행의 XML은 이 19개이며 이전 전체 90개 기록과 구분한다. PFS를 기존 MySQL·8081로 재시작했고 HTTPS에서 숨은 U+200B 진단과 정상 ISO의 다음 금액 검증 도달을 확인했다. 이 재검증은 amount=0을 사용해 원장 행을 만들지 않았고 검증 키는 폐기했다. 다음 작업: 사용자가 같은 단축어를 한 번 실행해 새 message의 필드·길이·위치·문자 코드를 전달하면 실제 원인을 판별한다. 아직 사용자의 실제 날짜 오류 원인은 확정되지 않았다. 변경은 미커밋·미push다.

사용자가 확인한 날짜 문자열은 `2026-12-12T13:51:09+09:00`으로 지원 형식이다. 날짜 값 자체의 형식 오류로 단정할 수 없으며 실제 JSON 직렬화 결과는 미확인이다. 이후 사용자가 네트워크 연결 유실을 보고했다. 즉시 확인한 로컬 8081·8082 health와 외부 HTTPS health는 모두 200/UP, Tailscale은 Running/Funnel on이었다. 당시 휴대폰 요청의 실패 원인은 아직 확정하지 못했다. 다음 단계는 휴대폰 Safari에서 같은 HTTPS /api/health를 열어 모바일 연결과 단축어 요청 문제를 구분하는 것이다. 실패한 전송이 저장됐을 수도 있으므로 무작정 반복 전송하지 않는다.

추가 날짜 검증: IngestionRequest는 DateTimeFormatter.ISO_OFFSET_DATE_TIME을 사용한다. 실제 HTTPS 서버에서 `2026-12-12T13:46:00+09:00`, `2026-12-12T04:46:00Z`, 소수초 포함 오프셋 입력은 200으로 확인했다. 콜론 없는 오프셋 `+0900`은 400이다. ISO 8601의 모든 표현을 지원하는 것은 아니므로 단축어 문제로 단정하지 않는다. 기존 가상 계정에 가상 거래 3건을 만들었고 검증용 키는 폐기했다. 다음 확인은 단축어가 실제 전송하는 날짜 문자열이며 아직 확보하지 못했다. 서버 구현은 변경하지 않았다.

사용자가 `message: Not found`를 보고했다. 외부 health는 200/UP, 올바른 POST /api/ingest는 토큰 없이 401로 인증 단계까지 도달했다. GET /api/ingest 및 POST /api/ingest/는 동일한 404/Not found를 재현했다. 서버 연결은 정상이며 실제 단축어 URL·메서드 확인이 필요하다. 휴대폰 설정을 직접 확인하지 않았으므로 원인을 확정하지 않는다. 다음 작업: URL 끝 슬래시·쿼리 없이 /api/ingest, POST 설정 확인 후 재실행. 키를 가린 화면으로 확인 가능하며 실제 키는 공유하지 않는다. 코드·데이터는 변경하지 않았다.

1. 대화 기록에 의존하지 않는 문서 체계 구축: README, AGENTS, PROGRESS, CHANGELOG, ARCHITECTURE, API.
2. 사용자 후속 요청: 노트북을 켜둔 상태에서 다른 Wi-Fi·모바일 데이터로 수신 가능한 HTTPS 외부 접속 개발 시작. 현재 LAN 주소만으로는 불가능하며 터널 또는 외부 서버가 필요하다. 상세 진행 결과는 이 문서에 추가한다.

### 외부 수신 후속 작업 (2026-12-10)

**최신 결과:** 사용자 로그인·Funnel 활성화 완료. 고정 ts.net HTTPS 주소에서 health 200, 루트·거래 조회 404, 키 없는 수신 401 확인. 기존 가상 테스트 계정으로 정상 요청과 동일 요청 반복을 보내 별도 ID 저장 및 두 번째 중복 의심 표시를 확인했고 로컬 인증 API로 재조회했다. 발급한 검증용 기기 키는 폐기했으며 폐기 후 401을 확인했다. 실제 금융정보는 전송하지 않았다. 실제 hostname은 `tailscale funnel status`로 확인하며 문서에 계정별 주소를 고정하지 않는다.

현재 PFS(8081), 수신 게이트웨이(8082), 백그라운드 Funnel이 실행 중이다. 실행 상태는 재개 시 재확인한다. 아래 NeedsLogin/연결 준비 기록은 이전 단계이며 해소됐다. 휴대폰 LTE/5G 실기기 전송, 프로세스 재시작, Windows 자동 시작·장애 복구·오프라인 대기열은 아직 남아 있다.

- 사용자가 임시 주소 대신 실제 지속 사용과 무료 주소를 요청했다. Tailscale Personal/Funnel의 ts.net 주소를 선택했다. 유료 도메인·Cloudflare 임시 터널은 사용하지 않는다.
- 추가 파일: `scripts/IngestGateway.java`, `Start-IngestGateway.ps1`, `Start-PFSTunnel.ps1`, `Test-IngestGateway.ps1`, `docs/REMOTE_ACCESS.md`.
- 기존 서비스 소스·DB·API는 수정하지 않았다. 문서 전용 요청 이후 외부 접속 개발이 추가 승인되어 독립 실행 도구를 추가했다.
- Java 17로 로컬 8082 게이트웨이를 실행했다. 경로·인증·본문 제한 검증 10개 성공. 기존 8081 서버를 중단하지 않았다. 외부 정상 수신·실제 거래 검증 완료는 아니다.
- cloudflared와 Tailscale 설치 완료. 현재 cloudflared는 사용하지 않는다. Tailscale 사용자 계정 연결 진행 중이며 재개 시 상태를 다시 확인한다.
- 남은 순서: 사용자 로그인 → HTTPS/Funnel 활성화 → 외부 정상 수신·휴대폰 데이터 접속 → 재시작 검증. 자동 시작·장애 복구·오프라인 대기열은 미완료다.
- 문서와 도구는 미커밋이며 GitHub 업로드하지 않았다.
- 확인된 대기 사유: Tailscale 1.106.4 설치 후 상태가 `NeedsLogin`이다. `tailscale up --timeout=10s`로 사용자 로그인 안내를 생성했으나 로그인 완료 전 대기 시간이 끝났다. 설치 실패로 판단하지 말고, 사용자 완료 응답 후 `tailscale status --json`의 BackendState를 확인한다. 로그인 링크나 계정 식별 정보는 저장소에 기록하지 않는다.
- 문서 검증: 7개 문서의 로컬 링크·코드 블록 확인 성공, PowerShell 실행/검증 스크립트 3개 문법 검사 성공, git diff --check 통과. 기존 src/build.gradle/deploy 변경 없음. 서비스 전체 테스트는 이번 문서·게이트웨이 작업에서 다시 실행하지 않았다.

## 검증 기록

2026-12-10의 기존 JUnit XML을 이번 문서 작업에서 다시 읽었다. 서비스 테스트를 새로 실행한 결과가 아니다.

| 테스트 | 성공 | 조건부 제외 |
| --- | ---: | ---: |
| AppIntegrationTests | 16 | 0 |
| IngestionApiTests (H2) | 15 | 0 |
| IngestionMySqlTests (별도 실제 MySQL) | 15 | 0 |
| AiCoachTests (모의 외부 응답) | 3 | 0 |
| MigrationPersistenceTests | 1 | 0 |
| MySqlCompatibilityTests (별도 3307 환경) | 0 | 1 |
| PaymentParserTests | 2 | 0 |
| PfsApplicationTests | 1 | 0 |
| 기존 결제 중복·저장·재시작·컨트롤러 | 36 | 0 |
| 합계 | 89 | 1 |

전체 90개, 실패·오류 0. 기존 bootJar 성공 기록 있음. 일반 실행은 MySQL 환경 설정이 없으면 해당 테스트를 제외하므로 매번 같은 숫자를 기대하지 않는다. 테스트 XML은 `build/test-results/test/`, HTML은 `build/reports/tests/test/index.html`에 생성되며 Git에는 없다. [과거 검증 기록](docs/TEST_REPORT.md)은 실행 당시 상태다.

재현: `./gradlew.bat test bootJar --no-daemon`. 실제 MySQL 수신 테스트는 `PFS_INGEST_MYSQL_TEST=true`, `PFS_INGEST_MYSQL_URL`(127.0.0.1:3306의 별도 `pfs_ingest_test_*` DB), `PFS_INGEST_MYSQL_USER`, `PFS_INGEST_MYSQL_PASSWORD` 설정이 필요하다. URL에는 UTC 및 SSL 옵션을 명시한다. 사용자 DB를 지정하지 않는다. 기존 호환 테스트는 `PFS_MYSQL_TEST=true`, `PFS_MYSQL_PASSWORD`와 3307 전용 환경을 사용한다.

## 문제와 시도한 해결 방법

| 문제 | 시도·결과 | 남은 확인 |
| --- | --- | --- |
| H2 파일 동시 접근 잠금 | MySQL로 전환하고 읽기 전용 조회 계정 사용 | 새 PC MySQL 구성은 별도 필요 |
| PowerShell 빈 인수 전달 오류 | View-DB의 Java 호출 인수 처리 보완 | 다른 PowerShell 버전에서는 재검증 |
| UTC와 한국시간 표시 혼동 | UTC 저장·조회 세션 지정, 표시 시 +09:00 변환 | 운영 프로필 세션 시간대 검증 |
| 반복 요청과 정상 연속 결제 구분 불가 | eventId 유지 + 시각 ±120초 유사 거래 표시 | 의심 거래도 합계 포함, 정확히 한 번 저장 보장 없음 |
| 실제 결제 자동화 미검증 | 가상 요청과 서버 계약 테스트 수행 | 휴대폰 트리거·잠금·네트워크 실패 검증 |
| 외부 네트워크 접근 불가 | LAN 연결까지 확인, HTTPS 터널 구성 요청됨 | 외부 모바일 데이터에서 종단 검증 |
| 과거 아이폰 응답과 H2 데이터 불일치 | DB·분리된 테스트 경로를 조사하고 보존 | 해당 과거 내역 복구는 입증되지 않음 |
| API 문서·보고서의 경로 오기 | Controller/SecurityConfig 대조로 `/api/auth/*` 확인 | 기존 PDF는 당시 산출물로 보존; 현재 명세는 API.md |

코드상 추가 한계: 목록 필터·페이지 처리는 메모리에서 수행한다. 거래 수정으로 occurredAt을 바꿔도 timeBasis는 수정하지 않는다. 중복 의심 해제 전용 API가 없다. 신규 DB에는 마이그레이션 도구가 만드는 `legacy_h2_payments`가 없을 수 있어 기존 통합 조회 스크립트의 두 번째 조회가 실패할 수 있다. 이번 문서 작업에서 기능 수정하지 않았다.

## 다음 작업과 완료 조건

| 우선순위 | 작업 | 관련 파일 | 완료 조건 |
| --- | --- | --- | --- |
| 1 | 로그인 후 Tailscale HTTPS 연결 | scripts/Start-PFSTunnel.ps1, scripts/IngestGateway.java, docs/REMOTE_ACCESS.md | 키 없는 수신 차단, 가상 수신 성공, 다른 네트워크 휴대폰 확인 |
| 2 | 최신 API 단축어 재검증 | docs/API.md, docs/INGEST_API.md, IngestionRequest.java | capturedAt/eventId 없는 가상 요청과 반복 요청 결과 확인 |
| 3 | 실제 결제 자동화 검증 계획 | docs/IPHONE_WALLET.md, docs/MOBILE.md | 승인된 테스트에서 트리거·잠금·실패 동작 기록; 비밀·실거래 원문 미기록 |
| 4 | 데이터·운영 안정화 | LedgerService.java, scripts/View-MySQL.ps1, migrations | 페이지 조회·시간 메타데이터·빈 DB 조회 문제 각각 회귀 검증 |
| 5 | 팀 검토 후 브랜치 정리 | CHANGELOG.md, Git 상태 | 사용자 승인 후 커밋·push·PR/merge를 별도 수행 |

프로세스·IP·포트는 영구 상태로 단정하지 않는다. 재개 시 `/api/health`, 포트 점유와 현재 프로필을 확인한다. 테스트 DB 정리·기존 데이터 마이그레이션 후 보존 검증은 필요 시 로컬의 관련 기록을 확인하되 DB를 추측하여 삭제하지 않는다.
