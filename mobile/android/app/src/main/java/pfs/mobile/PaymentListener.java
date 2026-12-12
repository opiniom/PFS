package pfs.mobile;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

public class PaymentListener extends NotificationListenerService {

    static final String DEFAULT_PACKAGES_CSV = String.join(",", PaymentParser.DEFAULT_PACKAGES);

    @Override
    public void onNotificationPosted(StatusBarNotification notification) {
        if (notification == null || notification.getNotification() == null) {
            return;
        }
        // Skip Android group summary notifications to avoid duplicate processing
        if ((notification.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }

        var prefs = getSharedPreferences("pfs", 0);
        if (!prefs.getBoolean("enabled", false)) {
            return;
        }

        String pkg = notification.getPackageName();
        Set<String> allowed = parsePackages(prefs.getString("packages", DEFAULT_PACKAGES_CSV));
        if (!allowed.contains(pkg)) {
            return;
        }

        Bundle extras = notification.getNotification().extras;
        if (extras == null) {
            return;
        }
        String title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE));
        String text = charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT));
        String bigText = charSeqToString(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (title.isEmpty() && text.isEmpty() && bigText.isEmpty()) {
            return;
        }

        var parsed = PaymentParser.parseNotification(pkg, title, text, bigText);
        if (parsed.isEmpty()) {
            // Log locally for debugging without exposing to server
            String preview = !bigText.isEmpty() ? bigText : (!text.isEmpty() ? text : title);
            if (preview.length() > 40) {
                preview = preview.substring(0, 40) + "...";
            }
            SendWorker.appendLog(this, "무시(" + pkg + "): " + preview.replace("\n", " "));
            return;
        }

        var payment = parsed.get();
        try {
            String rawIdentity = notification.getKey() + "|" + notification.getPostTime()
                    + "|" + title + "|" + (!bigText.isEmpty() ? bigText : text);
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawIdentity.getBytes(StandardCharsets.UTF_8));
            StringBuilder key = new StringBuilder();
            for (byte b : digest) {
                key.append(String.format("%02x", b));
            }
            String capturedAt = Instant.ofEpochMilli(notification.getPostTime()).toString();
            String note = PaymentParser.providerDisplayName(payment.provider()) + " 자동 수집";
            SendWorker.appendLog(this, "인식(" + PaymentParser.providerDisplayName(payment.provider())
                    + "): " + payment.merchant() + " " + payment.amount() + "원 [" + payment.kind() + "]");
            SendWorker.enqueue(this, key.toString(), payment.amount(), payment.merchant(),
                    payment.kind(), capturedAt, note);
        } catch (Exception ex) {
            prefs.edit().putString("status", "알림 처리 실패").apply();
            SendWorker.appendLog(this, "처리 오류: " + ex.getClass().getSimpleName());
        }
    }

    private static Set<String> parsePackages(String csv) {
        Set<String> set = new HashSet<>();
        if (csv == null) return set;
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                set.add(trimmed);
            }
        }
        return set;
    }

    private static String charSeqToString(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
