package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Shared input/output boundaries. Intentionally has no access to the wish token or game UID. */
public final class AiProtocol {
    // Matches the relay's reply budget, which includes citations and UTF-8 text.
    public static final int MAX_RESPONSE_BYTES = 128 * 1024;
    private AiProtocol() { }
    public static String endpoint(String input) {
        try {
            if (input == null || input.length() > 2048) throw new Exception();
            URI uri = new URI(input.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getPort() == 0 || uri.getPort() > 65535) throw new Exception();
            String path = uri.getPath() == null ? "" : uri.getPath();
            while (path.endsWith("/")) path = path.substring(0,path.length()-1);
            if (!path.endsWith("/chat")) path += "/chat";
            if (path.contains("..") || path.contains("\\")) throw new Exception();
            return new URI("https",null,uri.getHost().toLowerCase(Locale.ROOT),uri.getPort(),path,null,null).toASCIIString();
        } catch (Exception failure) { throw new IllegalArgumentException("Enter the HTTPS address of your private AI relay, without a query, fragment, or password in the URL."); }
    }
    public static String accessToken(String token) {
        if (token == null || !token.matches("[A-Za-z0-9._~-]{24,256}") || token.startsWith("sk-"))
            throw new IllegalArgumentException("Use the private relay access token (24–256 letters, digits, dots, dashes, underscores or tildes), not a provider API key.");
        return token;
    }
    public static String question(String text) {
        if (text == null || text.trim().isEmpty() || text.length() > 4000)
            throw new IllegalArgumentException("Write a question of 1–4,000 characters.");
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("authkey=") || lower.contains("authkey%3d") || lower.contains("sk-proj-"))
            throw new IllegalArgumentException("Keep history links and API keys private. Ask your question without including a credential.");
        return text.trim();
    }
    public static JSONObject context(String json) throws Exception {
        if (json == null || json.trim().isEmpty()) return new JSONObject();
        if (json.length() > 16384) throw new IllegalArgumentException("The optional context is too large. Send a smaller enhancement plan.");
        JSONObject supplied = new JSONObject(json), result = new JSONObject();
        JSONObject wish = supplied.optJSONObject("wishSummary");
        if (wish != null) {
            JSONObject clean = new JSONObject();
            for (String key : new String[]{"total","fiveStars","fourStars","lastSync"}) number(wish, clean, key);
            clean.put("historyMayHaveGaps", wish.optBoolean("historyMayHaveGaps", false));
            JSONArray rows = wish.optJSONArray("banners"), banners = new JSONArray();
            if (rows != null) for (int i=0; i<Math.min(rows.length(),12); i++) {
                JSONObject row = rows.optJSONObject(i); if (row == null) continue;
                JSONObject b = new JSONObject();
                for (String key : new String[]{"key","title"}) text(row,b,key,80);
                for (String key : new String[]{"total","pity5","pity4","cap5","fiveStars","fourStars"}) number(row,b,key);
                b.put("known5", row.optBoolean("known5",false)); b.put("known4", row.optBoolean("known4",false)); banners.put(b);
            }
            clean.put("banners",banners); result.put("wishSummary",clean);
        }
        JSONObject plan = supplied.optJSONObject("enhancementPlan");
        if (plan != null) {
            JSONObject clean = new JSONObject();
            for (String key : new String[]{"kind","title"}) text(plan,clean,key,160);
            for (String key : new String[]{"fromLevel","toLevel","exp","mora","remainingExp","remainingMora"}) number(plan,clean,key);
            JSONArray rows = plan.optJSONArray("resources"), resources = new JSONArray();
            if (rows != null) for (int i=0; i<Math.min(rows.length(),32); i++) {
                JSONObject row = rows.optJSONObject(i); if (row == null) continue;
                JSONObject resource = new JSONObject();
                text(row,resource,"name",160); text(row,resource,"key",80);
                for (String key : new String[]{"needed","owned","remaining"}) number(row,resource,key);
                resources.put(resource);
            }
            JSONArray notes = plan.optJSONArray("notes"), cleanNotes = new JSONArray();
            if (notes != null) for(int i=0;i<Math.min(notes.length(),6);i++) {
                String value=notes.optString(i,""); if(value.length()<=300 && !sensitive(value)) cleanNotes.put(value);
            }
            clean.put("resources",resources); clean.put("notes",cleanNotes); result.put("enhancementPlan",clean);
        }
        return result;
    }
    private static boolean sensitive(String text) {
        String lower=text.toLowerCase(Locale.ROOT);
        return lower.contains("authkey") || lower.contains("sk-proj-") || lower.contains("https://") || lower.contains("bearer ");
    }
    private static void text(JSONObject from, JSONObject to, String key, int maximum) throws Exception {
        Object item=from.opt(key); if (!(item instanceof String)) return;
        String value=(String)item;
        if (value.length()<=maximum && !sensitive(value)) to.put(key,value);
    }
    private static void number(JSONObject from, JSONObject to, String key) throws Exception {
        Object value=from.opt(key); if (!(value instanceof Number)) return;
        double n=((Number)value).doubleValue();
        if (!Double.isNaN(n) && !Double.isInfinite(n) && n>=0 && n<=9007199254740991L && n==Math.floor(n)) to.put(key,((Number)value).longValue());
    }
    public static JSONObject decodeAnswer(byte[] body) throws Exception {
        if (body == null || body.length == 0 || body.length > MAX_RESPONSE_BYTES)
            throw new IllegalArgumentException("The AI service returned too much or no data. Try a shorter question.");
        try {
            String json = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString();
            return answer(new JSONObject(json));
        } catch (IllegalArgumentException failure) { throw failure; }
        catch (Exception failure) {
            throw new IllegalArgumentException("The AI service returned an unsupported answer. Try again or check the relay configuration.");
        }
    }
    public static JSONObject answer(JSONObject body) throws Exception {
        Object value=body.opt("answer");
        if (!(value instanceof String) || ((String)value).trim().isEmpty() || ((String)value).length()>12000)
            throw new IllegalArgumentException("The AI service returned an unsupported answer. Try again or check the relay configuration.");
        String answer=(String)value;
        JSONObject result=new JSONObject().put("role","assistant").put("text",answer);
        JSONArray sources=body.optJSONArray("sources"), clean=new JSONArray();
        if(sources!=null) for(int i=0;i<Math.min(sources.length(),12);i++) {
            JSONObject row=sources.optJSONObject(i); if(row==null)continue;
            String url=row.optString("url","");
            try {
                URI uri=new URI(url);
                if(url.length()>2048 || !"https".equals(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null || sensitiveUrl(url))continue;
                String title=row.optString("title",uri.getHost()); if(title.length()>240)title=title.substring(0,240);
                JSONObject source=new JSONObject().put("title",title).put("url",url);
                int start=row.optInt("start",-1), end=row.optInt("end",-1);
                if(start>=0 && end>start && end<=answer.length()) source.put("start",start).put("end",end);
                clean.put(source);
            } catch(Exception ignored) { }
        }
        return result.put("sources",clean);
    }
    private static boolean sensitiveUrl(String url) {
        String lower=url.toLowerCase(Locale.ROOT); return lower.contains("authkey") || lower.contains("access_token") || lower.contains("api_key");
    }
}
