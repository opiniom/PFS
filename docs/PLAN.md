> 과거 기획안 보존본. 현재 범위와 개발 순서는 [README](../README.md) 및 [개발 문서](DEVELOPMENT.md)를 따른다.

# PFS (Personal Financial Statement) 프로젝트 기획서

> **대학교 Java 웹 프로그래밍 기말 프로젝트 기획안**  
> **소속**: 동명대학교 인공지능응용학과  
> **팀원**: 변의겸, 차승제 (2인 팀 프로젝트)  
> **저장소**: https://github.com/opiniom/PFS

---

## 1. 프로젝트 개요

### 1.1 프로젝트명
- **PFS (Personal Financial Statement)** — AI 목표 코칭 기반 반응형 웹 가계부 서비스

### 1.2 개발 배경 및 제작 이유 (Why)
- **기존 앱(토스 등)의 과다 지출 집계 문제**: 토스 등 기존 금융 앱은 단순 계좌 이체나 더치페이 정산 내역까지 월 지출로 포함되어 실제 소비 금액보다 과하게 찍히는 불편함이 있습니다.
- **목표 대비 지출 판단 기준 부재**: 언제까지 얼마를 모으고 싶은 구체적 목표(목돈, 차, 건물 등)가 있어도, **지금 이 돈을 사용해도 되는지** 스스로 판단하기 어렵다는 문제에서 본 서비스의 필요성을 느끼게 되었습니다.
- **기기 이원화 문제**: 모바일 전용 앱은 PC에서 전체 월간 소비를 분석하기 불편하고, 엑셀은 모바일에서 즉각 기록하기 어렵습니다.
- 본 프로젝트는 **Java(Spring Boot)** 백엔드와 **반응형 웹(Responsive Web)** UI로 가계부의 모든 기본 기능을 완벽히 제공하면서, **인공지능응용학과**의 강점을 살린 **지정 시간 일일 정산 시스템**과 **AI 목표 달성 시뮬레이터 및 과소비 잔소리 코치**를 결합한 **미래 지향형 스마트 가계부**를 구축하는 것을 목표로 합니다.

### 1.3 핵심 차별점 (AI 재무 코치 & 일일 정산 시스템)
1. **구체적 목표 & 기간 시뮬레이션**: 단순 저축액이 아닌 **목표 유형(목돈 금액, 내 차 구매, 내 집/건물 마련 등)**과 **목표 기간(10개월, 1년, 10년 등)**을 설정
2. **AI 달성 가능성 진단 & 월 저축 플랜**: 사용자의 수입·지출 데이터를 Java 엔진으로 정밀 계산하고, AI가 **달성 가능성(%)**, **매달 모아야 할 권장 저축액**, **카테고리별 절약 전략**을 맞춤형으로 제시
3. **AI 과소비 잔소리(경고 & 피드백)**: 목표 저축액이나 월 예산 대비 과소비가 감지되면, AI가 현재 목표와 연결해 현실적이고 유쾌한 **맞춤형 잔소리(코칭 피드백)**를 제공 (예: *"이번 달 배달비 12만 원 초과! 이 페이스면 1년 뒤 내 차 구매가 3개월 미뤄집니다!"*)
4. **맞춤 시간 일일 정산 & 미정산 이월 시스템 (핵심 목적: 지속성 & 편리성)**:
   - 매 결제마다 기록해야 하는 번거로움으로 가계부를 중도 포기하는 문제를 해결하기 위해, **사용자가 정해둔 시간**(예: 매일 밤 22시)에 하루 동안의 수입·지출을 한 번에 모아 용도(카테고리·메모)를 확인·정산
   - 해당 날에 정산을 하지 못해도 **다음 날 정산 시간에 미정산 내역을 자동으로 모아서 한꺼번에 정산**할 수 있는 이월(Rollover) 큐 제공

---

## 2. 핵심 기능 명세

### 2.1 기본 가계부 전체 기능 (Core Ledger)
| 영역 | 기능명 | 상세 설명 |
| :--- | :--- | :--- |
| **회원 관리** | 회원가입 / 로그인 / 로그아웃 | Spring Security 기반 세션 인증, BCrypt 비밀번호 암호화, 마이페이지 관리 |
| **수입·지출 관리** | 거래 내역 CRUD | 날짜, 유형(수입/지출), 금액, 카테고리, 결제수단(카드/현금/이체), 메모 등록·수정·삭제 |
| **고정 지출 관리** | 반복 지출 템플릿 | 월세, 통신비, 구독료 등 매월 고정 지출 등록 및 자동/원클릭 반영 |
| **캘린더 & 대시보드** | 월별 요약 및 일별 조회 | 월 총 수입·총 지출·순 저축액 요약 카드, 캘린더 일별 지출 현황, 최근 거래 목록 |
| **검색·필터** | 다중 조건 조회 | 기간(월별/직접 지정), 유형, 카테고리, 결제수단, 메모 키워드 검색 및 정렬 |
| **통계 시각화** | 소비 패턴 리포트 | Chart.js 기반 카테고리별 지출 비율(도넛 차트), 월별 수입·지출·저축 추이(막대/선 차트) |
| **예산 관리** | 월별·카테고리별 예산 | 목표 예산 설정, 실시간 소비율 프로그레스 바, 80% 주의 / 100% 초과 경고 |

### 2.2 차별화 기능 (AI 재무 코칭 & 일일 정산)
| 영역 | 기능명 | 상세 설명 |
| :--- | :--- | :--- |
| **일일 정산 시스템** | 지정 시간 정산 & 미정산 이월 | **지속성과 편리성**을 위한 핵심 습관화 기능. 사용자가 설정한 시간(예: 22:00)에 하루 동안 발생한 수입·지출의 용도를 한 번에 확인·분류하여 정산 완료 처리. 미정산 시 다음 날 정산 시간에 누적된 내역을 자동으로 모아서 일괄 정산 |
| **목표 시뮬레이터** | 목표·기간 설정 & AI 플랜 | 목표 유형(금액/차/건물 등), 목표 금액, 목표 기간(10개월·1년·10년 등) 입력 → Java 계산 엔진이 필요 월 저축액·달성률을 산출하고 AI가 달성 가능성 분석 및 맞춤형 절약 플랜 제시 |
| **과소비 잔소리** | 실시간 AI 과소비 피드백 | 지출 등록 또는 일일 정산 완료 시 예산 초과·목표 저축 페이스 이탈 감지 → AI가 사용자의 목표와 최근 소비 내역을 근거로 잔소리/코칭 메시지 생성 (말투 모드 선택: 부드러운 코치 / 팩폭 잔소리) |
| **AI 월간 리포트** | 소비 습관 요약 | 월말 기준 가장 많이 줄일 수 있는 카테고리 TOP 3와 다음 달 권장 행동 제안 |

*(확장/선택 기능)*: CSV/엑셀 내보내기, 다크 모드 지원

---

## 3. 기술 스택 및 아키텍처 전략

### 3.1 기술 스택
| 구분 | 기술 | 선정 이유 |
| :--- | :--- | :--- |
| **Language** | Java 17 (LTS) | Spring Boot 3.x 공식 지원 LTS 버전, 안정적인 객체지향 설계 |
| **Backend** | Spring Boot 3.x, Spring MVC, Spring Security | 내장 Tomcat 기반 빠른 개발, 표준 인증/인가(BCrypt) 구현 |
| **ORM** | Spring Data JPA | 자바 Entity 중심 데이터 모델링 및 반복 SQL 최소화 |
| **AI Integration** | LLM API (Gemini API 등) + Spring `RestClient` | **하이브리드 구조**: 정확한 수치 계산은 Java가 담당하고, 자연어 전략·잔소리 생성은 AI API가 담당하여 환각(계산 오류) 방지 |
| **Frontend** | Thymeleaf, HTML5, CSS3, JavaScript (ES6+) | Spring Boot 공식 템플릿 엔진, 단일 프로젝트로 빠른 개발 |
| **UI / Chart** | Bootstrap 5, Chart.js | PC·태블릿·모바일 반응형 그리드 및 직관적 데이터 시각화 |
| **Database** | **H2 (개발용) + MySQL 8.0 (시연/운영용)** | 개발 시 H2로 2인 협업 환경 충돌 방지, 시연 시 Profile 전환만으로 MySQL 영구 저장 |
| **Build / VCS** | Gradle, Git & GitHub | 의존성 관리 자동화 및 GitHub(`opiniom/PFS`) 협업 |

### 3.2 시스템 아키텍처 (Java 계산 + AI 코칭 하이브리드)

```mermaid
flowchart LR
    Client["Browser (PC / Tablet / Mobile)"]
    Security["Spring Security (Auth)"]
    Controller["Spring MVC Controller"]
    Service["Core Ledger & Goal Calc Service (Java)"]
    AIService["AI Coach Service (Prompt + RestClient)"]
    LLM["External LLM API (Gemini)"]
    Repo["Spring Data JPA"]
    DB[("H2 (Dev) / MySQL (Prod)")]
    View["Thymeleaf + Bootstrap 5 + Chart.js"]

    Client --> Security --> Controller
    Controller --> Service
    Service --> Repo --> DB
    Service --> AIService --> LLM
    Controller --> View --> Client
```

---

## 4. 데이터베이스 설계 (ERD)

```mermaid
erDiagram
    USERS ||--o{ TRANSACTIONS : records
    USERS ||--o{ BUDGETS : sets
    USERS ||--o{ CATEGORIES : owns
    USERS ||--o{ GOALS : plans
    USERS ||--o{ AI_FEEDBACKS : receives
    CATEGORIES ||--o{ TRANSACTIONS : classifies

    USERS {
        BIGINT id PK
        VARCHAR email UK
        VARCHAR password
        VARCHAR nickname
        INT monthly_income
        TIME settlement_time "사용자 지정 일일 정산 시각"
        DATETIME created_at
    }

    CATEGORIES {
        BIGINT id PK
        BIGINT user_id FK "NULL이면 공통 기본 카테고리"
        VARCHAR name
        VARCHAR type "INCOME or EXPENSE"
        VARCHAR color_code
    }

    TRANSACTIONS {
        BIGINT id PK
        BIGINT user_id FK
        BIGINT category_id FK
        VARCHAR type "INCOME or EXPENSE"
        INT amount
        DATE transaction_date
        VARCHAR payment_method "CARD, CASH, TRANSFER"
        BOOLEAN is_fixed
        BOOLEAN is_settled "일일 정산 완료 여부 (false면 다음 날 이월)"
        DATETIME settled_at
        VARCHAR memo
        DATETIME created_at
    }

    BUDGETS {
        BIGINT id PK
        BIGINT user_id FK
        INT year
        INT month
        INT target_amount
    }

    GOALS {
        BIGINT id PK
        BIGINT user_id FK
        VARCHAR goal_type "CASH, CAR, BUILDING, ETC"
        VARCHAR title
        BIGINT target_amount
        INT duration_months "10, 12, 120 등"
        INT required_monthly_saving
        DOUBLE feasibility_score
        TEXT ai_plan_summary
        DATETIME created_at
    }

    AI_FEEDBACKS {
        BIGINT id PK
        BIGINT user_id FK
        BIGINT goal_id FK
        VARCHAR feedback_type "OVERSPENDING_NAG, GOAL_PLAN, MONTHLY_REPORT"
        VARCHAR tone "COACH, STRICT_NAG"
        TEXT message
        DATETIME created_at
    }
```

---

## 5. 반응형 UI/UX 화면 설계

| 화면 | 주요 구성 요소 | 반응형 전략 (PC vs Mobile) |
| :--- | :--- | :--- |
| **메인 대시보드** | 월 수입/지출/저축 카드, 목표 달성 게이지, **일일 정산 알림 배너(미정산 누적 건수 표시)**, **AI 오늘의 잔소리**, 최근 거래 | PC: 좌측 사이드바 + 3열 요약 + 우측 AI 코치/정산 위젯 / Mobile: 하단 탭바 + 1열 카드 + 빠른 입력(+) FAB |
| **일일 정산 모달/페이지** | 사용자 지정 정산 시간에 오늘(및 이전 미정산 이월분)의 수입·지출 용도 확인 및 원클릭 일괄 정산 | PC: 중앙 정산 체크리스트 카드 / Mobile: 스와이프·원탭 용도 확인 카드 |
| **거래 내역 & 캘린더** | 월별 캘린더, 다중 필터(기간/카테고리/결제수단), 고정지출, 등록 모달 | PC: 좌측 캘린더 + 우측 테이블 / Mobile: 상단 미니 캘린더 + 하단 카드 리스트 |
| **AI 목표 시뮬레이터** | 목표 유형 선택(금액/차/건물), 기간 슬라이더(10개월~10년), 가능성 게이지, 월 저축액 & AI 전략 | PC: 좌측 입력 폼 + 우측 시뮬레이션 결과 / Mobile: 세로 스텝 카드형 |
| **통계 & AI 리포트** | 카테고리 도넛 차트, 월별 추이 막대 차트, AI 과소비 잔소리 히스토리 | PC: 2열 차트 그리드 / Mobile: 1열 세로 스택 |
| **예산 & 설정** | 월별 예산 설정, 커스텀 카테고리, **일일 정산 시각 설정**, AI 잔소리 강도(부드럽게/팩폭) 설정 | PC/Mobile 공통 반응형 폼 |

---

## 6. 2인 팀 역할 분담 (동명대학교 인공지능응용학과)

| 팀원 | 담당 영역 | 주요 산출물 |
| :--- | :--- | :--- |
| **변의겸** *(Backend Core, DB & AI Coach)* | • 프로젝트 초기 세팅, Git 저장소 관리, DB/JPA Entity 설계<br>• Spring Security 회원 인증 및 월별 예산 관리<br>• **일일 정산 스케줄/미정산 이월 로직 + 목표 달성 계산 엔진 + AI API(목표 플랜·과소비 잔소리) 연동**<br>• MySQL 전환 및 최종 시연 환경 구성 | `User`, `Budget`, `Goal`, `AiFeedback` 도메인<br>인증·예산·정산·AI 코치 Service/Controller |
| **차승제** *(Responsive UI, Ledger CRUD & Analytics)* | • Bootstrap 5 + Thymeleaf 반응형 공통 레이아웃 및 화면 설계<br>• **수입·지출 CRUD, 고정지출, 일일 정산 UI, 캘린더 및 검색·필터링 구현**<br>• Chart.js 소비 통계 대시보드 및 AI 시뮬레이터/잔소리 UI 연동<br>• 모바일·PC 크로스 브라우저 반응형 QA | `Transaction`, `Category` 도메인<br>전체 반응형 웹 템플릿 & 차트 시각화 |
| **공통** | • 요구사항 정의, ERD 검토, 프롬프트 튜닝(AI 잔소리 품질 개선)<br>• Git PR 코드 리뷰, 통합 테스트, 중간/기말 발표 자료 제작 | 기획서, 중간/기말 PPT, README |

---

## 7. 개발 일정 (WBS — 중간 발표 ~ 기말고사)

| 주차 | 단계 | 주요 작업 내용 | 산출물 |
| :--- | :--- | :--- | :--- |
| **1주차** | 기획 & 설계 | 요구사항 확정, ERD 및 반응형 화면 설계, **중간 발표 진행** | 기획서(`PLAN.md`), 중간 발표 PPT |
| **2주차** | 기반 구축 | Spring Boot 프로젝트 세팅, JPA Entity/Repository, 회원 인증, 반응형 공통 레이아웃 | 실행 가능한 기본 앱 & 로그인 |
| **3주차** | 가계부 핵심 | 수입·지출 CRUD, 고정지출, 캘린더 조회, 검색·필터링, 예산 관리 구현 | 기본 가계부 기능 완성 |
| **4주차** | AI 차별화 & 통계 | Chart.js 통계, **AI 목표 시뮬레이터(금액/차/건물·기간) 및 과소비 잔소리 기능** 연동 | 핵심 차별화 기능 포함 MVP 완성 |
| **5주차** | 테스트 & 시연 | AI 프롬프트 튜닝, PC/모바일 반응형 QA, MySQL 연동 검증, 기말 발표 시연 준비 | 최종 소스코드, 기말 발표 자료 |

---

## 8. 중간 발표 PPT 구성안 (총 8장 — 이유 · 목표 · 진행 계획 · 기대 효과 중심)

1. **표지**: PFS (Personal Financial Statement) — AI 목표 코칭 기반 반응형 웹 가계부 (동명대학교 인공지능응용학과 변의겸·차승제)
2. **01. 제작 이유 (Why)**: 기존 가계부는 왜 3일 만에 포기하게 될까? (지속성·동기·접근성 한계 ↔ PFS 해결 전략)
3. **02. 프로젝트 목표 (Goals)**: 지속성·편리성(일일 정산·이월) · 미래 지향 동기(AI 목표 시뮬레이터) · 소비 교정(AI 과소비 잔소리)의 3대 핵심 목표
4. **02. 목표 구현 범위 (기능 명세)**: 기본 가계부 풀스펙 7대 기능 + AI·일일 정산 4대 차별화 기능
5. **02. 핵심 목표 시나리오**: 22:00 일일 정산(미정산 이월) → 목표(차/건물/금액)·기간(10개월/1년/10년) AI 진단 → 과소비 실시간 잔소리
6. **02. 목표 UX (반응형 화면 설계)**: PC 한눈에 분석 vs Mobile 3초 정산 와이어프레임
7. **03. 진행 계획 (역할 분담 & 5주 WBS)**: 변의겸·차승제 분업 및 중간 발표~기말고사 주차별 마일스톤
8. **04. 기대 효과 & Q&A**: 지속성·소비 변화·전공 융합 3대 기대 효과 및 GitHub(`opiniom/PFS`) 안내
