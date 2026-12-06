package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A fixed, credential-free diagnostic schema. Caller-provided descriptions never reach a report. */
public final class DiagnosticsProtocol {
    public static final String INVALID_INPUT = "The local interface checks could not be accepted. Reopen diagnostics and try again.";
    public static final String BUSY = "A diagnostic operation is still finishing. Wait before starting another.";
    public static final String TIMEOUT = "A phone check timed out. Cleanup is attempted when the operation returns; reopen the app if it does not finish.";
    public static final String NOTIFICATION_BLOCKED = "Notifications are disabled for this app or its test channel. Allow them in Android settings and try again.";
    public static final String NOTIFICATION_FAILED = "The test notification could not be requested. Run the checks and review notification settings.";
    public static final String NO_NOTIFICATION = "Send the test notification before confirming that you saw it.";
    public static final String PREVIOUS_RUN = "The previous diagnostic operation did not finish. Run the checks again.";
    public static final String PERSIST_FAILED = "Diagnostic state could not be saved on this device. The displayed checks are still available to copy.";
    public static final String INTERNAL_FAILED = "The phone checks could not finish. The report keeps the results that completed.";
    private static final String NOT_RUN = "This check has not run.";
    private static final String TIMED_OUT = "This check exceeded the diagnostic time limit. Completion was not verified.";
    public static final String[] FRONTEND_IDS = {
        "frontend.planner_character", "frontend.planner_artifact", "frontend.journey_budget",
        "frontend.journey_resin", "frontend.modules", "frontend.dom",
        "frontend.viewport", "frontend.bridge_roundtrip",
        "frontend.character_image", "frontend.weapon_image"
    };
    private static final Set<String> FRONTEND = new HashSet<>(Arrays.asList(FRONTEND_IDS));
    private static final Set<String> STATUSES = new HashSet<>(Arrays.asList("pass", "fail", "info", "not_tested"));
    private static final Set<String> ERRORS = new HashSet<>(Arrays.asList("", INVALID_INPUT, BUSY, TIMEOUT,
            NOTIFICATION_BLOCKED, NOTIFICATION_FAILED, NO_NOTIFICATION, PREVIOUS_RUN, PERSIST_FAILED, INTERNAL_FAILED));
    private static final class Definition {
        final String label;
        final Map<String,String> details = new LinkedHashMap<>();
        Definition(String label, String pass, String fail) {
            this.label=label; details.put("pass",pass); details.put("fail",fail);
            details.put("not_tested",NOT_RUN); details.put("info","This check reported an informational result.");
            details.put("timeout",TIMED_OUT);
            details.put("running","This check is running on this device.");
        }
    }
    private static final LinkedHashMap<String,Definition> DEFINITIONS = new LinkedHashMap<>();
    static {
        add("frontend.planner_character","Character calculator","The bundled character calculation passed its local fixture.","The character calculation did not match its local fixture.");
        add("frontend.planner_artifact","Artifact calculator","The bundled artifact calculation passed its local fixture.","The artifact calculation did not match its local fixture.");
        add("frontend.journey_budget","Wish-budget arithmetic","The wish budget passed its separate-Fate and Primogem checks.","The wish budget did not match its local arithmetic fixture.");
        add("frontend.journey_resin","Resin-estimate arithmetic","The resin estimate passed its local arithmetic fixture.","The resin estimate did not match its local fixture.");
        add("frontend.modules","Bundled interface modules","The expected local interface modules were available.","An expected local interface module was unavailable.");
        add("frontend.dom","Interface controls","The expected interface controls were present.","An expected interface control was missing.");
        add("frontend.viewport","Screen fit","The tested interface fit within the current viewport.","The tested interface overflowed the current viewport.");
        add("frontend.bridge_roundtrip","JavaScript-to-Android bridge","The interface completed its native state round trip.","The interface could not complete its native state round trip.");
        add("frontend.character_image","Local character image","The local character image loaded and decoded in this WebView.","The local character image did not load and decode within the interface test limit.");
        add("frontend.weapon_image","Local weapon image","The local weapon image loaded and decoded in this WebView.","The local weapon image did not load and decode within the interface test limit.");
        add("native.file_io","Private file round trip","A temporary private file was written and read back correctly.","The temporary private-file check failed.");
        add("native.preferences","Private preferences round trip","Temporary SharedPreferences committed and returned the expected value.","The temporary SharedPreferences check failed.");
        add("native.sqlite","SQLite commit and rollback","A temporary database passed its committed-write, query, and rollback checks.","The temporary SQLite transaction check failed.");
        add("native.keystore","Android Keystore encryption","A separate temporary Android Keystore key passed an AES-GCM round trip and rejected modified ciphertext.","The temporary Android Keystore AES-GCM check failed.");
        add("native.reminder_rules","Server reset and resin rules","Fixed Sunday-reset, resin-cap, and clock-change fixtures passed.","A deterministic reminder-rule fixture failed.");
        add("native.planner_schema","Saved-plan validation","Synthetic plan data passed validation and an invalid plan was rejected.","The synthetic saved-plan validation check failed.");
        add("native.wallet_schema","Saved-wallet validation","Synthetic wallet data passed validation and a negative balance was rejected.","The synthetic saved-wallet validation check failed.");
        add("native.temp_cleanup","Temporary-resource cleanup","All temporary resources created by this operation were removed.","Cleanup of at least one temporary diagnostic resource could not be verified.");
        detail("native.temp_cleanup","pending","An operation timed out. Its temporary-resource cleanup is still pending.");
        add("device.webview","Android WebView package","The active WebView package version was available.","The WebView package version could not be read.");
        add("device.notifications","App notification permission","Android currently allows this app to post notifications. Delivery is not established by this setting.","The app notification setting could not be read.");
        detail("device.notifications","blocked","Android currently blocks this app's notifications. This is a permission or app setting, not a delivery test.");
        add("device.notification_channel","Diagnostic notification channel","The diagnostic channel is enabled. This does not establish delivery.","The diagnostic channel setting could not be read.");
        detail("device.notification_channel","missing","The diagnostic channel has not been created. Sending the separate test notification creates it.");
        detail("device.notification_channel","blocked","The diagnostic notification channel is disabled in Android settings.");
        add("device.resin_channel","Resin notification channel","The existing resin channel is enabled. Background delivery was not tested.","The resin notification channel setting could not be read.");
        detail("device.resin_channel","missing","The resin notification channel has not been created. Existing reminders were not changed.");
        detail("device.resin_channel","blocked","The existing resin notification channel is disabled in Android settings.");
        add("device.farming_channel","Farming notification channel","The existing farming channel is enabled. Background delivery was not tested.","The farming notification channel setting could not be read.");
        detail("device.farming_channel","missing","The farming notification channel has not been created. Existing reminders were not changed.");
        detail("device.farming_channel","blocked","The existing farming notification channel is disabled in Android settings.");
        add("device.battery_optimization","Battery optimization","Battery settings were read.","The battery-optimization setting could not be read.");
        detail("device.battery_optimization","optimized","Android battery optimization applies to this app. Background checks and reminders can be delayed; no setting was changed.");
        detail("device.battery_optimization","exempt","Android lists this app as exempt from battery optimization. Manufacturer restrictions and background delivery were not tested.");
        add("notification.post","Immediate test notification","The app requested the immediate test notification.","The app could not request the test notification.");
        detail("notification.post","requested","The app requested the immediate test notification. This alone does not prove that it appeared or made a sound.");
        detail("notification.post","blocked","The test notification was not requested because app or channel notification settings block it.");
        add("notification.seen","Notification observed","The user confirmed seeing the current test notification.","Observation of the test notification was not established.");
        detail("notification.seen","manual","The user pressed the in-app confirmation that they saw the current test notification.");
        detail("notification.seen","action","The current notification's bound I saw it action was received.");
        detail("notification.seen","tap","A valid tap from the current test notification opened diagnostics.");
        add("notification.open","Notification opens diagnostics","A valid, current test-notification tap reached this app.","Opening diagnostics from the test notification was not established.");
        add("coverage.live_wish_sync","Live Genshin wish synchronization","Not tested.","Not tested.");
        detail("coverage.live_wish_sync","not_tested","No game history link or game service was accessed. Live wish synchronization was not tested.");
        add("coverage.live_ai","Live AI service","Not tested.","Not tested.");
        detail("coverage.live_ai","not_tested","No AI endpoint, credential, or model request was accessed. Live AI answers were not tested.");
        add("coverage.background_delivery","Scheduled background delivery","Not tested.","Not tested.");
        detail("coverage.background_delivery","not_tested","No alarm, job, or existing reminder was scheduled or changed. Delayed and background delivery were not tested.");
    }
    private DiagnosticsProtocol() { }
    private static void add(String id,String label,String pass,String fail) { DEFINITIONS.put(id,new Definition(label,pass,fail)); }
    private static void detail(String id,String key,String value) { DEFINITIONS.get(id).details.put(key,value); }

    public static JSONObject check(String id,String status,String detailKey) throws Exception {
        Definition definition=DEFINITIONS.get(id);
        if(definition==null)throw new IllegalArgumentException(INVALID_INPUT);
        if(!STATUSES.contains(status))status="not_tested";
        if(id.startsWith("coverage.")){status="not_tested";detailKey="not_tested";}
        String text=definition.details.get(detailKey);
        if(text==null)text=definition.details.get(status);
        return new JSONObject().put("id",id).put("label",definition.label).put("status",status).put("detail",text);
    }
    public static JSONArray emptyChecks() throws Exception {
        JSONArray result=new JSONArray();
        for(String id:DEFINITIONS.keySet())result.put(check(id,"not_tested","not_tested"));
        return result;
    }
    public static JSONObject frontend(String raw) throws Exception {
        if(raw==null||raw.length()>8192||raw.getBytes(StandardCharsets.UTF_8).length>8192)throw new IllegalArgumentException(INVALID_INPUT);
        final JSONObject input;
        try { input=new JSONObject(raw); } catch(Exception invalid){throw new IllegalArgumentException(INVALID_INPUT);}
        if(!(input.opt("schemaVersion") instanceof Number)||input.optDouble("schemaVersion",0)!=1)throw new IllegalArgumentException(INVALID_INPUT);
        JSONArray rows=input.optJSONArray("checks");
        if(rows==null||rows.length()>32)throw new IllegalArgumentException(INVALID_INPUT);
        Map<String,String> supplied=new LinkedHashMap<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)throw new IllegalArgumentException(INVALID_INPUT);
            String id=row.optString("id","");if(!FRONTEND.contains(id))continue;
            Object status=row.opt("status");
            if(!(status instanceof String)||!STATUSES.contains(status)||supplied.containsKey(id))throw new IllegalArgumentException(INVALID_INPUT);
            supplied.put(id,(String)status);
        }
        JSONObject viewport=viewport(input.optJSONObject("viewport"));
        JSONArray checks=new JSONArray();
        for(String id:FRONTEND_IDS){
            String status=supplied.containsKey(id)?supplied.get(id):"not_tested";
            if("frontend.viewport".equals(id)&&"pass".equals(status)){
                if(viewport==null)status="not_tested";
                else if(viewport.optBoolean("overflow"))status="fail";
            }
            checks.put(check(id,status,status));
        }
        JSONObject result=new JSONObject().put("checks",checks);
        if(viewport!=null)result.put("viewport",viewport);
        return result;
    }
    private static JSONObject viewport(JSONObject input) throws Exception {
        if(input==null||!(input.opt("overflow") instanceof Boolean))return null;
        long width=integer(input.opt("width"),0),height=integer(input.opt("height"),0);
        if(width<1||width>10000||height<1||height>10000)return null;
        return new JSONObject().put("width",width).put("height",height).put("overflow",input.getBoolean("overflow"));
    }
    private static long integer(Object input,long fallback){
        if(!(input instanceof Number))return fallback;
        double n=((Number)input).doubleValue();
        return Double.isFinite(n)&&n>=0&&n<=9007199254740991L&&n==Math.floor(n)?((Number)input).longValue():fallback;
    }
    public static String deviceText(Object input,int maximum){
        if(!(input instanceof String))return "Unavailable";
        String value=((String)input).replaceAll("[\\p{Cntrl}]"," ").trim();
        String lower=value.toLowerCase(java.util.Locale.ROOT);
        if(value.isEmpty()||lower.contains("://")||lower.contains("authkey")||lower.contains("bearer ")||lower.contains("sk-proj-"))return "Unavailable";
        return value.length()>maximum?value.substring(0,maximum):value;
    }
    /** Sanitizes persisted state again before either display or export. Unknown fields cannot leak. */
    public static JSONObject cleanReport(JSONObject input) throws Exception {
        JSONObject result=new JSONObject().put("schemaVersion",1)
            .put("appVersion",deviceText(input.opt("appVersion"),80))
            .put("generatedAt",integer(input.opt("generatedAt"),0))
            .put("finishedAt",integer(input.opt("finishedAt"),0))
            .put("hasRun",Boolean.TRUE.equals(input.opt("hasRun")))
            .put("busy",Boolean.TRUE.equals(input.opt("busy")));
        String error=input.optString("error","");
        result.put("error",ERRORS.contains(error)?error:"");
        JSONObject supplied=input.optJSONObject("device"),device=new JSONObject();
        if(supplied!=null){
            for(String key:new String[]{"manufacturer","model","androidRelease","webViewVersion"})
                device.put(key,deviceText(supplied.opt(key),100));
            long api=integer(supplied.opt("api"),0);device.put("api",api<=1000?api:0);
            JSONObject viewport=viewport(supplied.optJSONObject("viewport"));if(viewport!=null)device.put("viewport",viewport);
        }
        result.put("device",device);
        Map<String,JSONObject> seen=new LinkedHashMap<>();
        JSONArray suppliedChecks=input.optJSONArray("checks");
        if(suppliedChecks!=null)for(int i=0;i<Math.min(suppliedChecks.length(),100);i++){
            JSONObject row=suppliedChecks.optJSONObject(i);if(row==null)continue;
            String id=row.optString("id","");if(DEFINITIONS.containsKey(id)&&!seen.containsKey(id))seen.put(id,row);
        }
        JSONArray checks=new JSONArray();
        for(Map.Entry<String,Definition> item:DEFINITIONS.entrySet()){
            JSONObject row=seen.get(item.getKey());
            String status=row==null?"not_tested":row.optString("status","not_tested");
            JSONObject clean=check(item.getKey(),status,status);
            String text=row==null?"":row.optString("detail","");
            if(!item.getKey().startsWith("coverage.")&&item.getValue().details.containsValue(text))clean.put("detail",text);
            checks.put(clean);
        }
        result.put("checks",checks);
        JSONObject source=input.optJSONObject("notification"),notification=new JSONObject();
        long posted=source==null?0:integer(source.opt("postedAt"),0);
        long confirmed=posted==0||source==null?0:integer(source.opt("confirmedAt"),0);
        long opened=posted==0||source==null?0:integer(source.opt("openedAt"),0);
        String method=source==null?"none":source.optString("confirmationMethod","none");
        if(confirmed==0||!Arrays.asList("manual","notification_action","notification_tap").contains(method))method="none";
        notification.put("postedAt",posted).put("confirmedAt",confirmed).put("openedAt",opened).put("confirmationMethod",method);
        return result.put("notification",notification);
    }
    public static String temporaryName(String extension){
        if(!"".equals(extension)&&!".tmp".equals(extension)&&!".db".equals(extension))throw new IllegalArgumentException();
        return "wishkeep_diag_"+UUID.randomUUID()+extension;
    }
    public static boolean isTemporaryName(String name){
        return name!=null&&name.matches("wishkeep_diag_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?:\\.tmp|\\.db)?");
    }
    public static boolean currentToken(String candidate,String expected){
        if(candidate==null||expected==null||!candidate.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                ||!expected.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))return false;
        return MessageDigest.isEqual(candidate.getBytes(StandardCharsets.US_ASCII),expected.getBytes(StandardCharsets.US_ASCII));
    }
}
