package pfs.mobile;
import android.app.*;
import android.os.*;
import android.provider.Settings;
import android.content.Intent;
import android.widget.*;
import android.text.InputType;
import java.util.UUID;

public class MainActivity extends Activity {
    private TextView status;
    public void onCreate(Bundle state){super.onCreate(state);var prefs=getSharedPreferences("pfs",0);var scroll=new ScrollView(this);var layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(36,44,36,36);scroll.addView(layout);setContentView(scroll);
        var title=new TextView(this);title.setText("PFS 휴대폰 수집 테스트");title.setTextSize(24);layout.addView(title);
        var help=new TextView(this);help.setText("현재는 PFS TEST|5000|TEST SHOP 형식의 가상 알림만 지원합니다. 실제 카드 알림은 아직 지원하지 않습니다.");layout.addView(help);
        var url=field(layout,"서버 주소 (https://.../api/ingest)",prefs.getString("url",""));
        var token=field(layout,"새 전송 키 (변경할 때만 입력)","");token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        var packages=field(layout,"허용 앱 패키지 (쉼표 구분)",prefs.getString("packages","pfs.mobile"));
        var enabled=new Switch(this);enabled.setText("허용한 앱의 가상 알림 수집");enabled.setChecked(prefs.getBoolean("enabled",false));layout.addView(enabled);
        action(layout,"설정 저장",()->{try{if(!SendWorker.validUrl(url.getText().toString().trim()))throw new IllegalArgumentException();if(!token.getText().toString().trim().isEmpty())TokenVault.save(this,token.getText().toString().trim());prefs.edit().putString("url",url.getText().toString().trim()).putString("packages",packages.getText().toString().replace(" ","")).putBoolean("enabled",enabled.isChecked()).apply();token.setText("");Toast.makeText(this,"저장했습니다.",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"주소와 전송 키를 확인해주세요.",Toast.LENGTH_LONG).show();}});
        action(layout,"알림 접근 허용 화면 열기",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        action(layout,"가상 결제 직접 전송",()->{SendWorker.enqueue(this,UUID.randomUUID().toString(),5000,"TEST SHOP");Toast.makeText(this,"가상 데이터를 전송 대기열에 넣었습니다.",Toast.LENGTH_SHORT).show();});
        action(layout,"가상 알림 만들기",()->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);return;}var manager=getSystemService(NotificationManager.class);manager.createNotificationChannel(new NotificationChannel("pfs-test","PFS 가상 결제",NotificationManager.IMPORTANCE_DEFAULT));manager.notify((int)(System.currentTimeMillis()%Integer.MAX_VALUE),new Notification.Builder(this,"pfs-test").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("PFS 가상 결제").setContentText("PFS TEST|5000|TEST SHOP").build());});
        status=new TextView(this);layout.addView(status);action(layout,"전송 상태 확인",()->status.setText(prefs.getString("status","아직 전송 기록이 없습니다.")));
    }
    private EditText field(LinearLayout layout,String hint,String value){var label=new TextView(this);label.setText(hint);layout.addView(label);var input=new EditText(this);input.setSingleLine();input.setText(value);layout.addView(input);return input;}
    private void action(LinearLayout layout,String title,Runnable action){var b=new Button(this);b.setText(title);b.setOnClickListener(v->action.run());layout.addView(b);}
}
