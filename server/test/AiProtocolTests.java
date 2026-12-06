package com.wishkeep.app;
import org.json.JSONObject;
import org.json.JSONArray;

public final class AiProtocolTests {
    private static int assertions;
    private static void check(boolean value) { assertions++;if(!value)throw new AssertionError("Assertion "+assertions); }
    private interface Run { void run()throws Exception; }
    private static void rejects(Run action)throws Exception { try{action.run();}catch(Exception expected){assertions++;return;}throw new AssertionError("Expected rejection"); }
    public static void main(String[] args)throws Exception {
        check(AiProtocol.endpoint("https://relay.example/").equals("https://relay.example/chat"));
        check(AiProtocol.endpoint("https://relay.example/app/chat").equals("https://relay.example/app/chat"));
        check(AiProtocol.endpoint("https://relay.example:8443").equals("https://relay.example:8443/chat"));
        for(String bad:new String[]{"http://relay.example","https://user:pass@relay.example","https://relay.example/?secret=x","https://relay.example/#x","https://relay.example:99999","javascript:alert(1)","https://relay.example/%2e%2e/chat"})rejects(()->AiProtocol.endpoint(bad));
        check(AiProtocol.accessToken("012345678901234567890123").length()==24);
        rejects(()->AiProtocol.accessToken("short"));
        rejects(()->AiProtocol.accessToken("sk-proj-private-api-key-that-does-not-belong-here"));
        check(AiProtocol.question("  Build a team for Ayato.  ").equals("Build a team for Ayato."));
        rejects(()->AiProtocol.question("authkey=private"));
        rejects(()->AiProtocol.question(""));
        JSONObject context=AiProtocol.context("{\"uid\":\"800123456\",\"wishSummary\":{\"uid\":\"800123456\",\"total\":42,\"secret\":\"password\",\"banners\":[{\"key\":\"301\",\"title\":\"Character\",\"pity5\":30,\"known5\":false}]},\"enhancementPlan\":{\"kind\":\"character\",\"title\":\"Character upgrade\",\"mora\":20000,\"resources\":[{\"name\":\"Mora\",\"needed\":20000,\"owned\":1000,\"remaining\":19000,\"token\":\"secret\"}],\"notes\":[\"Baseline\",\"https://secret\"]}}");
        check(!context.toString().contains("uid"));
        check(!context.toString().contains("password"));
        check(!context.toString().contains("token"));
        check(context.getJSONObject("wishSummary").getInt("total")==42);
        check(context.getJSONObject("enhancementPlan").getJSONArray("notes").length()==1);
        JSONObject reply=AiProtocol.answer(new JSONObject().put("answer","Answer [1].").put("sources",new JSONArray()
            .put(new JSONObject().put("title","Official").put("url","https://genshin.hoyoverse.com/en/news").put("start",7).put("end",10))
            .put(new JSONObject().put("url","javascript:alert(1)"))
            .put(new JSONObject().put("url","https://example.com/?authkey=secret"))));
        check(reply.getJSONArray("sources").length()==1);
        check(reply.getJSONArray("sources").getJSONObject(0).getInt("start")==7);
        rejects(()->AiProtocol.answer(new JSONObject().put("answer","")));
        rejects(()->AiProtocol.answer(new JSONObject().put("answer",new JSONObject())));
        System.out.println("PASS: "+assertions+" native AI protocol assertions; no network or account used.");
    }
}
