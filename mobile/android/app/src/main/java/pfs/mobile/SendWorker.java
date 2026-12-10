package pfs.mobile;
import android.content.Context;
import androidx.work.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

public class SendWorker extends Worker {
    public SendWorker(Context context,WorkerParameters params){super(context,params);}
    static boolean validUrl(String value){
        try{URI uri=URI.create(value);if(uri.getUserInfo()!=null||uri.getHost()==null||uri.getFragment()!=null||uri.getQuery()!=null||!"/api/ingest".equals(uri.getPath()))return false;
        if("https".equals(uri.getScheme()))return true;
        if(!BuildConfig.DEBUG||!"http".equals(uri.getScheme()))return false;
        String host=uri.getHost();return host.matches("192\\.168\\.[0-9]{1,3}\\.[0-9]{1,3}")||host.matches("10\\.[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}")||host.matches("172\\.(1[6-9]|2[0-9]|3[01])\\.[0-9]{1,3}\\.[0-9]{1,3}");
        }catch(Exception ex){return false;}
    }
    static void enqueue(Context context,String eventId,long amount,String merchant){
        var data=new Data.Builder().putString("event",eventId).putLong("amount",amount).putString("merchant",merchant).putString("occurredAt",java.time.Instant.now().toString()).build();
        var work=new OneTimeWorkRequest.Builder(SendWorker.class).setInputData(data).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();
        WorkManager.getInstance(context).enqueueUniqueWork("payment-"+eventId,ExistingWorkPolicy.KEEP,work);
    }
    public Result doWork(){
        var prefs=getApplicationContext().getSharedPreferences("pfs",0);String url=prefs.getString("url","");
        if(!validUrl(url))return Result.failure();
        HttpURLConnection connection=null;
        try{String token=TokenVault.load(getApplicationContext());if(token.isEmpty())return Result.failure();
            var body=new JSONObject().put("amount",getInputData().getLong("amount",0)).put("merchant",getInputData().getString("merchant")).put("source","ANDROID_NOTIFICATION").put("eventId",getInputData().getString("event")).put("occurredAt",getInputData().getString("occurredAt"));
            connection=(HttpURLConnection)new URL(url).openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(10000);connection.setReadTimeout(15000);connection.setRequestMethod("POST");connection.setRequestProperty("Authorization","Bearer "+token);connection.setRequestProperty("Content-Type","application/json");connection.setDoOutput(true);try(var out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();prefs.edit().putString("status","마지막 전송 응답: "+code).apply();
            if(code>=200&&code<300)return Result.success();if((code==429||code>=500)&&getRunAttemptCount()<8)return Result.retry();return Result.failure();
        }catch(Exception ex){prefs.edit().putString("status","전송 실패: 연결 설정을 확인해주세요.").apply();return getRunAttemptCount()<8?Result.retry():Result.failure();}finally{if(connection!=null)connection.disconnect();}
    }
}
