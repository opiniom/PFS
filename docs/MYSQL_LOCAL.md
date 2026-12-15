# 로컬 MySQL과 Workbench

2026-12-10부터 시작 스크립트의 기본 DB는 MySQL `pfs_local`이다. MySQL 8.4.9 Windows 서비스 `MySQL84`를 사용하며 Docker는 필요하지 않다. 무료 MySQL Workbench 26.10.0.1을 설치했다.

> 미니 PC의 노트북 DB 이관은 미완료다. 아래 과거 이관 기록은 미니 PC의 이관 증빙이 아니다. [운영 절차](MINI_PC.md)를 참고한다.

## 실행 / 동시 조회

> 아래 명령은 기존 운영용이다. 기능 브랜치에서 실행하면 운영 DB에 V4가 적용될 수 있다. 검증은 Start-StatementDemo.ps1로 한다.

```powershell
.\scripts\Start-PFS.ps1 -Port 8081
.\scripts\View-DB.ps1
```

조회는 별도 터미널에서 실행한다. 이제 서버를 종료할 필요가 없다. `View-DB.ps1`은 로컬 MySQL 설정 파일이 있으면 MySQL을 읽는다. 옛 H2를 보려면 `-Database h2`를 명시하고 H2를 쓰는 앱/도구는 종료한다.

IntelliJ 실행 버튼의 기존 local 프로필 설정은 자동으로 바뀌지 않는다. 기본적으로 위 시작 스크립트를 사용한다. MySQL 프로필 이름은 `mysql-local`이며 사용자/암호 환경 변수가 필요하다.

## Workbench 연결

시작 메뉴에서 MySQL Workbench를 열고 Database Connections의 +를 누른다.

- 연결 이름: PFS local (read only)
- 호스트: 127.0.0.1
- 포트: 3306
- 사용자: pfs_viewer_local
- 기본 스키마: pfs_local
- SSL: Required
- 비밀번호: 로컬 `work/mysql-local.json`의 `viewerPassword` 값

암호를 채팅에 올리지 않는다. `password`는 서버용 계정의 별도 암호이므로 Workbench에는 `viewerPassword`를 쓴다. 앱 계정과 조회 계정 모두 localhost로 제한했다. 조회 계정은 SELECT/SHOW VIEW만 허용하므로 데이터를 수정할 수 없다.

조회용 정보만 모은 로컬 파일은 `work/mysql-workbench-connection.txt`이다. Workbench 프로그램 실행까지 확인했고, 연결 화면의 인증 입력 및 실제 GUI 결과 표 확인은 사용자 단계로 남아 있다.

SQL 편집기에서 `scripts/MySQL-Queries.sql`을 열거나 다음을 실행한다.

```sql
SELECT id, amount, merchant, source, received_at
FROM pfs_local.ledger_entries ORDER BY id DESC;

SELECT id, amount, merchant, source, received_at
FROM pfs_local.legacy_h2_payments ORDER BY id DESC;
```

MySQL 저장 시각은 UTC이고 웹 화면에서는 한국 시간으로 표시한다. SQL에서 한국 시간으로 보려면 `DATE_ADD(received_at, INTERVAL 9 HOUR)`를 사용한다.

조회 전에 `SET time_zone = '+00:00';`를 실행해 세션 시간대를 통일한다. 제공한 SQL 파일과 조회 스크립트에는 이 설정이 포함되어 있다.

## 과거 검증 결과 (기기 인증 폐기 전)

- H2 원본 SHA-256은 이전 전후 동일: `F0B43C7F597FDA9D9CED913042EFD5DF0F52E2723727312E8D2489B08C52AC38`.
- 새 MySQL에 Flyway V1/V2 적용 성공. 백업에서 회원 1명·기기 1개·기존 결제 1건을 복사하고 건수를 검증했다.
- 가상 계정으로 등록/로그인/기기 키 발급/APPLE_PAY 수신을 실행했다. 같은 eventId 재전송 시 동일 id와 duplicate=true를 확인했고 테스트 키는 해제했다.
- PFS가 켜진 상태에서 별도 읽기 전용 MySQL 계정으로 조회 성공. 서버 재시작 후 같은 거래가 보존됨을 확인했다.
- SQL 세션 시간대와 PowerShell JSON 날짜 자동 변환을 구분해 재검증했다. 최종 API 응답과 DB UTC 시각이 마이크로초까지 일치했다.
- `Windows PowerShell`에서 `View-DB.ps1` 실행 성공. 현재 가계부의 가상 검증 거래는 3건이며 각각 별도 테스트 계정 소유다. 기존 사용자 가계부에 넣지 않았다.
- `Backup-MySQL.ps1`로 서버 실행 중 SQL 백업 성공. 백업은 `work/backups`에 있다.
- 변경 후 빌드와 실제 MySQL/API 검증을 수행했다. 전체 기존 JUnit 묶음을 이번 전환에서 다시 실행한 것은 아니다.

## 이전 및 보존

- 원본 `data/pfs.mv.db`는 변경하지 않았다. 종료 상태에서 배타적으로 읽어 `work/mysql-migration/h2-original-*.mv.db`에 백업했다.
- 회원 1명, 연결 기기 1개를 동일 ID/암호 해시/기기 키 해시로 복사했다. 기존 로그인과 키를 계속 사용할 수 있다.
- 기존 payments 1건은 `legacy_h2_payments`에 보관했다. 소유자가 없는 옛 거래를 새 사용자의 가계부에 임의로 배정하지 않았다.
- 이전 당시 ledger_entries는 0건이었다. 과거 아이폰 응답의 내역을 복구했다고 주장하지 않는다.
- `scripts/MigrateH2ToMySQL.java`는 비어 있는 대상에만 한 번 이전하며 실패하면 데이터 INSERT를 롤백한다. Flyway 테이블 생성 후 실행해야 한다. H2의 시간대 없는 timestamp는 실행 PC의 기본 시간대에서 UTC로 변환한다. 이 PC의 시간대는 Asia/Seoul이다.
- `work/browser/pfs`의 예전 UI 테스트 DB는 별도이며 이전하지 않았다.
- 연결 설정/암호/백업은 Git에서 제외한 work 디렉터리에 있다. 원격 push/merge 및 실제 금융정보 전송은 수행하지 않았다.

H2 원본에는 기존 상태가 그대로 남지만 MySQL 전환 후 추가한 내역은 H2에 역동기화되지 않는다. `-Database h2`로 실행하면 다른 DB이므로 주의한다.
