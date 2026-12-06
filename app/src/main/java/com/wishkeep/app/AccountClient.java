package com.wishkeep.app;

import org.json.JSONArray;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/** Fixed read-only HoYoLAB requests. No supplied URL, redirects, remote scripts, or settings writes. */
final class AccountClient {
    private static final String ROLES = "https://api-os-takumi.mihoyo.com/binding/api/getUserGameRolesByCookie";
    private static final String RECORD = "https://sg-public-api.hoyolab.com/event/game_record/genshin/api/";
    private static final String CALCULATOR = "https://sg-public-api.hoyolab.com/event/e20200928calculate/";
    private static final String AUTHKEY = "https://api-account-os.hoyoverse.com/binding/api/genAuthKeyByCookieToken";
    private final String cookies;
    private volatile HttpsURLConnection active;
    private volatile boolean cancelled;
    private final SecureRandom random = new SecureRandom();
    private long deadline = System.currentTimeMillis() + 120000;
    AccountClient(String cookies) throws Exception { this.cookies = AccountProtocol.cookies(cookies); }
    void cancel() { cancelled = true; HttpsURLConnection c = active; if (c != null) c.disconnect(); }
    private void check() throws Exception {
        if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException();
        if (System.currentTimeMillis() > deadline) throw new AccountProtocol.Problem("error", "HoYoLAB took too long to respond. Saved account data has been retained.");
    }
    JSONArray roles() throws Exception { return AccountProtocol.roles(request(ROLES, "GET", null, true, false)); }
    JSONObject notes(JSONObject role) throws Exception {
        JSONObject raw = request(RECORD + "dailyNote?" + recordQuery(role), "GET", null, true, false);
        return AccountProtocol.notes(raw, System.currentTimeMillis());
    }
    JSONArray characters(JSONObject role) throws Exception {
        JSONObject body = recordBody(role);
        JSONObject listed = request(RECORD + "character/list", "POST", body, true, false);
        JSONArray base = AccountProtocol.characters(listed);
        if (base.length() == 0) return base;
        JSONArray result = new JSONArray();
        // Fixed small batches bound response size and avoid sending an unbounded roster in one request.
        for (int start = 0; start < base.length(); start += 20) {
            check(); JSONArray ids = new JSONArray();
            for (int i = start; i < Math.min(base.length(), start + 20); i++) ids.put(Long.parseLong(base.getJSONObject(i).getString("id")));
            JSONObject payload = recordBody(role).put("character_ids", ids);
            JSONArray detailed = AccountProtocol.characters(request(RECORD + "character/detail", "POST", payload, true, false));
            if (detailed.length() != ids.length()) throw AccountProtocol.invalid();
            java.util.Set<String> wanted = new java.util.HashSet<>();
            for (int i = 0; i < ids.length(); i++) wanted.add(String.valueOf(ids.get(i)));
            for (int i = 0; i < detailed.length(); i++) {
                JSONObject row = detailed.getJSONObject(i);
                if (!wanted.remove(row.getString("id"))) throw AccountProtocol.invalid();
                result.put(row);
            }
            if (!wanted.isEmpty()) throw AccountProtocol.invalid();
        }
        return result;
    }
    JSONArray calculatorRoster(JSONObject role) throws Exception {
        JSONArray result = new JSONArray(); java.util.Set<String> seen = new java.util.HashSet<>();
        for (int page = 1; page <= 3; page++) {
            JSONObject body = new JSONObject().put("page", page).put("size", 200).put("uid", role.getString("uid"))
                .put("region", role.getString("region")).put("lang", "en-us")
                .put("element_attr_ids", new JSONArray()).put("weapon_cat_ids", new JSONArray());
            JSONObject response = request(CALCULATOR + "v1/sync/avatar/list", "POST", body, false, false);
            JSONArray rows = response.optJSONArray("list"); if (rows == null || rows.length() > 200) throw AccountProtocol.invalid();
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i); String id = AccountProtocol.id(row.get("id"));
                if (!seen.add(id) || seen.size() > 400) throw AccountProtocol.invalid();
                result.put(row);
            }
            if (rows.length() == 0 || (response.has("total") && result.length() >= AccountProtocol.number(response.get("total"), 0, 400))) return result;
            if (rows.length() < 200) return result;
        }
        throw AccountProtocol.invalid();
    }
    JSONObject calculatorDetail(JSONObject role, String id) throws Exception {
        AccountProtocol.id(id);
        return request(CALCULATOR + "v1/sync/avatar/detail?avatar_id=" + id + "&uid=" + role.getString("uid")
            + "&region=" + role.getString("region") + "&lang=en-us", "GET", null, false, false);
    }
    JSONObject calculate(JSONObject role, JSONObject item) throws Exception {
        JSONObject payload = new JSONObject().put("items", new JSONArray().put(item)).put("uid", role.getString("uid"))
            .put("region", role.getString("region")).put("lang", "en-us");
        return request(CALCULATOR + "v3/batch_compute", "POST", payload, false, false);
    }
    String wishUrl(JSONObject role) throws Exception {
        if (!AccountProtocol.hasWishAccess(cookies)) throw new AccountProtocol.Problem("unavailable", "This sign-in did not supply wish-history access. Complete the additional official sign-in or use a game history link.");
        JSONObject payload = new JSONObject().put("game_uid", role.getString("uid")).put("region", role.getString("region"))
            .put("game_biz", "hk4e_global").put("auth_appid", "webview_gacha");
        return AccountProtocol.wishUrl(request(AUTHKEY, "POST", payload, false, true), role);
    }
    private JSONObject recordBody(JSONObject role) throws Exception {
        if (!AccountProtocol.validRegion(role.getString("region"))) throw AccountProtocol.invalid();
        return new JSONObject().put("role_id", Long.parseLong(AccountProtocol.uid(role.get("uid")))).put("server", role.getString("region"));
    }
    private String recordQuery(JSONObject role) throws Exception {
        recordBody(role); return "role_id=" + role.getString("uid") + "&server=" + role.getString("region");
    }
    private JSONObject request(String address, String method, JSONObject body, boolean ds, boolean wishOnly) throws Exception {
        check();
        // Addresses are built only by the methods above. This assertion prevents accidental broadening later.
        if (!(address.equals(ROLES) || address.equals(AUTHKEY) || address.startsWith(RECORD) || address.startsWith(CALCULATOR))) throw AccountProtocol.invalid();
        HttpsURLConnection connection = null;
        try {
            connection = (HttpsURLConnection) new URL(address).openConnection(); active = connection;
            check(); connection.setRequestMethod(method); connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000); connection.setReadTimeout(20000); connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            connection.setRequestProperty("User-Agent", "Wishkeep/1.2 Android Account Companion");
            connection.setRequestProperty("Referer", "https://act.hoyolab.com/");
            connection.setRequestProperty("Cookie", wishOnly ? AccountProtocol.wishCookies(cookies) : cookies);
            if (ds) {
                String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ", nonce = "";
                for (int i = 0; i < 6; i++) nonce += alphabet.charAt(random.nextInt(alphabet.length()));
                connection.setRequestProperty("DS", AccountProtocol.ds(System.currentTimeMillis() / 1000, nonce));
                connection.setRequestProperty("x-rpc-app_version", "1.5.0"); connection.setRequestProperty("x-rpc-client_type", "5");
                connection.setRequestProperty("x-rpc-language", "en-us"); connection.setRequestProperty("x-rpc-lang", "en-us");
            }
            if (body != null) {
                byte[] encoded = body.toString().getBytes(StandardCharsets.UTF_8); if (encoded.length > 65536) throw AccountProtocol.invalid();
                connection.setDoOutput(true); connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(encoded.length);
                try (OutputStream output = connection.getOutputStream()) { output.write(encoded); }
            }
            check(); int code = connection.getResponseCode();
            if (code == 401 || code == 403) throw new AccountProtocol.Problem("blocked", "HoYoLAB rejected this request. Reopen the official page to check your sign-in and verification requirements.");
            if (code == 429) throw new AccountProtocol.Problem("blocked", "HoYoLAB is limiting requests. Wait before refreshing again.");
            if (code >= 300 && code < 400) throw new AccountProtocol.Problem("error", "HoYoLAB redirected this request. Update Wishkeep before reconnecting.");
            if (code != 200) throw new AccountProtocol.Problem("error", "HoYoLAB is unavailable. Try refreshing later.");
            if (connection.getContentLengthLong() > AccountProtocol.MAX_RESPONSE_BYTES) throw AccountProtocol.invalid();
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192]; int count;
                while ((count = input.read(buffer)) != -1) {
                    check(); if (bytes.size() + count > AccountProtocol.MAX_RESPONSE_BYTES) throw AccountProtocol.invalid();
                    bytes.write(buffer, 0, count);
                }
            }
            check(); return AccountProtocol.response(new JSONObject(new String(bytes.toByteArray(), StandardCharsets.UTF_8)));
        } finally { if (connection != null) connection.disconnect(); if (active == connection) active = null; }
    }
}
