package com.wishkeep.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.crypto.BadPaddingException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Runs explicit on-device probes with synthetic data and isolated temporary resource names only. */
public final class DiagnosticsController {
    public interface Observer { void onDiagnosticsState(String json); }
    public static final String TOKEN_EXTRA = "wishkeep_diagnostic_token";
    public static final String OPEN_EXTRA = "wishkeep_diagnostic_notification";
    public static final String CONFIRM_ACTION = "com.wishkeep.app.DIAGNOSTICS_CONFIRM";
    private static final String CHANNEL = "wishkeep_diagnostic_test_v1";
    private static final String NOTICE_TAG = "wishkeep.diagnostics";
    private static final int NOTICE_ID = 0x574b4401;
    private static final byte[] PROBE = "Wishkeep private diagnostic fixture".getBytes(StandardCharsets.UTF_8);
    private static DiagnosticsController instance;
    private final Context context;
    private final SharedPreferences preferences;
    private final Object lock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final Set<Observer> observers = new CopyOnWriteArraySet<>();
    private JSONObject data;
    private String notificationToken = "";
    private long generation;
    private Run running;
    private boolean workerActive;

    private static final class Run {
        final long id;
        final boolean full;
        volatile boolean cancelled;
        boolean started;
        volatile String current = "";
        volatile Future<?> future;
        ScheduledFuture<?> deadline;
        boolean cleanupFailed;
        Run(long id,boolean full) { this.id=id;this.full=full; }
    }
    private interface Probe { void run(Run operation) throws Exception; }
    public static synchronized DiagnosticsController get(Context context) {
        if(instance==null)instance=new DiagnosticsController(context.getApplicationContext());
        return instance;
    }
    private DiagnosticsController(Context context) {
        this.context=context;
        preferences=context.getSharedPreferences("wishkeep_device_diagnostics_v1",Context.MODE_PRIVATE);
        try {
            String saved=preferences.getString("safe_report",null);
            data=saved==null?emptyData():DiagnosticsProtocol.cleanReport(new JSONObject(saved));
            if(!appVersion().equals(data.optString("appVersion","")))data=emptyData();
            if(data.optBoolean("busy")) {
                data.put("busy",false).put("error",DiagnosticsProtocol.PREVIOUS_RUN);
                setCheckLocked("native.temp_cleanup","not_tested","not_tested");
            }
            notificationToken=preferences.getString("notification_token","");
            if(!DiagnosticsProtocol.currentToken(notificationToken,notificationToken))notificationToken="";
        } catch(Exception ignored) {
            try { data=emptyData();data.put("error",DiagnosticsProtocol.PREVIOUS_RUN); }
            catch(Exception impossible) { data=new JSONObject(); }
        }
    }
    private JSONObject emptyData() throws Exception {
        return new JSONObject().put("schemaVersion",1).put("appVersion",appVersion()).put("generatedAt",0)
            .put("finishedAt",0).put("hasRun",false).put("busy",false).put("error","")
            .put("device",new JSONObject()).put("checks",DiagnosticsProtocol.emptyChecks())
            .put("notification",emptyNotification());
    }
    private static JSONObject emptyNotification() throws Exception {
        return new JSONObject().put("postedAt",0).put("confirmedAt",0).put("openedAt",0).put("confirmationMethod","none");
    }
    private String appVersion() {
        try {
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            return DiagnosticsProtocol.deviceText(info.versionName,50);
        } catch(Exception ignored) { return "Unavailable"; }
    }
    public String state() { return report(); }
    public String report() {
        synchronized(lock) {
            try { return DiagnosticsProtocol.cleanReport(data).toString(); }
            catch(Exception ignored) { return "{\"schemaVersion\":1,\"hasRun\":false,\"busy\":false,\"checks\":[],\"device\":{},\"notification\":{\"postedAt\":0,\"confirmedAt\":0,\"openedAt\":0,\"confirmationMethod\":\"none\"},\"error\":\"The phone checks could not finish. The report keeps the results that completed.\"}"; }
        }
    }
    public void observe(Observer observer) {
        observers.add(observer);
        main.post(() -> { if(observers.contains(observer))observer.onDiagnosticsState(state()); });
    }
    public void remove(Observer observer) { observers.remove(observer); }
    private void publish() {
        main.post(() -> { String json=state();for(Observer observer:observers)observer.onDiagnosticsState(json); });
    }
    private void error(String message) {
        synchronized(lock) { try { data.put("error",message);persistLocked(); } catch(Exception ignored) { } }
        publish();
    }
    private void persistLocked() {
        try { preferences.edit().putString("safe_report",DiagnosticsProtocol.cleanReport(data).toString()).apply(); }
        catch(Exception ignored) { try { data.put("error",DiagnosticsProtocol.PERSIST_FAILED); } catch(Exception impossible) { } }
    }
    private void setCheckLocked(String id,String status,String detail) throws Exception {
        JSONArray checks=data.optJSONArray("checks");if(checks==null){checks=DiagnosticsProtocol.emptyChecks();data.put("checks",checks);}
        for(int i=0;i<checks.length();i++)if(id.equals(checks.getJSONObject(i).optString("id"))){checks.put(i,DiagnosticsProtocol.check(id,status,detail));return;}
    }
    private boolean active(Run run) {
        synchronized(lock) { return running==run&&!run.cancelled; }
    }
    private void checkpoint(Run run) throws InterruptedException {
        if(!active(run)||Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    private void record(Run run,String id,String status,String detail) {
        synchronized(lock) {
            if(running!=run||run.cancelled)return;
            try { setCheckLocked(id,status,detail);persistLocked(); } catch(Exception ignored) { }
        }
        publish();
    }
    public void run(String frontendChecksJson) {
        final JSONObject frontend;
        try { frontend=DiagnosticsProtocol.frontend(frontendChecksJson); }
        catch(Exception invalid) { error(DiagnosticsProtocol.INVALID_INPUT);return; }
        final Run operation;
        synchronized(lock) {
            if(workerActive){error(DiagnosticsProtocol.BUSY);return;}
            try {
                data=emptyData().put("generatedAt",System.currentTimeMillis()).put("hasRun",true).put("busy",true);
                JSONArray checks=frontend.getJSONArray("checks");
                for(int i=0;i<checks.length();i++){
                    JSONObject row=checks.getJSONObject(i);
                    setCheckLocked(row.getString("id"),row.getString("status"),row.getString("status"));
                }
                if(frontend.has("viewport"))data.getJSONObject("device").put("viewport",frontend.getJSONObject("viewport"));
                notificationToken="";preferences.edit().remove("notification_token").apply();
                operation=new Run(++generation,true);running=operation;workerActive=true;persistLocked();
            } catch(Exception invalid) { error(DiagnosticsProtocol.INTERNAL_FAILED);return; }
        }
        cancelTestNotice();
        publish();
        operation.deadline=timer.schedule(() -> timeout(operation),40,TimeUnit.SECONDS);
        operation.future=worker.submit(() -> {
            if(!enter(operation))return;
            try {
                readEnvironment(operation);
                perform(operation,"native.file_io",this::fileProbe);
                perform(operation,"native.preferences",this::preferencesProbe);
                perform(operation,"native.sqlite",this::databaseProbe);
                perform(operation,"native.keystore",this::keystoreProbe);
                perform(operation,"native.reminder_rules",this::reminderProbe);
                perform(operation,"native.planner_schema",this::plannerProbe);
                perform(operation,"native.wallet_schema",this::walletProbe);
            } catch(Exception failure) {
                if(active(operation))error(DiagnosticsProtocol.INTERNAL_FAILED);
            } finally { finish(operation); }
        });
    }
    private void perform(Run run,String id,Probe probe) {
        if(!active(run))return;
        run.current=id;record(run,id,"info","running");
        try { checkpoint(run);probe.run(run);checkpoint(run);record(run,id,"pass","pass"); }
        catch(InterruptedException cancelled) {
            if(active(run)){record(run,id,"fail","fail");run.cancelled=true;error(DiagnosticsProtocol.INTERNAL_FAILED);}
            Thread.currentThread().interrupt();
        }
        catch(Exception failure) { record(run,id,"fail","fail"); }
    }
    private boolean enter(Run run) {
        synchronized(lock) {
            if(running!=run||run.cancelled)return false;
            run.started=true;return true;
        }
    }
    private void timeout(Run run) {
        synchronized(lock) {
            if(running!=run||!workerActive)return;
            run.cancelled=true;
            try {
                data.put("busy",false).put("finishedAt",System.currentTimeMillis()).put("error",DiagnosticsProtocol.TIMEOUT);
                if(!run.current.isEmpty())setCheckLocked(run.current,"fail","timeout");
                if(run.full)setCheckLocked("native.temp_cleanup",run.started?"info":"not_tested",run.started?"pending":"not_tested");
                // A future cancelled before it starts cannot execute a finally block.
                if(!run.started){workerActive=false;running=null;}
                persistLocked();
            } catch(Exception ignored) { }
        }
        Future<?> future=run.future;if(future!=null)future.cancel(true);
        publish();
    }
    private void finish(Run run) {
        if(run.deadline!=null)run.deadline.cancel(false);
        synchronized(lock) {
            if(running!=run)return;
            try {
                if(run.full)setCheckLocked("native.temp_cleanup",run.cleanupFailed?"fail":"pass",run.cleanupFailed?"fail":"pass");
                data.put("busy",false).put("finishedAt",System.currentTimeMillis());
                persistLocked();
            } catch(Exception ignored) { }
            workerActive=false;running=null;
        }
        Thread.interrupted();
        publish();
    }
    private void fileProbe(Run run) throws Exception {
        String name=DiagnosticsProtocol.temporaryName(".tmp");
        File file=new File(context.getNoBackupFilesDir(),name);
        boolean owned=false;
        try {
            if(file.exists())throw new IllegalStateException();
            owned=true;
            if(!file.createNewFile()){owned=false;throw new IllegalStateException();}
            checkpoint(run);
            try(FileOutputStream stream=new FileOutputStream(file)){stream.write(PROBE);stream.getFD().sync();}
            checkpoint(run);
            byte[] received=new byte[PROBE.length];
            try(FileInputStream stream=new FileInputStream(file)){
                int offset=0,read;
                while(offset<received.length&&(read=stream.read(received,offset,received.length-offset))!=-1)offset+=read;
                require(offset==received.length&&stream.read()==-1&&Arrays.equals(PROBE,received));
            }
        } finally {
            if(owned&&DiagnosticsProtocol.isTemporaryName(name)){
                try { if(file.exists()&&!file.delete())run.cleanupFailed=true; }
                catch(Exception failure){run.cleanupFailed=true;}
            }
        }
    }
    private void preferencesProbe(Run run) throws Exception {
        String name=DiagnosticsProtocol.temporaryName("");
        File directory=new File(context.getApplicationInfo().dataDir,"shared_prefs");
        File file=new File(directory,name+".xml"),backup=new File(directory,name+".xml.bak");
        boolean owned=false;
        try {
            if(file.exists()||backup.exists())throw new IllegalStateException();
            SharedPreferences temporary=context.getSharedPreferences(name,Context.MODE_PRIVATE);
            if(!temporary.getAll().isEmpty())throw new IllegalStateException();
            owned=true;checkpoint(run);
            require(temporary.edit().putString("probe","wishkeep_fixture").putInt("number",17).commit());
            checkpoint(run);
            require("wishkeep_fixture".equals(temporary.getString("probe",null))&&temporary.getInt("number",0)==17&&file.isFile());
            // Verify a committed on-disk document exists as well as the cached readback.
            byte[] bytes=new byte[4096];
            try(FileInputStream stream=new FileInputStream(file)){
                int count=stream.read(bytes);require(count>0&&stream.read()==-1);
                String text=new String(bytes,0,count,StandardCharsets.UTF_8);
                require(text.contains("wishkeep_fixture")&&text.contains("number"));
            }
        } finally {
            if(owned&&DiagnosticsProtocol.isTemporaryName(name)){
                try { context.deleteSharedPreferences(name);if(file.exists()||backup.exists())run.cleanupFailed=true; }
                catch(Exception failure){run.cleanupFailed=true;}
            }
        }
    }
    private void databaseProbe(Run run) throws Exception {
        String name=DiagnosticsProtocol.temporaryName(".db");
        File file=context.getDatabasePath(name);
        SQLiteDatabase db=null;boolean owned=false;
        try {
            if(file.exists())throw new IllegalStateException();
            owned=true;checkpoint(run);db=context.openOrCreateDatabase(name,Context.MODE_PRIVATE,null);
            db.beginTransaction();
            try { db.execSQL("CREATE TABLE probe (id INTEGER PRIMARY KEY, value TEXT NOT NULL)");
                db.execSQL("INSERT INTO probe (id,value) VALUES (?,?)",new Object[]{1,"wishkeep_fixture"});
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
            checkpoint(run);
            try(Cursor cursor=db.rawQuery("SELECT value FROM probe WHERE id=?",new String[]{"1"})){
                require(cursor.moveToFirst()&&"wishkeep_fixture".equals(cursor.getString(0))&&!cursor.moveToNext());
            }
            db.beginTransaction();
            try { db.execSQL("INSERT INTO probe (id,value) VALUES (?,?)",new Object[]{2,"rollback_fixture"}); }
            finally { db.endTransaction(); }
            require(DatabaseUtils.longForQuery(db,"SELECT COUNT(*) FROM probe",null)==1);
        } finally {
            if(db!=null)try { db.close(); } catch(Exception failure){run.cleanupFailed=true;}
            if(owned&&DiagnosticsProtocol.isTemporaryName(name)){
                try {
                    context.deleteDatabase(name);
                    for(String suffix:new String[]{"","-journal","-wal","-shm"})if(new File(file.getPath()+suffix).exists())run.cleanupFailed=true;
                } catch(Exception failure){run.cleanupFailed=true;}
            }
        }
    }
    private void keystoreProbe(Run run) throws Exception {
        String alias=DiagnosticsProtocol.temporaryName("");
        KeyStore keys=null;boolean owned=false;
        try {
            keys=KeyStore.getInstance("AndroidKeyStore");keys.load(null);
            if(keys.containsAlias(alias))throw new IllegalStateException();
            checkpoint(run);owned=true;
            KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build());
            SecretKey key=generator.generateKey();checkpoint(run);
            Cipher encryption=Cipher.getInstance("AES/GCM/NoPadding");encryption.init(Cipher.ENCRYPT_MODE,key);
            encryption.updateAAD("Wishkeep diagnostic".getBytes(StandardCharsets.UTF_8));
            byte[] ciphertext=encryption.doFinal(PROBE),iv=encryption.getIV();
            Cipher decryption=Cipher.getInstance("AES/GCM/NoPadding");decryption.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));
            decryption.updateAAD("Wishkeep diagnostic".getBytes(StandardCharsets.UTF_8));
            require(Arrays.equals(PROBE,decryption.doFinal(ciphertext)));
            checkpoint(run);ciphertext[ciphertext.length-1]^=1;
            boolean rejected=false;
            try {
                Cipher modified=Cipher.getInstance("AES/GCM/NoPadding");modified.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));
                modified.updateAAD("Wishkeep diagnostic".getBytes(StandardCharsets.UTF_8));modified.doFinal(ciphertext);
            } catch(BadPaddingException expected){rejected=true;}
            require(rejected);
        } finally {
            if(owned&&keys!=null&&DiagnosticsProtocol.isTemporaryName(alias)){
                try { if(keys.containsAlias(alias))keys.deleteEntry(alias);if(keys.containsAlias(alias))run.cleanupFailed=true; }
                catch(Exception failure){run.cleanupFailed=true;}
            }
        }
    }
    private void reminderProbe(Run run) throws Exception {
        checkpoint(run);
        long before=Instant.parse("2026-12-06T19:59:00Z").toEpochMilli(),after=before+60000;
        require(ReminderRules.serverDay(before,"asia")==7&&ReminderRules.serverDay(after,"asia")==1);
        require(ReminderRules.nextResetAt(before,"asia")==after);
        require(ReminderRules.estimatedResin(199,before-480000,before)==200);
        require(ReminderRules.estimatedResin(40,before+1,before)==40);
    }
    private void plannerProbe(Run run) throws Exception {
        checkpoint(run);
        JSONObject clean=PlannerVault.sanitize("{\"version\":1,\"activeId\":\"\",\"plans\":[],\"authkey\":\"synthetic\"}");
        require(clean.getJSONArray("plans").length()==0&&!clean.has("authkey"));
        boolean rejected=false;
        try { PlannerVault.sanitize("{\"version\":1,\"activeId\":\"missing\",\"plans\":[]}"); } catch(Exception expected){rejected=true;}
        require(rejected);
    }
    private void walletProbe(Run run) throws Exception {
        checkpoint(run);
        JSONObject clean=JourneyVault.validate("{\"primogems\":160,\"intertwined\":2,\"acquaint\":3,\"banner\":\"301\",\"uid\":\"synthetic\"}");
        require(clean.getInt("primogems")==160&&clean.getInt("intertwined")==2&&clean.getInt("acquaint")==3&&!clean.has("uid"));
        boolean rejected=false;
        try { JourneyVault.validate("{\"primogems\":-1,\"intertwined\":0,\"acquaint\":0,\"banner\":\"301\"}"); } catch(Exception expected){rejected=true;}
        require(rejected);
    }
    private static void require(boolean result) { if(!result)throw new IllegalStateException(); }
    private NotificationManager manager() { return (NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE); }
    private boolean notificationPermission(NotificationManager manager) {
        return manager!=null&&(Build.VERSION.SDK_INT<33||context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)&&manager.areNotificationsEnabled();
    }
    private void readEnvironment(Run run) throws Exception {
        checkpoint(run);run.current="device.webview";
        JSONObject device=new JSONObject().put("manufacturer",DiagnosticsProtocol.deviceText(Build.MANUFACTURER,100))
            .put("model",DiagnosticsProtocol.deviceText(Build.MODEL,100)).put("androidRelease",DiagnosticsProtocol.deviceText(Build.VERSION.RELEASE,100))
            .put("api",Build.VERSION.SDK_INT).put("webViewVersion","Unavailable");
        try {
            PackageInfo webview=WebView.getCurrentWebViewPackage();
            if(webview!=null&&webview.versionName!=null){device.put("webViewVersion",DiagnosticsProtocol.deviceText(webview.versionName,100));record(run,"device.webview","pass","pass");}
            else record(run,"device.webview","info","fail");
        } catch(Exception failure){record(run,"device.webview","info","fail");}
        synchronized(lock) {
            if(active(run)) {
                JSONObject old=data.optJSONObject("device");if(old!=null&&old.has("viewport"))device.put("viewport",old.getJSONObject("viewport"));
                data.put("device",device).put("appVersion",appVersion());persistLocked();
            }
        }
        checkpoint(run);run.current="device.notifications";
        try { NotificationManager manager=manager();if(manager==null)throw new IllegalStateException();
            boolean allowed=notificationPermission(manager);record(run,"device.notifications",allowed?"pass":"info",allowed?"pass":"blocked"); }
        catch(Exception failure){record(run,"device.notifications","info","fail");}
        readChannel(run,CHANNEL,"device.notification_channel");
        readChannel(run,"resin_reminders","device.resin_channel");
        readChannel(run,"farming_reminders","device.farming_channel");
        checkpoint(run);run.current="device.battery_optimization";
        try {
            PowerManager power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
            if(power==null)throw new IllegalStateException();
            record(run,"device.battery_optimization","info",power.isIgnoringBatteryOptimizations(context.getPackageName())?"exempt":"optimized");
        } catch(Exception failure){record(run,"device.battery_optimization","info","fail");}
    }
    private void readChannel(Run run,String name,String id) throws Exception {
        checkpoint(run);run.current=id;
        try {
            NotificationManager manager=manager();if(manager==null)throw new IllegalStateException();
            NotificationChannel channel=manager.getNotificationChannel(name);
            if(channel==null)record(run,id,"not_tested","missing");
            else { boolean enabled=channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;record(run,id,enabled?"pass":"info",enabled?"pass":"blocked"); }
        } catch(Exception failure){record(run,id,"info","fail");}
    }
    public void testNotification() {
        final Run operation;
        synchronized(lock) {
            if(workerActive){error(DiagnosticsProtocol.BUSY);return;}
            try {
                data.put("busy",true).put("error","").put("hasRun",true);
                if(data.optLong("generatedAt",0)==0)data.put("generatedAt",System.currentTimeMillis());
                data.put("notification",emptyNotification());
                for(String id:new String[]{"notification.post","notification.seen","notification.open"})setCheckLocked(id,"not_tested","not_tested");
                notificationToken="";preferences.edit().remove("notification_token").apply();
                operation=new Run(++generation,false);running=operation;workerActive=true;persistLocked();
            } catch(Exception failure){error(DiagnosticsProtocol.NOTIFICATION_FAILED);return;}
        }
        cancelTestNotice();publish();
        operation.deadline=timer.schedule(() -> timeout(operation),40,TimeUnit.SECONDS);
        operation.future=worker.submit(() -> {
            if(!enter(operation))return;
            try { readEnvironment(operation);postTestNotification(operation); }
            catch(Exception failure){if(active(operation)){record(operation,"notification.post","fail","fail");error(DiagnosticsProtocol.NOTIFICATION_FAILED);}}
            finally { finish(operation); }
        });
    }
    private void postTestNotification(Run run) throws Exception {
        checkpoint(run);run.current="notification.post";
        NotificationManager manager=manager();
        if(manager==null)throw new IllegalStateException();
        if(!notificationPermission(manager)){record(run,"notification.post","fail","blocked");error(DiagnosticsProtocol.NOTIFICATION_BLOCKED);return;}
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Wishkeep phone test",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("One immediate notification requested from device diagnostics.");
        manager.createNotificationChannel(channel);
        channel=manager.getNotificationChannel(CHANNEL);
        if(channel==null||channel.getImportance()==NotificationManager.IMPORTANCE_NONE){
            record(run,"device.notification_channel","info","blocked");record(run,"notification.post","fail","blocked");error(DiagnosticsProtocol.NOTIFICATION_BLOCKED);return;
        }
        record(run,"device.notification_channel","pass","pass");checkpoint(run);
        String token=UUID.randomUUID().toString();
        synchronized(lock){
            if(!active(run))return;
            notificationToken=token;
            if(!preferences.edit().putString("notification_token",token).commit())throw new IllegalStateException();
        }
        Uri identity=Uri.parse("wishkeep-diagnostics://test/"+token);
        Intent open=new Intent(context,MainActivity.class).setAction("com.wishkeep.app.DIAGNOSTICS_OPEN").setData(identity)
            .putExtra("wishkeep_page","diagnostics").putExtra(OPEN_EXTRA,true).putExtra(TOKEN_EXTRA,token)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openIntent=PendingIntent.getActivity(context,NOTICE_ID,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Intent confirm=new Intent(context,DiagnosticsReceiver.class).setAction(CONFIRM_ACTION).setData(identity).putExtra(TOKEN_EXTRA,token);
        PendingIntent confirmIntent=PendingIntent.getBroadcast(context,NOTICE_ID+1,confirm,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification notification=new Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Wishkeep phone test").setContentText("Tap to reopen diagnostics, or choose I saw it.")
            .setStyle(new Notification.BigTextStyle().bigText("This is the immediate notification test you requested. Tap it to reopen diagnostics, or choose I saw it to confirm observation."))
            .setContentIntent(openIntent).setAutoCancel(true).setTimeoutAfter(120000)
            .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(new Notification.Action.Builder(0,"I saw it",confirmIntent).build()).build();
        checkpoint(run);manager.notify(NOTICE_TAG,NOTICE_ID,notification);
        synchronized(lock) {
            if(!active(run)){cancelTestNotice();return;}
            data.getJSONObject("notification").put("postedAt",System.currentTimeMillis());
            setCheckLocked("notification.post","info","requested");persistLocked();
        }
        publish();
    }
    public void confirmNotification() { acknowledge(null,"manual",false); }
    public void markOpenedFromNotification(String token) { acknowledge(token,"notification_tap",true); }
    void confirmFromNotification(String token) { acknowledge(token,"notification_action",false); }
    private void acknowledge(String token,String method,boolean opened) {
        boolean accepted=false;
        synchronized(lock) {
            try {
                JSONObject notification=data.getJSONObject("notification");
                if(!"manual".equals(method)&&!DiagnosticsProtocol.currentToken(token,notificationToken))return;
                if(notification.optLong("postedAt",0)==0){if("manual".equals(method))data.put("error",DiagnosticsProtocol.NO_NOTIFICATION);else return;}
                else {
                    long now=System.currentTimeMillis();
                    if(notification.optLong("confirmedAt",0)==0)notification.put("confirmedAt",now).put("confirmationMethod",method);
                    if(opened){
                        if(notification.optLong("openedAt",0)==0)notification.put("openedAt",now);
                        notification.put("confirmationMethod","notification_tap");setCheckLocked("notification.open","pass","pass");
                    }
                    String detail=opened?"tap":"notification_action".equals(method)?"action":"manual";
                    setCheckLocked("notification.seen","pass",detail);data.put("error","");accepted=true;
                }
                persistLocked();
            } catch(Exception ignored) { }
        }
        if(accepted)cancelTestNotice();publish();
    }
    private void cancelTestNotice() {
        try { NotificationManager manager=manager();if(manager!=null)manager.cancel(NOTICE_TAG,NOTICE_ID); }
        catch(Exception ignored) { }
    }
}
