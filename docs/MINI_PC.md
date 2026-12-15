# Windows 미니 PC 운영

## 서버 전환

> 운영 MySQL에 V4를 적용했다. 8081 시작 시 work/ops/pfs.next.jar가 있으면 pfs.next.sha256과 대조하고 이전 JAR을 보관하며 교체한다. 전환 결과는 PROGRESS.md를 참고한다.

작업 폴더는 C:\Users\tqtq1\Desktop\PFS다. Windows 로그인 시 시작프로그램 PFS-MiniPC.vbs가 scripts\Server.ps1을 숨김 실행한다. MySQL은 시스템 시작 시 자동 시작한다. 스크립트는 DB를 최대 120초 기다린다. 사용자가 로그인하지 않은 상태에서는 Java와 Ollama 자동 시작을 보장하지 않는다. 서비스 장애 자동 재시작은 구성하지 않았다.

로그인 후 새 서버가 자동 시작된 것을 확인했다. 아래 명령은 수동 복구 시 사용한다. 8080은 H2이며 운영에는 필요하지 않다. 8081이 이미 사용 중이면 스크립트는 기존 프로세스를 건드리지 않는다.

~~~powershell
Set-Location C:\Users\tqtq1\Desktop\PFS
Set-ExecutionPolicy -Scope Process RemoteSigned
.\scripts\Server.ps1
Invoke-RestMethod http://127.0.0.1:8081/api/health
Invoke-RestMethod http://127.0.0.1:11434/api/version
.\work\ollama\ollama.exe list
~~~

상태 UP과 모델 목록을 확인한다. 문제 발생 시 work/ops의 pfs-8081.out, pfs-8081.err, ollama.err를 로컬에서 확인한다. 서비스 관리용 종료 명령은 아래와 같다. 이 스크립트가 기록한 PID, 시작 시각과 실행 파일이 일치할 때만 강제 종료하므로 진행 중인 저장 요청이 끝난 후 실행한다. MySQL과 Tailscale은 계속 실행된다. -SkipAI로 Java만 관리할 수 있다.

~~~powershell
.\scripts\Server.ps1 -Stop
~~~

개발용 기존 실행 명령은 .\scripts\Start-PFS.ps1 -Port 8081 이다. 운영 JAR과 동시에 같은 포트에 띄우지 않는다. 새 코드가 생기면 아래 순서로 JAR을 교체한다. 현재 배포 파일은 Git에서 제외한 work/ops/pfs.jar다.

~~~powershell
.\gradlew.bat test bootJar
if($LASTEXITCODE){throw 'Build failed'}
.\scripts\Server.ps1 -Stop -SkipAI
Copy-Item build\libs\pfs-0.0.1-SNAPSHOT.jar work\ops\pfs.jar -ErrorAction Stop
.\scripts\Server.ps1
~~~

## 로컬 코칭

Ollama Windows ZIP은 work/ollama에 설치했다. OLLAMA_HOST=127.0.0.1:11434, OLLAMA_NO_CLOUD=1, 모델 경로는 사용자 프로필의 .ollama\models다. API는 /api/chat, think=false, stream=false, 4096 컨텍스트, 최대 180 출력 토큰이다. 연결 제한은 2초, 읽기 제한은 90초다. 운영 스크립트에서 사용 가능한 모델은 qwen3:14b(기본)와 qwen3:8b다. 다른 태그와 클라우드 모델은 차단한다. 모델은 먼저 로컬에 받아야 한다.

~~~powershell
.\scripts\Test-Ollama.ps1
# 8B로 전환할 때만 실행
.\work\ollama\ollama.exe pull qwen3:8b
$env:PFS_AI_MODEL='qwen3:8b'
.\scripts\Server.ps1 -Stop -SkipAI
.\scripts\Server.ps1
~~~

환경변수는 현재 창에 적용된다. 다음 로그인에도 유지하려면 Windows 사용자 환경변수를 설정한다. PFS_AI_ENABLED=false로 버튼을 숨길 수 있다. 상태 API는 구성 여부를 표시한다. 모델이 없거나 실패하면 기존 규칙 코칭으로 응답한다. 거래 저장에는 모델을 호출하지 않는다.

## Tailscale HTTPS

관리자 PowerShell에서 프로젝트 폴더로 이동하고 RemoteSigned를 현재 프로세스에 적용한 뒤 .\scripts\Enable-Tailnet.ps1 을 실행한다. 서명된 work/ops/tailscale.msi로 설치하고 서비스 시작, 신규 로그인, PFS 프로세스 확인, HTTPS Serve 연결을 시도한다. 브라우저 로그인과 필요한 HTTPS 승인을 진행한다. 기존 Serve 설정이 있으면 덮어쓰지 않는다. 로그인된 기기는 Tailscale 메뉴에서 Run unattended도 확인한다.

[Serve 문서](https://tailscale.com/docs/reference/tailscale-cli/serve)에 따라 tailnet의 HTTPS 443에서 http://127.0.0.1:8081로만 프록시한다. Funnel, 공유기 포트 포워딩, Windows 전체 인바운드 허용을 사용하지 않는다. MySQL 3306/33060과 Ollama 11434를 노출하지 않는다. 관리자 콘솔에서 허용할 사용자·기기만 이 PC의 TCP 443에 접근하도록 기존 광범위 허용 규칙도 확인한다. 회원가입이 열려 있어 접근 범위 검토가 중요하다. 다른 네트워크의 허용 기기에서 Tailscale 로그인 후 serve status가 표시한 HTTPS 주소로 접속해 로그인과 가상 기록을 확인한다. 차단 기기에서도 거부 여부를 검증한다.

## 보존 및 복구

.\scripts\Backup-MySQL.ps1 은 TLS와 single-transaction으로 work/backups에 SQL 파일을 만든다. Git 제외만으로 백업이 암호화되지는 않는다. 접근 제한된 별도 매체에 사본을 보관하고 복구 연습은 분리한 새 DB에서 한다. scripts/Install-BackupTask.ps1은 로그인한 계정으로 매일 03시 실행하는 작업을 등록한다. CIM 접근 제한으로 아직 등록되지 않았다. 별도 매체 복제와 보존 기간 관리는 미구성이다. 전원 연결 시 절전은 사용 안 함이다. 재부팅 후 로그인, MySQL84와 Tailscale 상태, 위 로컬 상태 확인, 외부 기기 HTTPS 순서로 점검한다.
