# 무료 고정 HTTPS 주소로 노트북 수신

2026-12-10 기준 **진행 중**. 사용자 요구에 따라 유료 도메인과 임시 주소 대신 Tailscale Personal + Funnel의 제공 주소(`기기이름.tailnet.ts.net`)를 사용한다. 계정 로그인·외부 연결·휴대폰 확인을 마치기 전 완료로 기록하지 않는다.

## 구조와 이유

### 현재 검증 결과 (2026-12-10)

사용자 로그인과 Funnel 활성화를 마쳤고 HTTPS 공개 주소를 통한 수신을 확인했다. health 200, 루트·거래 조회 404, 키 없는 요청 401, 가상 거래 2건 저장·반복 요청 중복 의심 표시·로컬 인증 재조회가 성공했다. 검증용 키는 폐기 후 401 확인. 실제 금융정보는 전송하지 않았다. 위 도입부의 미완료 조건 중 계정 로그인과 HTTPS 수신은 완료됐으며, 휴대폰 LTE/5G·재시작·자동 시작 검증은 남아 있다.

실제 단축어 URL은 `tailscale funnel status`의 HTTPS 주소에 `/api/ingest`를 붙인다. 현재 기기 키·본문은 유지하고 기존 LAN URL만 교체한다. 외부 루트 화면은 의도적으로 404이며 `/api/health`로 연결 상태를 확인한다.

휴대폰 → HTTPS `/api/ingest` → Tailscale Funnel → 노트북 127.0.0.1:8082 수신 게이트웨이 → PFS 127.0.0.1:8081 → MySQL.

개인용 플랜은 현재 기간 제한 없는 무료다. Funnel은 모든 플랜에 제공되지만 베타이고 대역폭 제한이 있다. 무제한 처리량·가용성을 보장하지 않는다. 휴대폰에는 Tailscale 앱이나 VPN 연결이 필요 없다. 기기 이름·tailnet 이름 변경이나 재등록은 주소를 바꿀 수 있다.

DuckDNS는 무료 주소를 IP에 연결하지만 NAT 통과·포트포워딩·HTTPS를 대신하지 않는다. 공유기 설정 권한 없는 환경에서도 접속하기 위해 Funnel을 선택했다. Cloudflare Quick Tunnel은 재시작 시 주소가 바뀌어 제외했고 소유 도메인 방식은 무료 주소 요구로 보류했다. 먼저 설치한 cloudflared는 현재 사용하지 않는다.

## 실행

1. `winget install --id Tailscale.Tailscale --exact`로 설치한다.
2. 사용자가 Tailscale 앱에서 본인 계정으로 로그인하고 노트북을 등록한다. 비밀번호·인증 코드를 채팅에 보내지 않는다. 유료 플랜을 대신 가입하지 않는다.
3. 기존 프로세스와 포트 중복을 확인한 뒤 각각의 터미널에서 실행한다. Funnel 설정은 관리자 터미널이 필요할 수 있다.

```powershell
# 터미널 1: 기존 MySQL 설정 필요
.\scripts\Start-PFS.ps1
# 터미널 2: Java 17 이상
.\scripts\Start-IngestGateway.ps1
# 터미널 3: 로그인 완료 후
.\scripts\Start-PFSTunnel.ps1
```

첫 Funnel 실행의 사용자 확인 화면에서 HTTPS/Funnel 활성화를 승인한다. 출력의 HTTPS hostname 뒤에 `/api/ingest`를 붙여 단축어 URL로 사용한다. JSON·기기 Bearer 키는 [API.md](API.md)를 따른다. 이미 다른 Tailscale Serve 라우트가 있으면 스크립트는 공개하거나 덮어쓰지 않고 중단한다. 재실행 전 기존 상태를 확인한다.

```powershell
& 'C:\Program Files\Tailscale\tailscale.exe' funnel status
# 공개 중단: 같은 포트의 다른 서비스가 없는지 먼저 확인
& 'C:\Program Files\Tailscale\tailscale.exe' funnel --https=443 off
```

`--bg` 설정은 재시작 후에도 유지되지만 PFS·게이트웨이는 별도 실행되어야 한다. Windows 로그아웃 중 Tailscale 유지는 unattended 설정이 필요하다. 자동 시작·장애 자동 복구는 아직 적용하지 않았다. 노트북 전원·절전·네트워크 단절 시 수신 불가이며 아이폰 영구 대기열·오프라인 복구는 별도 미구현이다.

## 노출 범위와 검증

`scripts/IngestGateway.java`는 loopback에만 바인딩하고 GET /api/health, POST /api/ingest만 전달한다. UI·회원가입·거래 조회/수정/삭제·쿼리 문자열 요청은 404. Bearer 누락 401, JSON 이외 415, 16 KiB 초과 본문 413, upstream 장애 502다. 실제 키 검증은 PFS가 담당한다. 세션 쿠키는 전달하지 않으며 응답 no-store, 키·본문·예외 상세 로그 없음.

`scripts/Test-IngestGateway.ps1`의 로컬 10개 검증은 통과했다. 정상 상태, 차단 경로·메서드·쿼리, 키 누락·오류, MIME·본문 제한을 확인했다. 유효한 키·실제 금융정보를 보내지 않았고 원장 행을 생성하지 않았다. 이 결과는 외부 정상 수신 검증이 아니다. 스레드·큐 제한만 있으며 완전한 요청 속도 제한·지연 요청 방어는 후속 작업이다.

완료 조건:

1. 계정 로그인, HTTPS/Funnel 활성화 및 hostname 확인.
2. 외부 HTTPS 차단 경로·잘못된 키 확인.
3. 가상 계정 정상·반복 수신과 DB 저장 확인 후 테스트 키 폐기.
4. Wi-Fi를 끈 휴대폰 LTE/5G에서 같은 주소로 전송 확인.
5. 프로세스 재시작 후 주소·데이터 유지 확인.
6. 자동 시작·장애 복구·절전 대응 검증.

실제 금융정보 전송은 명시적 승인 후 진행한다. 외부 연결과 실제 결제 트리거 검증을 구분한다.

## 공식 근거 (2026-12-10 확인)

- [요금](https://tailscale.com/pricing)
- [Funnel과 제한](https://tailscale.com/docs/features/tailscale-funnel)
- [CLI와 재시작](https://tailscale.com/docs/reference/tailscale-cli/funnel)
- [Windows unattended](https://tailscale.com/docs/how-to/run-unattended)
- [DuckDNS 역할](https://www.duckdns.org/about.jsp)
