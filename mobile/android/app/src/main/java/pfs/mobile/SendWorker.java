package pfs.mobile;

import android.content.Context;
import androidx.work.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

public class SendWorker extends Worker {

    private static final DateTimeFormatter LOG_TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    public SendWorker(Context context, WorkerParameters params) {
        super(context, params);
    }

    static boolean validUrl(String value) {
        try {
            URI uri = URI.create(value);
            if (uri.getUserInfo() != null || uri.getHost() == null
                    || uri.getFragment() != null || uri.getQuery() != null
                    || !"/api/ingest".equals(uri.getPath())) {
                return false;
            }
            if ("https".equals(uri.getScheme())) {
                return true;
            }
            if (!BuildConfig.DEBUG || !"http".equals(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            return "127.0.0.1".equals(host)
                    || "localhost".equals(host)
                    || host.matches("192\\.168\\.[0-9]{1,3}\\.[0-9]{1,3}")
                    || host.matches("10\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}")
                    || host.matches("172\\.(1[6-9]|2[0-9]|3[01])\\.[0-9]{1,3}\\.[0-9]{1,3}");
        } catch (Exception ex) {
            return false;
        }
    }

    static void enqueue(Context context, String eventId, long amount, String merchant) {
        enqueue(context, eventId, amount, merchant, "EXPENSE", Instant.now().toString(), "테스트 전송");
    }

    static void enqueue(Context context, String eventId, long amount, String merchant,
                        String kind, String capturedAt, String note) {
        var data = new Data.Builder()
                .putString("event", eventId)
                .putLong("amount", amount)
                .putString("merchant", merchant)
                .putString("kind", kind != null ? kind : "EXPENSE")
                .putString("capturedAt", capturedAt != null ? capturedAt : Instant.now().toString())
                .putString("note", note != null ? note : "")
                .build();
        var work = new OneTimeWorkRequest.Builder(SendWorker.class)
                .setInputData(data)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context)
                .enqueueUniqueWork("payment-" + eventId, ExistingWorkPolicy.KEEP, work);
    }

    static synchronized void appendLog(Context context, String entry) {
        var prefs = context.getApplicationContext().getSharedPreferences("pfs", 0);
        String existing = prefs.getString("logs", "");
        String line = "[" + LOG_TIME.format(Instant.now()) + "] " + entry;
        String combined = existing.isEmpty() ? line : line + "\n" + existing;
        String[] lines = combined.split("\n");
        if (lines.length > 15) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 15; i++) {
                if (i > 0) sb.append('\n');
                sb.append(lines[i]);
            }
            combined = sb.toString();
        }
        prefs.edit().putString("logs", combined).apply();
    }

    @Override
    public Result doWork() {
        var ctx = getApplicationContext();
        var prefs = ctx.getSharedPreferences("pfs", 0);
        String url = prefs.getString("url", "");
        if (!validUrl(url)) {
            prefs.edit().putString("status", "전송 실패: 서버 주소가 올바르지 않습니다.").apply();
            appendLog(ctx, "전송 실패 (잘못된 서버 주소)");
            return Result.failure();
        }

        long amount = getInputData().getLong("amount", 0);
        String merchant = getInputData().getString("merchant");
        String kind = getInputData().getString("kind");
        String capturedAt = getInputData().getString("capturedAt");
        String note = getInputData().getString("note");

        HttpURLConnection connection = null;
        try {
            String token = TokenVault.load(ctx);
            if (token.isEmpty()) {
                prefs.edit().putString("status", "전송 실패: 전송 키가 설정되지 않았습니다.").apply();
                appendLog(ctx, "전송 실패 (전송 키 없음)");
                return Result.failure();
            }

            var body = new JSONObject()
                    .put("amount", amount)
                    .put("merchant", merchant)
                    .put("source", "ANDROID_NOTIFICATION")
                    .put("eventId", getInputData().getString("event"))
                    .put("kind", kind != null && !kind.isEmpty() ? kind : "EXPENSE")
                    .put("capturedAt", capturedAt != null && !capturedAt.isEmpty()
                            ? capturedAt : Instant.now().toString());
            if (note != null && !note.isEmpty()) {
                body.put("note", note);
            }

            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            try (var out = connection.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int code = connection.getResponseCode();
            String summary = merchant + " " + amount + "원 (" + kind + ") → HTTP " + code;
            prefs.edit().putString("status", "마지막 전송: " + summary).apply();
            appendLog(ctx, "전송 " + summary);

            if (code >= 200 && code < 300) {
                return Result.success();
            }
            if ((code == 429 || code >= 500) && getRunAttemptCount() < 8) {
                return Result.retry();
            }
            return Result.failure();
        } catch (Exception ex) {
            prefs.edit().putString("status", "전송 실패: 서버 연결을 확인해 주세요.").apply();
            appendLog(ctx, "연결 실패 (" + merchant + " " + amount + "원): " + ex.getClass().getSimpleName());
            return getRunAttemptCount() < 8 ? Result.retry() : Result.failure();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }
}
