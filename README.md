# PFS (Personal Financial Statement)

**동명대학교 인공지능응용학과** Java 웹 프로그래밍 기말 프로젝트인 **목표 코칭 기반 반응형 웹 가계부**입니다. 수입·지출·환불·이체를 구분하고 월별 예산, 저축 목표와 일일 정산을 통해 지속적인 재무 관리를 돕습니다. 현재는 로컬 MVP이며, 외부 AI·휴대폰 자동 수집·운영 배포까지 완료된 서비스는 아닙니다.

## 개발을 이어가기 전에

1. [AGENTS.md](AGENTS.md)의 작업 규칙과 [PROGRESS.md](PROGRESS.md)의 상태·다음 작업을 읽습니다.
2. 관련 코드와 `git status --short`, `git branch -vv`, `git log --oneline -10`을 확인합니다.
3. [구조와 결정 이유](docs/ARCHITECTURE.md), [현재 API 명세](docs/API.md), [변경 이력](CHANGELOG.md)을 참고합니다.

대화 기록 없이도 이 순서로 개발을 재개할 수 있도록 관리합니다. 초기 기획과 현재 구현이 다르면 실제 소스와 최신 테스트를 우선하고 문서를 수정합니다.

## 실행 방법

Java 17과 Git이 필요합니다. Gradle은 저장소의 Wrapper를 사용합니다.

```powershell
# 처음 받은 PC: 별도 MySQL 설정 없이 H2로 시작 (8081)
.\scripts\Start-PFS.ps1 -Database h2
# 브라우저: http://localhost:8081/ 에서 새 계정 생성

# 테스트와 실행 파일 생성
.\gradlew.bat test bootJar --no-daemon
```

macOS/Linux에서는 `sh ./gradlew bootRun --args='--server.port=8081'`로 H2 실행이 가능합니다. 이 경로는 해당 OS 실기기에서 별도 확인해야 합니다. 옵션 없는 직접 `bootRun`의 기본 포트는 8080입니다.

기존 MySQL 구성 PC에서는 `.\scripts\Start-PFS.ps1`을 사용합니다. 이 스크립트는 Git에 없는 `work/mysql-local.json` 설정을 요구합니다. 새 PC에는 개인 설정을 별도로 준비하거나 H2부터 사용하세요. [MySQL 안내](docs/MYSQL_LOCAL.md), [프로필 및 설정 구조](docs/ARCHITECTURE.md)를 참고하세요. `-Phone`은 LAN 수신 주소를 여는 옵션이며 인터넷 공개 기능이 아닙니다.

> 현재 회원별 가계부 웹앱과 모바일 수집 테스트 기반이 구현되어 있습니다. [실행·개발 안내](docs/DEVELOPMENT.md), [휴대폰 연결](docs/MOBILE.md), [API 안내](docs/TRANSACTION_API.md)를 참고하세요. 실제 카드 자동 수집과 운영 배포는 별도 검증이 필요합니다.

## 현재 구현 상태 (2026-12-10)

- [무료 고정 HTTPS 외부 수신](docs/REMOTE_ACCESS.md)은 연결 및 가상 요청 검증을 마쳤습니다. 휴대폰 LTE/5G 실기기·재시작·자동 시작 검증은 남아 있습니다. 수신 API만 연결하며 웹앱 전체를 공개하지 않습니다.

- 구현: 회원 인증, 사용자별 거래 CRUD, 월별 집계·예산, 저축 목표, 정산 처리, 반복 거래 수동 반영, 규칙 기반 코칭.
- 실행 환경: Java 17, Spring Boot 4.2, Spring Security/JPA, 정적 HTML·CSS·JavaScript, 로컬 MySQL 8.4 및 H2 테스트.
- 진행 중: 외부 AI 연동, 모바일 수집 기반, PWA 및 배포 설정. 실제 결제 자동 수집·외부 배포·앱 종료 상태 푸시는 완료 범위가 아닙니다.
- 검증: 자동 테스트 90개 중 89개 성공, 1개 조건부 제외, 실패·오류 0. [검증 기록](docs/TEST_REPORT.md)
- [학교 제출용 진행 보고서(PDF)](output/pdf/PFS_프로젝트_진행보고서_2026-12-10.pdf): 휴대폰 결제 자동 수집은 완료 범위에서 제외합니다. 커밋 현황은 보고서 작성 당시 기준입니다.
- 새 환경에서 빠르게 실행: `./gradlew bootRun` (H2) 또는 PowerShell에서 `.\scripts\Start-PFS.ps1 -Database h2`. 로컬 MySQL 시작 스크립트는 별도 개인 설정이 필요합니다.

아래 핵심 기능과 기술 스택은 초기 기획이며, 모두 구현되었다는 의미가 아닙니다. 현재 구현 범위는 위 내용과 개발 안내를 기준으로 확인하세요.

## 핵심 기능 (초기 기획)
### 기본 가계부 (Core Ledger)
- **회원 관리**: Spring Security 기반 회원가입, 로그인/로그아웃
- **수입·지출 & 고정지출 관리**: 거래 내역 CRUD, 반복 고정지출 관리, 다중 조건 검색·필터링
- **캘린더 & 대시보드**: 월별 총 수입·지출·저축 요약 및 일별 내역 조회
- **통계 시각화**: Chart.js 기반 카테고리별 지출 비율 및 월별 추이 그래프
- **예산 관리**: 월별 목표 예산 설정 및 초과 경고

### 핵심 차별점 (AI 재무 코치 & 일일 정산)
- **맞춤 시간 일일 정산 & 미정산 이월 (지속성·편리성)**: 사용자가 정한 시간에 하루의 수입·지출 용도를 한 번에 확인·정산하며, 놓친 날의 미정산 내역은 다음 날 정산 시간에 자동으로 모아 일괄 정산
- **AI 목표 시뮬레이터**: 목표(금액, 내 차, 건물 등)와 기간(10개월, 1년, 10년 등)을 입력하면 달성 가능성(%)과 매월 권장 저축액, 절약 전략을 AI가 산출·제안
- **AI 과소비 잔소리**: 예산 초과나 목표 저축 페이스 이탈 시, 설정한 목표와 연결해 현실적이고 유쾌한 잔소리/코칭 피드백 제공

## 기술 스택
- **Backend**: Java 17, Spring Boot 4.2, Spring MVC, Spring Security, Spring Data JPA
- **AI Integration**: LLM API (Gemini API 등) + Java 재무 계산 하이브리드 엔진
- **Frontend**: Thymeleaf, HTML5, CSS3, JavaScript (ES6+), Bootstrap 5, Chart.js
- **Database**: H2 (개발용) / MySQL 8.0 (시연·운영용)
- **Build & Tools**: Gradle, Git & GitHub (`https://github.com/opiniom/PFS`)

## 문서 및 산출물
- 프로젝트 기획서: [docs/PLAN.md](docs/PLAN.md)
- 중간 발표 자료(PPT): [docs/presentation/PFS_중간발표.pptx](docs/presentation/PFS_중간발표.pptx)

## 팀원 (동명대학교 인공지능응용학과)
- **변의겸**: Backend Core, DB/JPA 설계, Spring Security 인증, 일일 정산·이월 로직, AI 목표 시뮬레이터 & 과소비 잔소리 연동
- **차승제**: 반응형 UI/UX (Bootstrap 5 + Thymeleaf), 수입·지출/고정지출 CRUD, 캘린더, 일일 정산 UI, Chart.js 통계 시각화
