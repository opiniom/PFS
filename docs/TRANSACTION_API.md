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

- POST /api/transactions: 로그인 세션 + CSRF. amount, merchant 필수. kind/category/source/eventId/occurredAt/note 선택.
- POST /api/ingest: Authorization: Bearer 기기키. amount, merchant, source 및 capturedAt(또는 paidAt) 필수. eventId는 선택이며 기존 eventId 클라이언트만 시각 생략 가능. 세션으로 대체 불가. [최종 수신 API 명세](INGEST_API.md) 참고.
- source: 기기에서는 APPLE_PAY / IOS_NOTIFICATION / ANDROID_NOTIFICATION. 수동 입력은 MANUAL.
- kind: EXPENSE, INCOME, TRANSFER, REFUND. 기본 EXPENSE.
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

## 계획·기기

- GET /api/summary?month=YYYY-MM
- PUT /api/budgets/{month}: {amount}
- GET/POST /api/goals, PUT/DELETE /api/goals/{id}
- GET/POST /api/recurring, DELETE /api/recurring/{id}, POST /api/recurring/apply?month=YYYY-MM
- GET/PUT /api/preferences: {settlementTime:"21:00"}
- GET /api/settlement/status
- GET /api/coaching: 계산 기반 요약, 외부 전송 없음.
- GET /api/coaching/ai/status, POST /api/coaching/ai: 서버 설정 및 consent:true 필요. 기본 비활성.
- GET/POST /api/devices: 신규 등록은 {name}. 최초 발급 시에만 token 표시.
- DELETE /api/devices/{id}: 키 사용 중지.

모든 변경 요청은 브라우저 세션에서는 CSRF 토큰이 필요합니다. 예외는 기기 키 전용 /api/ingest뿐입니다.
상세 실행·계산·미검증 범위는 DEVELOPMENT.md와 MOBILE.md를 참고하세요.
