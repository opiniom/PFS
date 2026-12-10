package pfs.mobile;
import android.app.Notification;
import android.service.notification.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

public class PaymentListener extends NotificationListenerService {
    public void onNotificationPosted(StatusBarNotification notification){
        var prefs=getSharedPreferences("pfs",0);if(!prefs.getBoolean("enabled",false))return;
        var allowed=new HashSet<>(Arrays.asList(prefs.getString("packages","pfs.mobile").split(",")));
        if(!allowed.contains(notification.getPackageName()))return;
        var extras=notification.getNotification().extras;CharSequence text=extras.getCharSequence(Notification.EXTRA_TEXT);if(text==null)return;
        PaymentParser.parse(text.toString()).ifPresent(payment->{try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest((notification.getKey()+"|"+notification.getPostTime()+"|"+text).getBytes(StandardCharsets.UTF_8));StringBuilder key=new StringBuilder();for(byte b:digest)key.append(String.format("%02x",b));
            SendWorker.enqueue(this,key.toString(),payment.amount(),payment.merchant());
        }catch(Exception ignored){getSharedPreferences("pfs",0).edit().putString("status","알림 처리 실패").apply();}});
    }
}
