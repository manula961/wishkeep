package com.wishkeep.app;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;

/** Opt-in conversation controller. No direct access to the game's credential or wish database. */
public final class AiController {
    public interface Observer { void onAiState(String json); }
    private static AiController instance;
    private final AiVault vault;
    private final Object lock=new Object();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    private final Set<Observer> observers=new CopyOnWriteArraySet<>();
    private String endpoint="", token="", error="";
    private JSONArray messages=new JSONArray();
    private boolean busy, loaded;
    private long generation;
    private volatile HttpsURLConnection activeConnection;

    public static synchronized AiController get(Context context) {
        if(instance==null)instance=new AiController(context.getApplicationContext());
        return instance;
    }
    private AiController(Context context) {
        vault=new AiVault(context);
        worker.execute(() -> {
            synchronized(lock) {
                try {
                    String config=vault.read("configuration");
                    if(config!=null) {
                        JSONObject data=new JSONObject(config);
                        endpoint=AiProtocol.endpoint(data.getString("endpoint"));
                        token=AiProtocol.accessToken(data.getString("token"));
                    }
                    String chat=vault.read("conversation");
                    if(chat!=null)messages=trimMessages(new JSONArray(chat));
                } catch(Exception failure) { error="Saved assistant data could not be read. Reconnect the assistant or clear its chat."; }
                loaded=true;
            }
            publish();
        });
    }
    public String state() {
        synchronized(lock) {
            try { return new JSONObject().put("configured",!endpoint.isEmpty()&&!token.isEmpty())
                .put("endpoint",endpoint).put("hasAccessToken",!token.isEmpty()).put("busy",busy||!loaded)
                .put("messages",messages).put("error",error).toString(); }
            catch(Exception ignored) { return "{\"configured\":false,\"busy\":false,\"messages\":[],\"error\":\"Assistant state is unavailable.\"}"; }
        }
    }
    public void observe(Observer observer) {
        observers.add(observer);
        main.post(() -> { if(observers.contains(observer))observer.onAiState(state()); });
    }
    public void remove(Observer observer) { observers.remove(observer); }
    private void publish() {
        // Read at delivery time: a queued callback must never restore a cleared conversation.
        main.post(() -> { String json=state(); for(Observer observer:observers)observer.onAiState(json); });
    }
    private void fail(String message) { synchronized(lock){error=message;} publish(); }
    public void saveSettings(String newEndpoint, String newToken) {
        try {
            String normalized=AiProtocol.endpoint(newEndpoint);
            synchronized(lock) {
                if(!loaded||busy)throw new IllegalArgumentException("Wait for the current assistant operation to finish.");
                String chosen=(newToken==null||newToken.trim().isEmpty())&&normalized.equals(endpoint)?token:AiProtocol.accessToken(newToken==null?null:newToken.trim());
                if(chosen.isEmpty())throw new IllegalArgumentException("Enter your private relay access token to connect.");
                vault.write("configuration",new JSONObject().put("endpoint",normalized).put("token",chosen).toString());
                endpoint=normalized;token=chosen;error="";
            }
            publish();
        } catch(Exception failure) { fail(safeMessage(failure,"The assistant settings could not be saved.")); }
    }
    public void send(String rawQuestion, String rawContext) {
        final String destination, access, payload;
        final long requestGeneration;
        try {
            String question=AiProtocol.question(rawQuestion);
            JSONObject context=AiProtocol.context(rawContext);
            synchronized(lock) {
                if(!loaded||busy)throw new IllegalArgumentException("Wait for the current assistant answer to finish.");
                if(endpoint.isEmpty()||token.isEmpty())throw new IllegalArgumentException("Connect your AI relay in assistant settings before asking a question.");
                JSONArray updated=new JSONArray(messages.toString());
                updated.put(new JSONObject().put("role","user").put("text",question).put("sources",new JSONArray()));
                updated=trimMessages(updated);
                JSONArray requestMessages=new JSONArray();
                int start=Math.max(0,updated.length()-12);
                // Begin at a user turn, so a truncated assistant reply is never sent alone.
                while(start<updated.length()&&!"user".equals(updated.getJSONObject(start).optString("role")))start++;
                for(int i=start;i<updated.length();i++) {
                    JSONObject row=updated.getJSONObject(i);
                    requestMessages.put(new JSONObject().put("role",row.getString("role")).put("content",row.getString("text")));
                }
                String encoded=new JSONObject().put("messages",requestMessages).put("context",context).toString();
                // A character budget alone is insufficient for multilingual UTF-8 conversations.
                while(encoded.getBytes(StandardCharsets.UTF_8).length>65536 && requestMessages.length()>1) {
                    requestMessages.remove(0);
                    while(requestMessages.length()>1 && !"user".equals(requestMessages.getJSONObject(0).optString("role")))requestMessages.remove(0);
                    encoded=new JSONObject().put("messages",requestMessages).put("context",context).toString();
                }
                if(encoded.getBytes(StandardCharsets.UTF_8).length>65536)throw new IllegalArgumentException("This question and its context are too large. Send a shorter question or remove the optional context.");
                payload=encoded;
                vault.write("conversation",updated.toString());
                messages=updated;error="";busy=true;
                requestGeneration=++generation;
                destination=endpoint;access=token;
            }
            publish();
            worker.execute(() -> request(requestGeneration,destination,access,payload));
        } catch(Exception failure) { fail(safeMessage(failure,"The assistant could not start this question.")); }
    }
    private void request(long requestGeneration,String destination,String access,String payload) {
        HttpsURLConnection connection=null;
        ScheduledFuture<?> deadline=null;
        try {
            synchronized(lock) { if(requestGeneration!=generation)return; }
            connection=(HttpsURLConnection)new URL(destination).openConnection();
            synchronized(lock) { if(requestGeneration!=generation){connection.disconnect();return;}activeConnection=connection; }
            deadline=timer.schedule(() -> timeout(requestGeneration),85,TimeUnit.SECONDS);
            connection.setRequestMethod("POST");connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);connection.setReadTimeout(75000);
            connection.setUseCaches(false);connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            connection.setRequestProperty("Accept","application/json");
            connection.setRequestProperty("Authorization","Bearer "+access);
            connection.setRequestProperty("User-Agent","Wishkeep/"+BuildConfig.VERSION_NAME+" Android");
            byte[] request=payload.getBytes(StandardCharsets.UTF_8);
            if(request.length>65536)throw new IllegalArgumentException("This conversation is too long. Clear the chat and ask again.");
            connection.setFixedLengthStreamingMode(request.length);
            try(OutputStream output=connection.getOutputStream()){output.write(request);}
            int code=connection.getResponseCode();
            if(code==401||code==403)throw new IllegalArgumentException("The AI relay rejected the access token. Check assistant settings.");
            if(code==429)throw new IllegalArgumentException("The assistant is at its request limit. Wait before asking again.");
            if(code==503)throw new IllegalArgumentException("The AI relay is not ready. Its owner needs to configure the model service.");
            if(code>=300&&code<400)throw new IllegalArgumentException("The AI relay redirected the request. Use its final HTTPS address to protect the access token.");
            if(code!=200)throw new IllegalArgumentException("The AI service could not finish the answer. Check its configuration or try again later.");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream input=connection.getInputStream()) {
                byte[] buffer=new byte[4096];int count;
                while((count=input.read(buffer))!=-1) {
                    synchronized(lock){if(requestGeneration!=generation)return;}
                    if(bytes.size()+count>65536)throw new IllegalArgumentException("The AI service returned too much data. Try a shorter question.");
                    bytes.write(buffer,0,count);
                }
            }
            JSONObject answer=AiProtocol.answer(new JSONObject(new String(bytes.toByteArray(),StandardCharsets.UTF_8)));
            synchronized(lock) {
                if(requestGeneration!=generation)return;
                JSONArray updated=new JSONArray(messages.toString()); updated.put(answer); updated=trimMessages(updated);
                vault.write("conversation",updated.toString()); messages=updated; error="";
            }
        } catch(SocketTimeoutException timeout) { finishError(requestGeneration,"The AI service took too long. Try again with a shorter question."); }
        catch(IllegalArgumentException invalid) { finishError(requestGeneration,safeMessage(invalid,"The assistant response was not supported.")); }
        catch(Exception failure) { finishError(requestGeneration,"Unable to complete the AI request. Check the internet connection and relay configuration."); }
        finally {
            if(deadline!=null)deadline.cancel(false);
            if(connection!=null)connection.disconnect();
            synchronized(lock) { if(requestGeneration==generation){activeConnection=null;busy=false;} }
            publish();
        }
    }
    private void timeout(long requestGeneration) {
        HttpsURLConnection cancel;
        synchronized(lock) {
            if(requestGeneration!=generation)return;
            generation++;busy=false;error="The AI service took too long. Try again with a shorter question.";
            cancel=activeConnection;activeConnection=null;
        }
        if(cancel!=null)cancel.disconnect();publish();
    }
    private void finishError(long requestGeneration,String message) { synchronized(lock){if(requestGeneration==generation)error=message;} }
    public void clearChat() {
        HttpsURLConnection cancel;
        try {
            synchronized(lock) {
                vault.clear("conversation");generation++;busy=false;messages=new JSONArray();error="";
                cancel=activeConnection;activeConnection=null;
            }
            if(cancel!=null)cancel.disconnect();publish();
        } catch(Exception failure) { fail(safeMessage(failure,"The chat could not be cleared.")); }
    }
    public void disconnect() {
        HttpsURLConnection cancel;
        try {
            synchronized(lock) {
                vault.clear("configuration");generation++;busy=false;endpoint="";token="";error="";
                cancel=activeConnection;activeConnection=null;
            }
            if(cancel!=null)cancel.disconnect();publish();
        } catch(Exception failure) { fail(safeMessage(failure,"The assistant could not be disconnected.")); }
    }
    private static JSONArray trimMessages(JSONArray source) throws Exception {
        JSONArray result=new JSONArray();int characters=0;
        int start=Math.max(0,source.length()-20);
        for(int i=source.length()-1;i>=start;i--) {
            JSONObject row=source.optJSONObject(i);
            if(row==null)continue;
            characters+=row.optString("text","").length();
            if(characters>24000){start=i+1;break;}
        }
        for(int i=start;i<source.length();i++) {
            JSONObject row=source.optJSONObject(i);if(row==null)continue;
            String role=row.optString("role","");
            if("user".equals(role))result.put(new JSONObject().put("role","user").put("text",AiProtocol.question(row.optString("text",""))).put("sources",new JSONArray()));
            else if("assistant".equals(role))result.put(AiProtocol.answer(new JSONObject().put("answer",row.optString("text","")).put("sources",row.optJSONArray("sources"))));
        }
        return result;
    }
    private static String safeMessage(Exception failure,String fallback) {
        // JSON parsers and network libraries may put raw input into exception messages.
        if(!(failure instanceof IllegalArgumentException))return fallback;
        String message=failure.getMessage();
        if(message==null||message.length()>350||message.contains("https://")||message.contains("authkey")||message.contains("Bearer "))return fallback;
        return message;
    }
}
