package pfs.mobile;

import android.app.*;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {

    private static final String[][] PRESET_APPS = {
            {"삼성페이 / 삼성월렛", PaymentParser.PKG_SAMSUNG_PAY},
            {"토스", PaymentParser.PKG_TOSS},
            {"카카오페이", PaymentParser.PKG_KAKAO_PAY},
            {"카카오페이 알림톡 (카카오톡)", PaymentParser.PKG_KAKAO_TALK},
            {"네이버페이", PaymentParser.PKG_NAVER_PAY},
            {"PFS 테스트 알림", PaymentParser.PKG_TEST}
    };

    private TextView permissionBadge;
    private TextView statusView;
    private TextView logView;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("pfs", 0);

        var scroll = new ScrollView(this);
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 48, 40, 48);
        scroll.addView(layout);
        setContentView(scroll);

        var title = new TextView(this);
        title.setText("PFS 결제 알림 자동 수집");
        title.setTextSize(22);
        layout.addView(title);

        var help = new TextView(this);
        help.setText("삼성페이·토스·카카오페이·네이버페이 결제/취소 알림을 감지해 PFS 서버로 자동 전송합니다.");
        help.setPadding(0, 8, 0, 16);
        layout.addView(help);

        permissionBadge = new TextView(this);
        permissionBadge.setPadding(0, 0, 0, 16);
        layout.addView(permissionBadge);

        var url = field(layout, "서버 주소 (예: http://PC_IP:8080/api/ingest)", prefs.getString("url", ""));
        var token = field(layout, "기기 전송 키 (변경할 때만 입력)", "");
        token.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        var presetLabel = new TextView(this);
        presetLabel.setText("수집할 결제 앱 선택");
        presetLabel.setPadding(0, 16, 0, 8);
        layout.addView(presetLabel);

        Set<String> savedPackages = parseCsv(prefs.getString("packages", PaymentListener.DEFAULT_PACKAGES_CSV));
        Map<String, CheckBox> checkBoxes = new LinkedHashMap<>();
        Set<String> presetSet = new HashSet<>();
        for (String[] preset : PRESET_APPS) {
            var cb = new CheckBox(this);
            cb.setText(preset[0] + " (" + preset[1] + ")");
            cb.setChecked(savedPackages.contains(preset[1]));
            layout.addView(cb);
            checkBoxes.put(preset[1], cb);
            presetSet.add(preset[1]);
        }

        List<String> extraSaved = new ArrayList<>();
        for (String pkg : savedPackages) {
            if (!presetSet.contains(pkg)) {
                extraSaved.add(pkg);
            }
        }
        var extraPackages = field(layout, "추가 허용 패키지 (선택, 쉼표 구분)", String.join(",", extraSaved));

        var enabled = new Switch(this);
        enabled.setText("결제 알림 자동 수집 켜기");
        enabled.setChecked(prefs.getBoolean("enabled", false));
        enabled.setPadding(0, 16, 0, 16);
        layout.addView(enabled);

        action(layout, "설정 저장", () -> {
            try {
                String trimmedUrl = url.getText().toString().trim();
                if (!SendWorker.validUrl(trimmedUrl)) {
                    throw new IllegalArgumentException("Invalid URL");
                }
                String trimmedToken = token.getText().toString().trim();
                if (!trimmedToken.isEmpty()) {
                    TokenVault.save(this, trimmedToken);
                }
                List<String> selected = new ArrayList<>();
                for (var entry : checkBoxes.entrySet()) {
                    if (entry.getValue().isChecked()) {
                        selected.add(entry.getKey());
                    }
                }
                for (String extra : extraPackages.getText().toString().split(",")) {
                    String t = extra.trim();
                    if (!t.isEmpty() && !selected.contains(t)) {
                        selected.add(t);
                    }
                }
                prefs.edit()
                        .putString("url", trimmedUrl)
                        .putString("packages", String.join(",", selected))
                        .putBoolean("enabled", enabled.isChecked())
                        .apply();
                token.setText("");
                Toast.makeText(this, "설정을 저장했습니다.", Toast.LENGTH_SHORT).show();
                refreshStatus();
            } catch (Exception e) {
                Toast.makeText(this, "서버 주소(/api/ingest)와 전송 키를 확인해 주세요.", Toast.LENGTH_LONG).show();
            }
        });

        action(layout, "알림 접근 허용 화면 열기",
                () -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        action(layout, "가상 결제 알림 만들기 (전체 파이프라인 테스트)", () -> {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
                return;
            }
            var manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(
                    "pfs-test", "PFS 가상 결제", NotificationManager.IMPORTANCE_DEFAULT));
            manager.notify((int) (System.currentTimeMillis() % Integer.MAX_VALUE),
                    new Notification.Builder(this, "pfs-test")
                            .setSmallIcon(android.R.drawable.ic_dialog_info)
                            .setContentTitle("PFS 가상 결제")
                            .setContentText("PFS TEST|5000|TEST SHOP")
                            .build());
            Toast.makeText(this, "가상 알림을 띄웠습니다. 잠시 후 로그를 새로고침해 보세요.", Toast.LENGTH_SHORT).show();
        });

        action(layout, "가상 결제 직접 전송 (알림 없이 서버 연결 확인)", () -> {
            SendWorker.enqueue(this, UUID.randomUUID().toString(), 5000, "TEST SHOP");
            Toast.makeText(this, "가상 결제를 전송 대기열에 넣었습니다.", Toast.LENGTH_SHORT).show();
        });

        action(layout, "상태 · 최근 로그 새로고침", this::refreshStatus);
        action(layout, "로그 지우기", () -> {
            prefs.edit().remove("logs").apply();
            refreshStatus();
        });

        statusView = new TextView(this);
        statusView.setPadding(0, 16, 0, 8);
        layout.addView(statusView);

        logView = new TextView(this);
        logView.setTextSize(12);
        logView.setPadding(0, 8, 0, 24);
        layout.addView(logView);

        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        boolean granted = isNotificationAccessGranted();
        permissionBadge.setText(granted
                ? "알림 접근 권한: 허용됨 (수집 가능)"
                : "알림 접근 권한: 필요함 — 아래 버튼에서 PFS를 허용해 주세요.");
        statusView.setText(prefs.getString("status", "아직 전송 기록이 없습니다."));
        String logs = prefs.getString("logs", "");
        logView.setText(logs.isEmpty() ? "최근 알림 로그가 없습니다." : "최근 알림 / 전송 로그:\n" + logs);
    }

    private boolean isNotificationAccessGranted() {
        String enabledListeners = Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
        return enabledListeners != null && enabledListeners.contains(getPackageName());
    }

    private static Set<String> parseCsv(String csv) {
        Set<String> set = new LinkedHashSet<>();
        if (csv == null) return set;
        for (String part : csv.split(",")) {
            String t = part.trim();
            if (!t.isEmpty()) set.add(t);
        }
        return set;
    }

    private EditText field(LinearLayout layout, String hint, String value) {
        var label = new TextView(this);
        label.setText(hint);
        label.setPadding(0, 12, 0, 4);
        layout.addView(label);
        var input = new EditText(this);
        input.setSingleLine();
        input.setText(value);
        layout.addView(input);
        return input;
    }

    private void action(LinearLayout layout, String title, Runnable action) {
        var b = new Button(this);
        b.setText(title);
        b.setOnClickListener(v -> action.run());
        layout.addView(b);
    }
}
