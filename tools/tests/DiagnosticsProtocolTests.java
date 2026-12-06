package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;

/** Synthetic host checks for report privacy and receipt semantics; no Android service is invoked. */
public final class DiagnosticsProtocolTests {
    private static int passed;
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);passed++;}
    private static void reject(String value) throws Exception {
        try { DiagnosticsProtocol.frontend(value);throw new AssertionError("Invalid input accepted"); }
        catch(IllegalArgumentException expected){check(DiagnosticsProtocol.INVALID_INPUT.equals(expected.getMessage()),"Fixed error text");}
    }
    private static JSONObject row(JSONArray rows,String id) throws Exception {
        for(int i=0;i<rows.length();i++)if(id.equals(rows.getJSONObject(i).optString("id")))return rows.getJSONObject(i);
        throw new AssertionError("Missing check "+id);
    }
    public static void main(String[] args) throws Exception {
        JSONObject input=new JSONObject().put("schemaVersion",1).put("uid","800123456")
            .put("checks",new JSONArray()
                .put(new JSONObject().put("id","frontend.modules").put("status","pass").put("detail","authkey=SECRET_TOKEN").put("label","Private prompt"))
                .put(new JSONObject().put("id","native.keystore").put("status","pass").put("detail","I claim this is tested"))
                .put(new JSONObject().put("id","frontend.viewport").put("status","pass"))
                .put(new JSONObject().put("id","frontend.character_image").put("status","pass"))
                .put(new JSONObject().put("id","frontend.weapon_image").put("status","fail")))
            .put("viewport",new JSONObject().put("width",393).put("height",852).put("overflow",false).put("url","https://private.example"));
        JSONObject clean=DiagnosticsProtocol.frontend(input.toString());
        check(clean.getJSONArray("checks").length()==10,"Exactly ten frontend checks");
        check("pass".equals(row(clean.getJSONArray("checks"),"frontend.modules").getString("status")),"Known result retained");
        check("not_tested".equals(row(clean.getJSONArray("checks"),"frontend.dom").getString("status")),"Omitted check stays untested");
        check(!clean.toString().contains("SECRET_TOKEN")&&!clean.toString().contains("800123456")&&!clean.toString().contains("Private prompt"),"Caller details and identities discarded");
        check(!clean.toString().contains("native.keystore"),"Frontend cannot report native test success");
        check(clean.getJSONObject("viewport").length()==3,"Viewport fields allowlisted");
        check("pass".equals(row(clean.getJSONArray("checks"),"frontend.character_image").getString("status")),"Character decoding result allowed");
        check("fail".equals(row(clean.getJSONArray("checks"),"frontend.weapon_image").getString("status")),"Weapon failure retained");
        input.getJSONObject("viewport").put("overflow",true);
        check("fail".equals(row(DiagnosticsProtocol.frontend(input.toString()).getJSONArray("checks"),"frontend.viewport").getString("status")),"Overflow cannot report pass");
        input.getJSONObject("viewport").put("width",10001);
        check("not_tested".equals(row(DiagnosticsProtocol.frontend(input.toString()).getJSONArray("checks"),"frontend.viewport").getString("status")),"Invalid dimensions cannot report pass");
        input.remove("viewport");
        check(!DiagnosticsProtocol.frontend(input.toString()).has("viewport"),"Viewport remains optional");
        reject(null);reject("{}");reject("{broken");reject("{\"schemaVersion\":\"1\",\"checks\":[]}");
        reject("{\"schemaVersion\":1,\"checks\":[{\"id\":\"frontend.modules\",\"status\":\"passed\"}]}");
        reject("{\"schemaVersion\":1,\"checks\":[{\"id\":\"frontend.modules\",\"status\":\"pass\"},{\"id\":\"frontend.modules\",\"status\":\"fail\"}]}");
        reject(new String(new char[8193]).replace('\0','x'));
        JSONObject report=new JSONObject().put("schemaVersion",99).put("appVersion","1.2.1")
            .put("hasRun",true).put("busy",false).put("generatedAt",1000).put("finishedAt",2000)
            .put("error","User secret exception authkey=SECRET_TOKEN").put("prompt","Private player question").put("uid","800123456")
            .put("device",new JSONObject().put("manufacturer","Test vendor").put("model","Test phone").put("androidRelease","15")
                .put("webViewVersion","123.4").put("api",35).put("serial","PRIVATE_DEVICE_ID").put("androidId","PRIVATE_ANDROID_ID"))
            .put("checks",new JSONArray()
                .put(new JSONObject().put("id","native.file_io").put("status","pass").put("label","private").put("detail","SECRET_TOKEN"))
                .put(new JSONObject().put("id","coverage.live_ai").put("status","pass").put("detail","A live call succeeded")))
            .put("notification",new JSONObject().put("postedAt",1000).put("confirmedAt",0).put("openedAt",0)
                .put("confirmationMethod","manual").put("token","PRIVATE_RECEIPT_TOKEN"));
        JSONObject exported=DiagnosticsProtocol.cleanReport(report);
        check(exported.getInt("schemaVersion")==1,"Report schema fixed");
        check(exported.optBoolean("hasRun"),"Run marker retained");
        check(exported.getString("error").isEmpty(),"Untrusted errors never exported");
        check(!exported.toString().contains("PRIVATE")&&!exported.toString().contains("SECRET")&&!exported.toString().contains("800123456"),"Identities, private keys, receipt tokens dropped");
        check("not_tested".equals(row(exported.getJSONArray("checks"),"coverage.live_ai").getString("status")),"Live AI never claimed tested");
        check("not_tested".equals(row(exported.getJSONArray("checks"),"coverage.live_wish_sync").getString("status")),"Live wishes never claimed tested");
        check("not_tested".equals(row(exported.getJSONArray("checks"),"coverage.background_delivery").getString("status")),"Background alarms never claimed tested");
        check("none".equals(exported.getJSONObject("notification").getString("confirmationMethod")),"Posted does not imply confirmed");
        check(exported.getJSONObject("notification").getLong("confirmedAt")==0,"No invented receipt time");
        report.getJSONObject("notification").put("postedAt",0).put("confirmedAt",1234).put("openedAt",1234);
        exported=DiagnosticsProtocol.cleanReport(report);
        check(exported.getJSONObject("notification").getLong("confirmedAt")==0&&exported.getJSONObject("notification").getLong("openedAt")==0,"No confirmation without a posted request");
        report.put("error",DiagnosticsProtocol.TIMEOUT);
        check(DiagnosticsProtocol.TIMEOUT.equals(DiagnosticsProtocol.cleanReport(report).getString("error")),"Owned timeout detail retained");
        check("Unavailable".equals(DiagnosticsProtocol.deviceText("https://example.com/?authkey=secret",100)),"Unsafe metadata is rejected");
        check(DiagnosticsProtocol.deviceText(new String(new char[200]).replace('\0','A'),100).length()==100,"Device text bounded");
        for(String suffix:new String[]{"",".tmp",".db"}){
            String name=DiagnosticsProtocol.temporaryName(suffix);
            check(DiagnosticsProtocol.isTemporaryName(name),"Generated resource name allowed");
            check(!name.equals(DiagnosticsProtocol.temporaryName(suffix)),"Resource UUIDs are fresh");
        }
        for(String unsafe:new String[]{"wishkeep.assistant.v1","TokenVault","wishkeep.db","../wishkeep_diag_x.tmp","wishkeep_diag_123",null})
            check(!DiagnosticsProtocol.isTemporaryName(unsafe),"Existing or unsafe resource cannot be cleaned");
        String token=UUID.randomUUID().toString();
        check(DiagnosticsProtocol.currentToken(token,token),"Current notification receipt accepted");
        check(!DiagnosticsProtocol.currentToken(UUID.randomUUID().toString(),token),"Stale notification receipt rejected");
        check(!DiagnosticsProtocol.currentToken(null,token)&&!DiagnosticsProtocol.currentToken("",token),"Missing receipt rejected");
        check(!DiagnosticsProtocol.currentToken("true","true"),"Bare boolean is not receipt proof");
        System.out.println("PASS: "+passed+" diagnostic schema, privacy, resource-ownership, and receipt assertions.");
    }
}
