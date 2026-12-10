# 휴대폰 결제 수집 검증 안내

## 공통 준비

1. PFS 웹 화면에서 회원가입·로그인합니다.
2. ‘휴대폰 연결’에서 기기 이름을 입력하고 전송 키를 발급합니다.
3. 테스트 시 PC와 휴대폰을 같은 Wi-Fi에 연결합니다. 실제 사용은 HTTPS 서버를 이용합니다.
4. 입력은 가상 데이터만 사용합니다.

## iPhone 단축어

토스 앱 알림을 연결하는 iOS 27.2.1 준비 절차는 [아이폰 토스 연결 안내](IPHONE_TOSS.md)를 따릅니다. 토스 알림 경로는 `IOS_NOTIFICATION`이며 아래 `APPLE_PAY` 예시와 구분합니다. 실제 토스 알림 입력은 아직 실기기 검증 전입니다.

- URL: `http://PC_IP:8080/api/ingest` (실제 배포에서는 HTTPS)
- URL 콘텐츠 가져오기, 메서드 POST
- 헤더: `Authorization: Bearer 발급받은키`, `Content-Type: application/json`
- JSON 본문:

```json
{"amount":5000,"merchant":"TEST SHOP","source":"APPLE_PAY","eventId":"iphone-synthetic-001"}
```

첫 요청은 duplicate=false, 동일 요청 재전송은 같은 id와 duplicate=true를 반환합니다.
내용을 바꾸고 같은 ID를 쓰면 409, 키를 해제하면 401입니다.
실제 자동화 연결 전 ‘단축어 입력’을 확인하여 금액·가맹점·거래 시각이 실제로 제공되는지 검사해야 합니다.
제공되지 않는 값을 임의로 채워 실제 거래로 기록하면 안 됩니다. 이 단계는 사용자 휴대폰에서 미검증입니다.
Apple 공식 거래 트리거 설명: https://support.apple.com/guide/shortcuts/apd65c67538a/ios

## Android 소스

`mobile/android`를 Android Studio에서 별도 프로젝트로 엽니다. Java 17, Android SDK 35가 필요합니다.
서버 Gradle과 분리된 Android용 Gradle wrapper를 제공합니다.

```powershell
cd mobile\android
.\gradlew.bat assembleDebug
```

현재 제공한 앱은 **가상 알림 수집 실험용**입니다. 실제 카드사 알림 파서는 구현하지 않았습니다.
실기기에서 확인할 항목:

1. 서버의 /api/ingest 주소와 기기 키를 저장합니다.
2. 알림 접근 설정에서 PFS를 허용합니다.
3. 수집 스위치를 켜고 기본 허용 패키지 pfs.mobile을 유지합니다.
4. ‘가상 알림 만들기’를 누릅니다. Android 13 이상에서는 알림 표시 허용이 필요합니다.
5. `PFS TEST|5000|TEST SHOP`만 읽어 서버에 전송합니다. 다른 형식은 무시합니다.
6. 웹에서 저장 내역을 확인합니다. 앱의 전송 상태 버튼으로 HTTP 결과를 확인합니다.

기기 키는 Android Keystore로 암호화해 저장합니다. 네트워크 실패는 WorkManager가 같은 이벤트 ID로 최대 8회 재시도합니다.
해제된 키(401/403), 입력 오류(400), 충돌(409)은 자동 재시도하지 않습니다.
디버그 빌드만 사설 IPv4 HTTP 주소를 허용하며 릴리스는 HTTPS만 허용합니다.
원문 알림을 서버로 보내지 않습니다. 허용 패키지 목록 이외의 알림은 처리하지 않습니다.

Android SDK/실기기가 이 개발 환경에 없어 APK 빌드 및 실제 알림 권한·백그라운드 실행은 검증하지 못했습니다.
순수 Java 파서는 서버 테스트에 포함해 가상 형식의 수신과 비지원 알림 거부를 확인합니다.
실제 카드사를 지원하려면 개인정보를 제거한 알림 예시, 승인/취소 규칙, 안정적인 거래 ID, 기기별 테스트가 필요합니다.
Android 공식 API: https://developer.android.com/reference/android/service/notification/NotificationListenerService
