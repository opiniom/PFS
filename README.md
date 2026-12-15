# PFS · 주간 거래내역서와 자산 목표

동명대학교 Java 웹 프로그래밍 프로젝트. 현재 자산과 기한을 정한 뒤, 매주 거래내역서를 확인하고 지난주 소비와 다음 주 계획을 비교하는 개인 가계부다.

**개발 브랜치** `feature/statement-based-ingestion` · **보존 브랜치** `archive/realtime-ingestion` (`ca30f6a`). 이 브랜치는 토스 XLSX와 가상 CSV의 미리보기·확인 저장을 지원한다. 토스 양식은 가상 파일로 검증했다. 안드로이드 알림, 아이폰 단축어, 기기 토큰과 실시간 수신 경로를 제외했다. 기존 거래 관리, 수동 보정, 회원별 접근 제어, 예산, 목표, 정산과 월별 코칭은 유지한다.

## 미니 PC에서 가상 데이터로 확인하기

Windows PowerShell에서 프로젝트 루트로 이동한다. Java 17 툴체인이 필요하다.

~~~powershell
.\gradlew.bat test bootJar
if($LASTEXITCODE){throw 'Build failed'}
.\scripts\Start-StatementDemo.ps1
~~~

1. http://127.0.0.1:18083 에서 가상 계정을 만든다. 이 데모는 메모리 H2를 사용한다. 종료하면 데이터가 사라진다.
2. **예산과 목표**에서 현재 자산, 목표 자산, 기한을 등록한다.
3. **거래내역서**에서 [가상 CSV](src/main/resources/static/example.csv)를 받아 선택하고 미리보기를 누른다. 실제 금융정보는 사용하지 않는다.
4. 행별 유형과 금액을 검토한다. 예를 들어 가상식당 거래를 11,000원에서 10,500원으로 바꾼 뒤 10건 모두 저장한다.
5. 2026-12-07~13 주간 수입 300,000원, 순지출 40,000원, 순자산 변화 추정 260,000원을 확인한다. 같은 파일을 다시 올리면 10건 모두 중복이다.
6. 코칭을 요청하면 Java가 분석한 상태만 로컬 Ollama에 전달한다. 모델이 꺼져 있거나 답변이 유효하지 않으면 규칙 코칭을 표시한다.

## 적용 범위

운영 DB는 V4 전환과 기존 데이터 검증을 마쳤다. 8081 및 HTTPS 전환 상태는 [운영 기록](PROGRESS.md)을 참고한다. 노트북 DB 이관은 미완료다.

- [개발 구조·CSV 규격·분석 공식](docs/DEVELOPMENT.md)
- [인증과 API](docs/TRANSACTION_API.md) · [검증 기록](docs/TEST_REPORT.md)
- [미니 PC 운영](docs/MINI_PC.md) · [MySQL](docs/MYSQL_LOCAL.md)
- [진행 기록](PROGRESS.md) · [협업 규칙](AGENTS.md)

기존 기획서와 발표 자료는 작성 당시의 기록이다. 변경 전 기능은 보존 브랜치에서 확인한다.
