# PFS 개발·실행 안내

## 현재 실행 가능한 범위

기존 `Desktop/PFS`에서 회원가입·로그인, 사용자별 거래 입력/조회/수정/삭제,
카테고리, 정산, 월 예산·통계, 저축 목표, 고정 내역 반영, 기기 인증·중복 방지를 사용할 수 있습니다.
휴대폰·PC 화면은 같은 웹앱이며 PWA manifest, 홈 화면 아이콘, 오프라인 안내를 제공합니다.

```powershell
.\scripts\Start-PFS.ps1
# 같은 Wi-Fi 휴대폰 테스트
.\scripts\Start-PFS.ps1 -Phone
# 기본 포트는 8081
.\scripts\Start-PFS.ps1 -Phone -Port 8081
```

PC에서는 `http://localhost:8081/`, 휴대폰에서는 `http://PC의IPv4:8081/`로 접속합니다.
`/api/transactions`는 이제 로그인해야 접근할 수 있습니다. 처음에는 화면에서 새 계정을 만드세요.
HTTP LAN 접속은 가상 데이터 확인용입니다. 실제 사용은 HTTPS로 배포해야 합니다.
모바일 홈 화면 설치·서비스 워커의 동작은 HTTPS 환경에서 별도 확인해야 합니다.
앱은 API 응답이나 개인 거래를 오프라인 캐시에 저장하지 않습니다.

## 데이터와 이전 버전

- 시작 스크립트의 기본 프로필은 mysql-local, DB는 MySQL `pfs_local`입니다. [MySQL 조회·설정 안내](MYSQL_LOCAL.md)를 참고하세요.
- 기존 H2는 `-Database h2`로 선택할 수 있으며 DB 파일은 프로젝트 기준 `data/pfs.mv.db`입니다. 스크립트 없이 직접 앱을 실행하면 기본 local 프로필이므로 H2에 연결될 수 있습니다.
- 기존 익명 가상 결제의 `payments` 테이블은 H2에 보존하고, MySQL의 `legacy_h2_payments`에도 복사했습니다.
- 회원별 가계부는 새 `ledger_entries` 테이블을 사용합니다. 기존 기록이 새 회원에게 자동 배정되지 않습니다.
- 기존 결제 API 컨트롤러는 `legacy-test` 프로필에서만 동작합니다. 운영에서 이 프로필을 사용하지 마세요.
- `legacy-test` 설정은 테스트 소스에만 있으며 이전 37개 테스트의 회귀 검증용입니다.
- Flyway V1은 회원·기기·가계부·예산·목표·고정 내역, V2는 정산 시간 설정, V3는 수집 시각·중복 의심 메타데이터를 만듭니다.
- 운영 MySQL은 빈 DB에 마이그레이션합니다. local에서만 기존 익명 테이블에 baseline 0을 적용합니다.
- 아래 백업 스크립트는 옛 H2 전용입니다. H2를 사용하는 서버를 종료한 뒤 실행하세요. MySQL은 `Backup-MySQL.ps1`을 사용합니다.

```powershell
.\scripts\Backup-Local.ps1
```

백업은 `work/backups`에 저장됩니다. 실행 중인 DB 파일의 복사를 막기 위해 배타적으로 파일을 엽니다.
복원은 서버를 종료한 상태에서 현재 DB를 별도 보관한 뒤 백업 파일을 `data/pfs.mv.db`에 복사합니다.

## 계산 규칙

- KRW 원 단위 정수만 사용합니다. 소수 금액은 거부합니다.
- 월 경계와 정산 시각은 Asia/Seoul 기준입니다.
- 순지출 = 지출 - 환불, 수입 − 순지출 = 해당 월의 차액입니다. 계좌 총자산을 의미하지 않습니다.
- 이체는 수입·지출 합계에서 제외합니다. 환불은 수동 분류이며 원거래 자동 연결은 아직 없습니다.
- 목표의 월 필요 저축액은 `(목표액-현재금액)/남은 저축 월수`를 원 단위로 올림합니다.
- 저축 월수는 현재 월과 목표 월을 모두 포함합니다. 투자 수익이나 성공 확률은 추정하지 않습니다.
- 고정 내역은 선택 월의 지정일이 지났고 시작일 이후인 경우에만 반영합니다. 31일이 없는 달은 말일을 사용합니다.
- 고정 내역은 사용자가 ‘선택 월에 반영’을 눌러 실행합니다. 운영 스케줄러로 자동 실행하지 않습니다.
- 정산 시간은 기본 21:00이며 앱 안에서 변경할 수 있습니다. 화면이 열려 있을 때 1분마다 알림 여부를 확인합니다.
- 이전 날짜의 미정산 내역은 자동으로 미정산 목록에 남습니다. 앱이 닫힌 상태의 푸시는 구현하지 않았습니다.

## 인증과 수집

브라우저는 Spring Security 세션과 CSRF 토큰을 사용합니다. 비밀번호는 BCrypt로 저장합니다.
기기 키는 최초 발급 때만 표시하고 서버에는 SHA-256 해시만 보관합니다.
기기 키로는 POST /api/ingest만 가능하며 조회·수정·삭제 API는 사용할 수 없습니다.
사용자·기기·수집 경로·전송 ID를 묶어 중복을 판별합니다. 다른 사용자/기기의 같은 ID는 별개입니다.
eventId는 선택 값입니다. 생략 시 capturedAt(또는 호환 필드 paidAt)이 필요하며, 유사 거래를 삭제하지 않고 중복 의심으로 표시합니다. 최신 요청·응답 및 동시 처리 규칙은 [수신 API 명세](INGEST_API.md)를 참고하세요.
동일 ID로 내용이 다르면 409입니다. 수정·삭제 후 원래 요청을 재전송해도 새 거래를 만들지 않습니다.
삭제는 표시상 삭제이며 중복 판별 키는 보존됩니다.

## 외부 AI

기본값은 비활성화이고 기록 기반 코칭만 사용합니다. 실제 외부 API를 호출하지 않았습니다.
서버 환경변수 `PFS_AI_ENABLED=true`, `PFS_AI_KEY`, `PFS_AI_MODEL`이 설정되면 AI 설명 버튼이 나타납니다.
버튼을 눌러 데이터 전송에 동의해야 월별 집계만 OpenAI Responses API로 전송합니다.
계정 식별자·가맹점·개별 거래·메모·목표 이름은 보내지 않습니다. `store=false`를 설정합니다.
실제 요금·모델 사용 가능 여부는 사용자가 선택한 계정에서 확인해야 합니다.
연결부는 모의 응답으로 성공·미설정·동의 누락·실패를 테스트했습니다.
참고: https://developers.openai.com/api/reference/resources/responses/methods/create

## 테스트

```powershell
.\gradlew.bat test
.\gradlew.bat bootJar
```

`build/reports/tests/test/index.html`에서 결과를 확인합니다.
기본 테스트는 실제 사용자 DB와 분리된 메모리 DB·임시 파일 DB를 사용합니다.
MySQL 테스트는 PFS_MYSQL_TEST=true, PFS_MYSQL_PASSWORD 환경변수와 localhost:3307의 전용 테스트 DB가 있을 때만 실행됩니다.
MySQL 테스트에 운영 DB를 연결하지 마세요.

## 배포 준비와 남은 검증

`deploy/compose.yaml`은 MySQL 8.4 + 앱 + Caddy HTTPS 구성을 제공합니다.
`deploy/.env.example`을 참고해 실제 도메인과 별도의 무작위 DB 암호를 설정합니다.
공개된 포트는 Caddy의 80/443뿐이고 DB 포트는 외부에 노출하지 않습니다.

```powershell
docker compose --env-file deploy/.env -f deploy/compose.yaml up --build -d
```

원격 배포·DNS 변경은 수행하지 않았습니다. GitHub 기능 브랜치 게시와 실제 서비스 배포는 별개입니다.
실서비스 공개 전 이메일 확인·비밀번호 재설정·로그인 요청 제한·백업 자동화·운영 모니터링을 보완해야 합니다.
Android APK 빌드/설치, 실제 iPhone 거래 값 추출, 실기기 PWA 설치와 HTTPS 운영 연결은 별도 검증이 필요합니다.
