# PFS API (회원 기능 추가 후)

이전 익명 API는 회귀 테스트 전용으로 보존합니다. 실행 중인 앱의 API는 아래 인증 규칙을 적용합니다.
브라우저에서는 / 화면의 회원가입·로그인을 사용하세요.

## 인증

- GET /api/auth/csrf: token, headerName 반환. 세션 쿠키와 함께 유지합니다.
- POST /api/auth/register: JSON {email,password,name}, CSRF 헤더 필요.
- POST /api/auth/login: form-urlencoded username,password 및 CSRF 헤더.
- GET /api/auth/me: 로그인 계정. 비밀번호 정보 미반환.
- POST /api/auth/logout: CSRF 헤더 필요. 세션 무효화.

## 거래

수동 보정은 MANUAL만 허용한다. STATEMENT는 확인 API에서만 생성한다. 거래 유형과 집계는 [개발 문서](DEVELOPMENT.md)를 참고한다.

- POST /api/transactions: 로그인 세션 + CSRF. amount, merchant 필수. kind/category/source/eventId/occurredAt/note 선택.
- category: FOOD, CAFE, TRANSPORT, SHOPPING, HOUSING, HEALTH, LEISURE, SALARY, OTHER.
- eventId: 영문·숫자·점·밑줄·콜론·하이픈 1~128자. 재전송 시 그대로 사용.
- occurredAt: ISO 8601 UTC/오프셋 시각. 기본 서버 수신 시각. 2000년 이전 및 하루 초과 미래 거부.
- GET /api/transactions: page=0, size=20 (최대100), month=YYYY-MM, category, unsettled=true 필터.
- GET /api/transactions/{id}: 소유 내역만 조회, 없는/타인 내역은 404.
- PUT /api/transactions/{id}: amount, merchant, kind, category, occurredAt, note, version. 최신 version 필요.
- DELETE /api/transactions/{id}: 표시상 삭제, 204.
- PATCH /api/transactions/{id}/settlement: {settled:true/false}.

신규/재전송 응답은 HTTP 200이며 status=RECEIVED, id, amount, merchant, source, receivedAt, duplicate, deleted와 capturedAt, timeBasis, duplicateSuspected, duplicateOfId를 포함합니다.
eventId 없는 유사 요청은 별도 거래로 저장하고 중복 의심으로 표시합니다. 자동 차단하지 않습니다.
동일 키의 내용 충돌이나 오래된 version 수정은 409입니다. 삭제된 거래의 재전송은 deleted=true로 기존 id를 반환합니다.

## 목표와 월별 코칭

- GET /api/summary?month=YYYY-MM
- PUT /api/budgets/{month}: {amount}
- GET/POST /api/goals, PUT/DELETE /api/goals/{id}
- GET/POST /api/recurring, DELETE /api/recurring/{id}, POST /api/recurring/apply?month=YYYY-MM
- GET/PUT /api/preferences: {settlementTime:"21:00"}
- GET /api/settlement/status
- GET /api/coaching: 계산 기반 요약, 외부 전송 없음.
- GET /api/coaching/ai/status, POST /api/coaching/ai: 서버 설정 및 consent:true 필요. 로컬 모델만 허용한다.

모든 쓰기는 세션 및 CSRF 검증을 거친다.
## 거래내역서와 주간 분석

- POST /api/statements/preview — 본문에 text/csv 원본 바이트를 보낸다. 파일명은 보내지 않는다. 응답은 id, rows, duplicates(중복 행 번호)다. 인증과 CSRF 헤더가 모두 필요하다.
- POST /api/statements/confirm — JSON으로 id, confirmed=true, rows를 보낸다. 행의 line, institution, reference, direction은 유지한다. time(한국 현지 ISO 일시), amount, merchant, kind, category는 수정할 수 있다. 선택하지 않은 행은 배열에서 뺀다. 결과는 added, duplicates 건수다.
- GET /api/weekly?date=2026-12-13&goalId=1 — 날짜가 속한 주를 조회한다. goalId를 생략하면 목표 예측 없이 통계만 반환한다. 타인 목표는 404다.
- POST /api/weekly/coach — date, goalId, consent=true로 요청한다. 거래 저장과 독립적으로 LOCAL_AI 또는 RULE_BASED 응답을 반환한다.
- 잘못된 형식·만료·참조값 충돌은 400, 지원하지 않는 요청 미디어 유형은 415다. 파일을 다시 선택하면 이전 미리보기가 무효화된다.
