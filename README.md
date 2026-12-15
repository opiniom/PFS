# PFS (Personal Financial Statement)

**동명대학교 인공지능응용학과** Java 웹 프로그래밍 기말 프로젝트로 개발 예정인 **AI 목표 코칭 기반 반응형 웹 가계부 서비스**입니다.  
가계부의 모든 기본 기능을 PC·모바일 반응형 웹으로 제공하며, **목표(금액·차·건물) 및 기간(10개월·1년·10년) 기반 AI 달성 가능성·월 저축액 플래너**와 **실시간 AI 과소비 잔소리**, **지정 시간 일일 정산 & 미정산 이월 시스템**을 핵심 차별점으로 제공합니다.

> 현재 회원별 가계부 웹앱과 모바일 수집 테스트 기반이 구현되어 있습니다. [실행·개발 안내](docs/DEVELOPMENT.md), [휴대폰 연결](docs/MOBILE.md), [API 안내](docs/TRANSACTION_API.md)를 참고하세요. 실제 카드 자동 수집과 운영 배포는 별도 검증이 필요합니다.

## 현재 구현 상태 (2026-12-15)

- 구현: 회원 인증, 사용자별 거래 CRUD, 월별 집계·예산, 저축 목표, 정산 처리, 반복 거래 수동 반영, 규칙 기반 코칭.
- 실행 환경: Java 17, Spring Boot 4.2, Spring Security/JPA, 정적 HTML·CSS·JavaScript, 로컬 MySQL 8.4 및 H2 테스트.
- [미니 PC 운영](docs/MINI_PC.md) · [작업 기록](PROGRESS.md) · 로컬 Ollama 소비 코칭과 규칙 기반 대체 응답 구현. 로그인 후 8081에서 새 버전 실행 확인.
- 진행 중: 모바일 수집 기반, PWA 및 배포 설정. 실제 결제 자동 수집·외부 배포·앱 종료 상태 푸시는 완료 범위가 아닙니다.
- 검증: 일반 테스트 80개와 격리 MySQL 테스트 16개 통과. [검증 기록](docs/TEST_REPORT.md)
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
