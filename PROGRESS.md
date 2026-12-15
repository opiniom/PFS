# PFS 미니 PC 인수인계 · 2026-12-15

## 토스 XLSX · 2026-12-15

추출된 비식별 구조를 바탕으로 Apache POI와 TossWorkbook, 업로드 UI 및 가상 파일 테스트를 추가했다. H2 및 격리 MySQL 8.4.9 테스트 77개 통과, 실패·제외 0개. Chrome 390px에서 잘못된 암호 거부, 동일 파일 재입력, 유형 선택, 가상 3건 저장 및 중복 3건 제외 확인. 재시도 시 테스트 입력 버퍼가 초기화되던 문제는 복사본 사용으로 수정했다. 실제 금융 파일은 업로드 테스트나 저장에 사용하지 않았다. 21:16 운영 mysql-local 기동 확인. 배포 JAR과 승인한 빌드의 SHA-256 일치. 로컬 8081과 Tailscale HTTPS 모두 200, health UP, XLSX 입력란과 app.js 해시 일치. 실제 토스 파일과 휴대폰 업로드는 미검증. DB 변경 없음.


## 운영 전환 · 2026-12-15

- 기존 배포 JAR과 후보 JAR은 Git 제외 work/ops/release-8a9c064에 보존했다. 별도 MySQL 13307에서 구버전 V3에 생성한 가상 계정·거래가 신버전 V4에서 유지됨을 확인하고 임시 DB 서버를 종료했다.
- 운영 전환 직전 백업 work/backups/pfs-mysql-20261215-195345-89846471.sql의 덤프 완료 표시 확인. 운영 MySQL에 V4로 ledger_entries.institution nullable 열만 추가했다. Flyway V1~V4 성공. 변경 전후 업무 테이블 6개의 기존 열과 행별 해시를 비교해 일치 확인. 기존 원장 거래는 0건이었다. 노트북 DB는 이관하지 않았다.
- 새 빌드를 127.0.0.1:18084에서 mysql-local로 기동해 health UP과 거래내역서 페이지를 확인 후 임시 서버 종료. 운영 환경에 가상 거래를 쓰지 않았다.
- 19:55 운영 전환 완료. 8081 mysql-local 기동, 배포 JAR SHA-256 일치, V1~V4 성공 및 institution 열 확인. 로컬과 Tailscale HTTPS 모두 200, health UP, 거래내역서 화면과 주간 코칭 JS 일치. 전환 직전 추가 SQL 백업 완료 표시 확인. 실제 휴대폰에서 신규 화면 로그인과 업로드는 미검증.

## 거래내역서 기반 개발 · 2026-12-15

- main f381a53의 기존 미커밋 변경 17개 파일을 archive/realtime-ingestion ca30f6a에 보존하고 feature/statement-based-ingestion에서 개발했다. 로컬 Git 작성자 미설정으로 두 로컬 커밋에만 PFS Local 별칭을 사용했다. 원격 Push, main 병합 및 기존 이력 변경 없음.
- 실시간 수집 API, 기기 토큰, 안드로이드 모듈과 연결 화면은 기능 브랜치에서 제외했다. 과거 결제 클래스 간 참조로 첫 컴파일이 실패해 연결된 네 클래스를 테스트 전용으로 함께 옮겼다. 이전 데이터와 V1~V3 파일은 보존했다.
- StatementParser, SyntheticCsv, StatementController, WeeklyController 및 H2/MySQL V4를 추가했다. Ledger, Accounts, Entries, Planning, Security, AiCoach, Models, 웹 UI, Gradle, 테스트와 docs를 갱신했다. 가상 데이터는 src/main/resources/static/example.csv에 있다. 전체 변경 목록은 git diff --name-status archive/realtime-ingestion HEAD로 확인한다.
- [회귀·브라우저 결과](docs/TEST_REPORT.md) 격리 환경 73개 통과. [CSV 규격과 재통합 안내](docs/DEVELOPMENT.md) 및 [데모 실행법](README.md) 참조. Start-StatementDemo.ps1로 18083에서 새 화면과 health UP을 확인했다. XLSX와 PDF 형식 확장은 우선 검토만 진행했다. 실제 금융기관 도입에는 비식별 샘플과 필드 매핑 확인이 필요하다.
- 기존 HTTPS health UP 및 Ollama 모델 2종 확인. 백업 work/backups/pfs-mysql-20261215-194453-311e78e7.sql 생성과 완료 표시 확인. Install-BackupTask.ps1은 CIM 접근 거부로 등록 실패했다. Windows 사용자 세션에서 등록과 복구 검증이 필요하다.
- 초기 개발 검증 당시 운영 JAR과 DB는 구버전이었다. 운영 배포 전 복원 리허설과 전환 시점을 정하고, 실행 중인 서버를 중단한 상태에서만 교체한다. 기존 로그인 전 무인 기동, 장애 재시작, 노트북 데이터 이관, 친구 계정 권한 검증도 남았다.

## 이전 서버 구축 기록

## HTTPS 연결 확인

관리자 창에서 Tailscale 로그인과 Serve 백그라운드 설정 성공. tailnet 전용 443 → 127.0.0.1:8081 확인. Windows 서비스 시작 유형 자동. 미니 PC에서 인증서 검증 성공, HTTPS 루트 200, health UP 및 새 UI 확인. 기존 동일 경로 재실행 시 변경 없이 정상 종료하도록 수정했다. PowerShell 5.1 모의 설정 4건 통과. 사용자가 휴대폰 Wi-Fi를 끄고 LTE 또는 5G에서 Tailscale을 통해 PFS HTTPS 접속에 성공했다고 확인했다. 관리자 창에서 수정본 재실행과 친구 계정의 접근 제한은 미검증. 아래는 이전 기록이다.

## Tailscale 설치 후

Windows 관리자 창에서 1.106.6 설치 후 NeedsLogin 확인. 한글 호스트명 출력이 깨져 JSON 파싱이 중단됐다. scripts/Enable-Tailnet.ps1에서 상태 및 Serve JSON을 UTF-8로 직접 읽도록 수정했다. Windows PowerShell 5.1에서 한글 호스트명 모의 응답 검증 통과. 샌드박스에서 서비스 접근이 제한되어 실제 로그인과 HTTPS는 관리자 창에서 재실행 필요. 아래 설치 실패 기록은 이전 시도다.

## 로그인 후 검증 · 18시 46분 이후

- 수동 시작 전 18시 44분 Ollama 및 mysql-local 기동 로그 확인. 8081 health UP과 새 UI 확인, 8080 닫힘 및 H2 파일 잠금 해제. MySQL 8.4.9 TLS 조회, 자동 시작 설정 및 두 바인딩 127.0.0.1 확인. MySQL uptime 7421초라 이번 로그인 직전 서비스 재시작은 입증되지 않았다.
- Ollama 0.40.22 및 두 모델 목록 정상. 14B 직접 한국어 응답 확인. 같은 JAR의 18082 메모리 H2 가상 거래 실험에서 2회 RULE_BASED 후 3차 LOCAL_AI 15.72초 및 거래 합계 검증 성공. 앞선 두 응답의 대체 원인은 미확정. 운영 DB에 테스트 거래를 입력하지 않았다.
- 서명 유효한 Tailscale MSI 재시도 시 오류 1601. work/ops/Setup-Tailscale.cmd를 사용자가 실행하면 관리자 승인 후 설정 스크립트를 호출한다. 관리자 승인, 로그인 및 외부 HTTPS 검증 대기. 실행 도우미 자체는 관리자 환경에서 미검증이다.

## 초기 점검 기록

작업 시작 시 main, 로컬 origin/main과 동일한 f381a53, 작업 트리 깨끗함. 원격 동기화와 push, merge, 커밋은 수행하지 않았다. **노트북 DB는 이전하지 않았다.** 기존 실행 서버는 재시작하지 않았다. 자세한 명령은 [운영 절차](docs/MINI_PC.md)에 있다.

- Gradle 로그와 health UP으로 H2 8080과 mysql-local 8081 동시 실행 확인. data/pfs.mv.db 사용 중. 새 JAR은 work/ops/pfs.jar에 준비했다.
- MySQL 8.4.9, MySQL84 시작 유형 자동(레지스트리 Start=2). bind_address 및 mysqlx_bind_address 모두 127.0.0.1. 두 계정 모두 TLS 접속 성공. pfs_app_local은 pfs_local 전체 권한, pfs_viewer_local은 SELECT 및 SHOW VIEW. V1~V3 성공. 세션 임시 테이블에서 가상 값 123 저장·조회 확인.
- work/mysql-local.json과 백업은 .gitignore의 work/ 규칙으로 제외된다. Backup-MySQL.ps1 실행 후 work/backups/pfs-mysql-20261215-173134-99934019.sql 완료 표시 확인. 실제 복원은 하지 않았다.
- Java 21.0.12.1, Java 17 툴체인, Gradle 9.9.2, Spring Boot 4.2.0. 최초 오프라인 테스트 의존성 누락은 온라인 다운로드로 해결했다. 샌드박스의 Mockito 동적 연결 오류는 테스트 JVM 시작 시 에이전트 지정으로 해결했다. [테스트 결과](docs/TEST_REPORT.md) 일반 80개, 별도 MySQL 16개 통과. 중간 격리 테스트의 경로 확인 및 Gradle 초기화 파일 오류는 raw 경로 비교와 절대 경로 지정으로 해결했다.
- Ollama 0.40.22 Windows ZIP 버전을 work/ollama에 설치했다. winget 접근 거부, 공식 설치 EXE 신뢰 체인 오류 및 SHA-256 일치 확인 후 실행 시 파일 이동 오류 5로 자동 롤백됐다. 대신 공식 ZIP의 SHA-256을 GitHub 릴리스 값과 대조하고 압축 해제했다. 127.0.0.1:11434 실행과 버전 확인, 클라우드 비활성화. 최초 테스트는 작업 세션에서 실행했다.
- Windows 시작프로그램 PFS-MiniPC.vbs 등록. 로그인 시 scripts/Server.ps1로 Java 및 Ollama 실행. Windows PowerShell 18081 시작·상태·종료 검증. AC 절전 대기 0초(사용 안 함), 배터리 180초. 이후 로그인 자동 실행 확인.

## 수정 범위

- build.gradle, src/main/java/pfs/app/AiCoach.java 및 AiController.java, src/main/resources/application.properties, static/app.js 및 static/index.html, src/test/java/pfs/app/AiCoachTests.java. 외부 AI와 키 의존성 제거, 동의 후 로컬 월별 집계 설명, 한국어 소비 코칭 및 잔소리, 실패 시 기존 규칙 코칭. 거래 저장 코드 변경 없음.
- scripts/Server.ps1, scripts/Test-Ollama.ps1, scripts/Enable-Tailnet.ps1 추가. AGENTS.md, PROGRESS.md, README.md, docs/MINI_PC.md, docs/DEVELOPMENT.md, docs/MYSQL_LOCAL.md, docs/TEST_REPORT.md 작성 또는 갱신.
- Git 제외 work/ops에 테스트 로그, 임시 격리 DB·소스 복사본, 테스트 스크립트, 실행 JAR과 Tailscale MSI를 보관했다.

## 사용자 개입과 남은 검증

1. 새 8081 서버로 전환 완료. 로그인 전 무인 시작 및 장애 자동 재시작은 미구성.
2. Tailscale 1.106.6 amd64 MSI 서명 확인. 현재 환경 서비스 제어 권한 거부 및 Windows Installer 1601로 설치 실패. 관리자 PowerShell에서 .\scripts\Enable-Tailnet.ps1 실행, 로그인·HTTPS 승인 및 접근 정책 확인 필요. 설치, 서비스 자동 시작, Serve, 외부 기기 검증은 미완료. 방화벽 개방 없음.
3. 백업 복구 리허설, 별도 매체와 일정 설정, 노트북 DB 이관은 별도 작업이다.

## AI 및 최종 재검증

기본 qwen3:14b(9.28 GB), 선택 qwen3:8b(5.23 GB)를 모두 내려받아 목록과 한국어 출력을 확인했다. scripts/Test-Ollama.ps1의 동일한 가상 예산 질문을 모델당 2회 실행했다. CPU는 해당 요청 동안의 시스템 전체 평균, 메모리는 Ollama /api/ps 보고치다. GPU 사용률 자체는 측정하지 못했다. CPU 추론으로 두 모델 모두 GPU 메모리 할당은 0 GiB였다.

| 모델 | 첫 요청 / 재요청 | 재요청 생성 속도 | CPU 첫 요청 / 재요청 | 모델 RAM |
|---|---:|---:|---:|---:|
| qwen3:14b | 24.53초 / 10.59초 | 6.05 토큰/초 | 50.7% / 67.0% | 9.41 GiB |
| qwen3:8b | 14.81초 / 6.31초 | 10.64 토큰/초 | 54.9% / 67.6% | 5.54 GiB |

- 이 표는 직접 API 비교이며 앱 지연시간과 다르다. 가상 금액을 직접 전달한 실험에서는 14B가 전체 예산을 외식 예산으로 오해했다. PFS는 Java가 판단한 월 예산 상태, 수지, 최대 순지출 항목, 기한 지난 미정산 여부만 전송하도록 개선했다. 숫자가 들어간 답변, 예산 미설정 시 예산을 언급한 답변 등은 규칙 코칭으로 대체한다. 자연어의 모든 사실 오류를 판별할 수는 없다.
- 메모리 H2 가상 계정으로 PFS 전체 경로를 확인했다. 14B는 13.14초에 식비 절감 조언을 반환했다. 8B는 첫 요청에서 8.54초 후 규칙 코칭으로 대체되어 LOCAL_AI 기대 검증에 실패했다. 원인은 특정하지 못했다. 재시도에서는 5.10초에 한국어 조언을 반환했으며 FOOD 코드가 포함됐다. 두 모델 모두 성공 시 전후 거래 합계 32,100원을 확인했다. 기본은 14B 유지, 속도 우선 시 8B 선택 가능.
- 최종 소스 복사본에서 MySQL 테스트용 포트만 13307로 변경하고 전체 테스트를 재실행했다. 96개 성공, 실패·오류·제외 0개. work/ops/mysql-ad0d96/build/test-results/test에서 확인했다. 최종 JAR 해시 일치, 18081에서 새 UI 및 health 확인 후 종료했다.

## 2026-12-15 아이폰 파일 선택 대응
- index.html, style.css에서 기본 파일 입력의 accept 필터를 제거하고 연결된 큰 레이블과 파일 앱 안내를 추가했다. 미리보기와 서버 검증은 유지했다.
- Gradle test bootJar 성공(66 통과, 11 건너뜀). Windows Playwright WebKit 26.5와 Chrome 모바일 터치 환경에서 두 선택 경로, 가상 암호 XLSX 오류 후 재시도, H2 3건 저장 및 중복 제외 확인.
- work/Picker-Update.cmd 준비. 운영 8081에는 아직 적용 전이다. 아이폰 Safari 실기기 원인 및 해결 여부는 미확인이다.

## 2026-12-15 미리보기 파일 누락
- 운영 로그에서 file 파트 누락 3건 확인. 클라이언트에서 누락된 원인은 미확정.
- app.js, index.html에서 XLSX를 메모리로 읽고 크기를 확인한 뒤 Blob으로 전송. ApiErrors와 StatementTests에서 파트 누락 안내 및 회귀 테스트 추가.
- Gradle test bootJar 성공. WebKit 및 Chrome에서 가상 XLSX 암호 재시도, 미리보기, H2 저장, 중복 제외 통과. 운영 HTTPS 상태 정상. work/Upload-Update.cmd 준비, 운영 반영과 iPhone 실기기 재검증 대기.
