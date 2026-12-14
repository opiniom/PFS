# 현재 API 요청·응답 명세

기준: 2026-12-10 / `src/main/java/pfs/app` 및 `SecurityConfig`. legacy-test 전용 API는 서비스 계약에서 제외한다. 예시는 모두 가상 값이며 ID와 시각은 설명용이다.

## 공통 규칙

- 아래 경로는 서버 루트 기준이다. 스크립트 기본 로컬 주소는 `http://localhost:8081`, 외부 실제 사용은 HTTPS가 필요하다.
- 별도 표시 없으면 로그인 세션 쿠키 필요. 변경 요청(POST/PUT/PATCH/DELETE)은 CSRF 헤더 필요. 로그인과 회원가입도 CSRF 대상이다.
- `GET /api/auth/csrf`로 받은 `headerName`에 `token`을 넣고 같은 세션 쿠키를 유지한다. 로그인·로그아웃 후 토큰을 다시 얻는다.
- `/api/ingest`만 세션을 사용하지 않고 `Authorization: Bearer <기기 전송 키>`가 필요하며 CSRF 예외다. 토큰을 URL·문서·로그에 넣지 않는다.
- JSON 요청은 Content-Type: application/json. 로그인만 application/x-www-form-urlencoded의 `username`, `password` 사용.
- 명시하지 않은 성공 상태는 200이다. 인증 실패는 401, CSRF/권한 문제는 403, 없는/타인/삭제된 거래는 404, 충돌은 409다.
- Controller 오류의 일반 본문은 `{"message":"설명"}`. Security 계층 오류는 이 형식을 보장하지 않으므로 HTTP 상태를 먼저 확인한다.
- 금액: JSON 숫자, KRW 정수, 최대 999999999999. 거래·목표액은 양수, 예산·현재 저축액은 0 허용.
- 날짜: 시각은 오프셋 또는 Z가 있는 ISO 8601, 날짜는 YYYY-MM-DD, 월은 YYYY-MM. 시각 응답은 UTC 기준이다.
- kind: EXPENSE / INCOME / TRANSFER / REFUND (생략 시 EXPENSE).
- category: FOOD / CAFE / TRANSPORT / SHOPPING / HOUSING / HEALTH / LEISURE / SALARY / OTHER (생략 시 OTHER).
- source: MANUAL / APPLE_PAY / IOS_NOTIFICATION / ANDROID_NOTIFICATION / RECURRING. 수신 API는 가운데 3개만 허용한다.

## 상태·회원·인증

| 메서드·경로 | 요청 | 성공 응답 | 접근 |
| --- | --- | --- | --- |
| GET /api/health | 없음 | `{"status":"UP"}` | 공개 |
| GET /api/auth/csrf | 없음 | `{headerName,token}` | 공개, 쿠키 유지 |
| POST /api/auth/register | `{email,password,name}` | 201 `{id,email,name}` | 공개+CSRF |
| POST /api/auth/login | 폼 `username=<이메일>&password=<비밀번호>` | `{"authenticated":true}` | 공개+CSRF |
| GET /api/auth/me | 없음 | `{id,email,name}` | 세션 |
| POST /api/auth/logout | 없음 | 204, 세션 무효화 | 세션+CSRF |

email은 공백 제거·소문자 변환, 최대 254자와 기본 형식 검증. name은 비어 있지 않은 최대 60자. password는 10자 이상·UTF-8 72바이트 이하. 중복 이메일은 409. 회원가입은 자동 로그인이 아니다. `/api/register`, `/api/me`, `/api/csrf`, `/login`, `/logout`을 이 앱의 현재 API로 사용하지 않는다.

## 공통 거래 응답 모델

**Receipt** (생성/수신):

```json
{"status":"RECEIVED","id":101,"amount":5000,"merchant":"TEST SHOP","source":"APPLE_PAY","receivedAt":"2026-12-10T05:24:16Z","duplicate":false,"deleted":false,"capturedAt":"2026-12-10T05:24:15Z","timeBasis":"CAPTURED_AT","duplicateSuspected":false,"duplicateOfId":null}
```

**View** (단건/수정/정산, 목록 items 요소):

```json
{"id":101,"amount":5000,"merchant":"TEST SHOP","kind":"EXPENSE","category":"OTHER","source":"APPLE_PAY","occurredAt":"2026-12-10T05:24:15Z","receivedAt":"2026-12-10T05:24:16Z","note":null,"settled":false,"version":1,"deleted":false,"capturedAt":"2026-12-10T05:24:15Z","timeBasis":"CAPTURED_AT","duplicateSuspected":false,"duplicateOfId":null}
```

version은 응답의 실제 값을 사용하고 초기 숫자를 가정하지 않는다. capturedAt/timeBasis/duplicateOfId는 null 가능. timeBasis는 수신 경로에서 OCCURRED_AT / CAPTURED_AT / RECEIVED_AT 중 하나를 설정한다. 수동·기존 기록은 null일 수 있다.

## 거래 CRUD

### POST /api/transactions

필수 amount, merchant(비어 있지 않음, 최대 200자). 선택 source(기본 MANUAL), eventId, kind, category, occurredAt, note(최대 500자). occurredAt 생략 시 서버 현재 시각, 지정 시 2000-01-01T00:00:00Z 이상·현재+24시간 이하.

```json
{"amount":5000,"merchant":"TEST SHOP","kind":"EXPENSE","category":"FOOD","source":"MANUAL","occurredAt":"2026-12-10T14:24:15+09:00","note":"가상 테스트"}
```

응답 Receipt, HTTP 200. eventId는 영문·숫자·`.`·`_`·`:`·`-`의 1~128자. 같은 사용자·수동 범위·source·eventId와 동일 원요청 내용은 기존 ID/duplicate=true, 다른 내용은 409. 생략하면 새 ID를 만든다.

### GET /api/transactions

| 쿼리 | 기본·제약 |
| --- | --- |
| page | 0, 0 이상 |
| size | 20, 1~100 |
| month | 생략 시 전체 기간, 지정 시 한국시간 기준 YYYY-MM |
| category | 생략 시 전체, 지정 시 허용 분류 |
| unsettled | false, true이면 미정산만 |

응답 `{items: View[], page, size, totalElements, totalPages}`. 정렬은 occurredAt 내림차순, 동률이면 id 내림차순. 삭제 거래 제외. 현재 메모리 필터/페이지 처리다.

### GET /api/transactions/{id}

응답 View. 없는/타인/삭제된 거래는 404.

### PUT /api/transactions/{id}

```json
{"amount":6000,"merchant":"TEST SHOP","kind":"EXPENSE","category":"FOOD","occurredAt":"2026-12-10T14:24:15+09:00","note":"수정 테스트","version":1}
```

amount, merchant, occurredAt을 전달하고 직전 조회 version을 사용한다. kind/category 생략은 기본값으로 바뀌며 note 생략은 null이다. 부분 수정(PATCH)이 아니다. version은 Java 기본형으로 누락 시 0이 될 수 있으므로 항상 명시한다. 오래된 버전·동시 수정은 409. 응답 View. source·수집 메타데이터는 수정 대상이 아니다.

### DELETE /api/transactions/{id}

본문 없음, 성공 204. 논리 삭제하며 재전송 키는 유지한다. 재삭제는 404. 복원 API 없음.

### PATCH /api/transactions/{id}/settlement

요청 `{"settled":true}` 또는 false, 응답 View. settled 누락 시 Java 기본값 false가 되므로 명시한다. version을 받지 않는다.

## 기기 거래 수신

날짜 파싱 실패 응답은 원문을 출력하지 않고 필드명(capturedAt/paidAt), 문자열 길이, 0부터 시작하는 실패 위치, 해당 문자의 유니코드 코드(U+XXXX 또는 입력 끝 END)를 message에 포함한다. 숨은 공백·다른 날짜 필드 오류를 구분하기 위한 진단이며 인증 키·가맹점·금액은 기록하지 않는다. 입력 허용 형식은 변경하지 않았다.

### POST /api/ingest

```json
{"amount":5000,"merchant":"TEST SHOP","source":"APPLE_PAY","capturedAt":"2026-12-10T14:24:15+09:00"}
```

| 필드 | 계약 |
| --- | --- |
| amount, merchant, source | 필수. source는 APPLE_PAY/IOS_NOTIFICATION/ANDROID_NOTIFICATION |
| capturedAt | eventId 없으면 capturedAt 또는 paidAt 필수. 기기 수집 시각이며 실제 결제 시각으로 단정하지 않음 |
| paidAt | capturedAt 호환 이름. 둘 다 지정하면 마이크로초 정규화 후 같은 시각이어야 함 |
| eventId | 선택, 기존 클라이언트는 이 값이 있으면 수집 시각 생략 가능 |
| kind, category, note | 거래 생성과 동일 |
| occurredAt | 선택, 실제 거래 시각을 알 때 사용. 생략하면 수집 시각, 그것도 없으면 서버 시각 |

수집 시각은 오프셋 필수 ISO 8601이며 마이크로초로 절삭한다. 허용 시각 범위는 거래 시각과 동일. 서버가 DB ID를 생성하므로 클라이언트 UUID 생성은 필요 없다.

신규·재전송 모두 200 Receipt. eventId 없으면 동일 본문을 반복해도 별도 새 거래다. 같은 사용자·출처·유형·금액·정규화 가맹점이 같고 수집 시각 ±120초 안에 기존 기록이 있으면 duplicateSuspected=true, duplicateOfId에 후보 ID를 반환한다. 의심 기록도 합계에 포함한다. 다른 사용자는 비교하지 않고 같은 사용자의 여러 기기는 함께 비교한다.

명시적 eventId가 있으면 사용자+기기+source+eventId 범위의 재전송 처리다. duplicate=true는 기존 행 반환이며 duplicateSuspected와 다른 의미다. 내용 충돌은 409, 삭제된 기존 행의 원요청 재전송은 deleted=true로 반환한다. 동일 사용자 수신은 DB 잠금으로 직렬화하며 잠금 실패·시간 초과는 503과 Retry-After: 1. ID 없는 재시도는 추가 행이 될 수 있다.

누락·잘못된·폐기된 기기 키는 401. 세션만으로 인증을 대체할 수 없다. 상세 한계와 사례는 [INGEST_API.md](INGEST_API.md). 그 문서의 세션 전용 403 예시는 모든 요청에서 보장되는 상태로 해석하지 않고, stateless 필터와 실제 테스트를 기준으로 한다.

## 기기 관리

| 메서드·경로 | 요청 | 응답 |
| --- | --- | --- |
| GET /api/devices | 없음 | `[{id,name,revoked}]` (id 내림차순) |
| POST /api/devices | `{"name":"TEST DEVICE"}` | `{id,name,token}`; 토큰은 최초 응답에만 표시 |
| DELETE /api/devices/{id} | 없음 | 204, revoked=true |

name은 비어 있지 않은 최대 60자. 본인 기기만 관리하며 다른 사용자/없는 ID는 404. 목록에는 폐기 기기도 포함한다.

## 통계와 예산

### GET /api/summary?month=YYYY-MM

month 생략은 한국시간 현재 월. 응답:

```json
{"month":"2026-12","income":10000,"expense":5000,"balance":5000,"budget":20000,"remainingBudget":15000,"categories":{"FOOD":5000},"unsettled":1,"overdue":0}
```

expense는 지출-환불, 이체는 제외. budget/remainingBudget은 설정 없으면 null. unsettled/overdue는 선택 월이 아닌 전체 미삭제 거래 기준이며 overdue는 오늘 이전 미정산 건수다. balance는 계좌 잔액이 아니다.

### PUT /api/budgets/{month}

요청 `{"amount":20000}`, 응답 `{"month":"2026-12","amount":20000}`. 0 허용, 사용자+월별 생성 또는 갱신. 별도 GET/DELETE API 없음(조회는 summary).

## 저축 목표

GET /api/goals → GoalView 배열(id 내림차순).

POST /api/goals 및 PUT /api/goals/{id} 요청:

```json
{"title":"TEST GOAL","targetAmount":100000,"savedAmount":10000,"targetDate":"2027-12-31"}
```

title 최대 100자, targetAmount 양수, savedAmount 0 이상, targetDate는 오늘부터 50년 후까지. PUT은 전체 필드 전달. 응답 GoalView:

`{id,title,targetAmount,savedAmount,targetDate,remaining,savingMonths,monthlyRequired,completed}`

remaining=max(목표-현재,0), savingMonths=이번 달부터 목표 월까지(최소 1), monthlyRequired=remaining/월수 올림, completed=remaining이 0. 계산은 조회 시점에 따라 바뀐다. DELETE /api/goals/{id} → 204, 실제 행 삭제. 타인/없는 목표는 404. 단건 GET은 없음.

## 반복 거래

GET /api/recurring → 활성 규칙의 RecurringView 배열.

POST /api/recurring 요청:

```json
{"merchant":"TEST SUBSCRIPTION","amount":1000,"kind":"EXPENSE","category":"OTHER","dayOfMonth":10,"startsOn":"2026-12-01"}
```

dayOfMonth=1~31, startsOn은 2000-01-01 이후 필수, 나머지 금액·가맹점·유형·분류 규칙은 거래와 동일. 응답 `{id,merchant,amount,kind,category,dayOfMonth,startsOn}`. DELETE /api/recurring/{id} → 204, active=false. 수정 API 없음.

POST /api/recurring/apply?month=YYYY-MM → `{"added":1}`. 생략 시 당월, 최근 12개월과 당월만 허용. 도래한 지정일만 적용하며 없는 날짜는 말일, startsOn 이전은 제외. 원장 시각은 해당 일 한국시간 정오, source=RECURRING. 같은 규칙·월은 고정 eventId로 중복 생성 방지. 서버 스케줄러 자동 실행이 아니다.

## 정산 설정과 상태

- GET /api/preferences → `{"settlementTime":"21:00"}`.
- PUT /api/preferences: 같은 형태 요청·응답. HH:mm, 00:00~23:59.
- GET /api/settlement/status → `{settlementTime,timezone:"Asia/Seoul",overdue,today,due}`.
- due는 과거 미정산이 있거나 오늘 미정산이 있고 설정 시간이 지난 경우 true. 앱 종료 상태 알림 전송 API가 아니다. 거래별 실제 변경은 settlement PATCH 사용.

## 코칭

- GET /api/coaching?month=YYYY-MM → `{mode:"RULE_BASED",messages:[문자열],explanation:문자열}`. 생략 시 당월. 계산 기반이며 외부 전송 없음.
- GET /api/coaching/ai/status → `{"available":false}`. true도 실제 외부 호출 성공을 보장하지 않는다.
- POST /api/coaching/ai 요청 `{"consent":true,"month":"2026-12"}` → `{mode:"EXTERNAL_AI",text:문자열}`.
- consent 누락/false는 400, 서버 설정 미완료는 503, 외부 응답 실패는 502. 필요한 설정은 PFS_AI_ENABLED/PFS_AI_KEY/PFS_AI_MODEL이다.
- 동의 후 Summary 집계를 OpenAI Responses API에 store=false로 보낸다. 개별 거래·가맹점·메모·계정 식별자는 보내지 않는다. 실제 호출은 미검증이며 자동 테스트는 모의 응답이다.

## 명세 검증과 변경 규칙

### 외부 수신 게이트웨이 (연결 준비 단계)

`scripts/IngestGateway.java`는 GET /api/health와 POST /api/ingest만 전달한다. 다른 경로·쿼리 문자열은 404, Bearer 누락 401, JSON 아닌 Content-Type은 415, 16 KiB 초과 본문은 413, upstream 장애는 502다. 정상 거래 계약은 위 명세와 같다. 세션 기반 API는 이 외부 주소에서 사용할 수 없다. hostname은 Tailscale 계정 연결 후 확정한다. [외부 연결 안내](REMOTE_ACCESS.md) 참고.

권위 근거는 Account/Ledger/Planning/Settlement/AiController, SecurityConfig, Checks, IngestionRequest/Service와 관련 테스트다. 경로·필드·기본값·상태 코드를 변경하면 이 문서, 상세 수신 명세, 테스트와 CHANGELOG를 함께 갱신한다. 로컬 UI에서 성공한 것과 공개 HTTPS·실제 모바일에서 성공한 것을 별도로 기록한다.
