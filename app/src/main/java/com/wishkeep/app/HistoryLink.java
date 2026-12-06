package com.wishkeep.app;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Strictly validates user input and constructs only fixed HoYoverse API requests. */
public final class HistoryLink {
    private static final Set<String> ALLOWED_HOSTS = new HashSet<>(Arrays.asList(
            "public-operation-hk4e-sg.hoyoverse.com", "hk4e-api-os.hoyoverse.com", "hk4e-api-os.mihoyo.com",
            "gs.hoyoverse.com", "webstatic-sea.hoyoverse.com",
            "webstatic-sea.mihoyo.com", "webstatic.hoyoverse.com",
            "webstatic.mihoyo.com"));
    private final LinkedHashMap<String, String> auth;
    public final String region, lang;
    private static final String ENDPOINT =
            "https://public-operation-hk4e-sg.hoyoverse.com/gacha_info/api/getGachaLog";

    private HistoryLink(LinkedHashMap<String, String> auth, String region, String lang) {
        this.auth = auth; this.region = region; this.lang = lang;
    }

    public static HistoryLink parse(String input) {
        try {
            if (input == null || input.length() > 30000)
                throw new IllegalArgumentException();
            URI uri = new URI(input.trim());
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null ||
                    !ALLOWED_HOSTS.contains(host.toLowerCase(Locale.ROOT)) ||
                    uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443))
                throw new IllegalArgumentException();
            String path = uri.getPath() == null ? "" : uri.getPath();
            if (!path.endsWith("/gacha_info/api/getGachaLog") &&
                    !path.contains("/e20190909gacha")) throw new IllegalArgumentException();
            String raw = uri.getRawQuery();
            // Some official history webviews put the query after their hash route.
            if ((raw == null || !raw.contains("authkey=")) && uri.getRawFragment() != null) {
                String fragment = uri.getRawFragment();
                int q = fragment.indexOf('?');
                if (q >= 0) raw = fragment.substring(q + 1);
            }
            if (raw == null) throw new IllegalArgumentException();
            Map<String, String> query = new LinkedHashMap<>();
            for (String pair : raw.split("&")) {
                int split = pair.indexOf('=');
                if (split <= 0) continue;
                String key = URLDecoder.decode(pair.substring(0, split), "UTF-8");
                String value = URLDecoder.decode(pair.substring(split + 1), "UTF-8");
                if (query.containsKey(key)) throw new IllegalArgumentException();
                query.put(key, value);
            }
            String key = query.get("authkey");
            if (key == null || key.length() < 16 || key.length() > 20000 ||
                    key.indexOf('\r') >= 0 || key.indexOf('\n') >= 0 || key.indexOf('\0') >= 0)
                throw new IllegalArgumentException();
            if (!"webview_gacha".equals(query.getOrDefault("auth_appid", "webview_gacha")))
                throw new IllegalArgumentException();
            String region = query.getOrDefault("region", "");
            if (!region.isEmpty() && !region.matches("os_(usa|euro|asia|cht)"))
                throw new IllegalArgumentException();
            String gameBiz = query.getOrDefault("game_biz", "hk4e_global");
            if (!"hk4e_global".equals(gameBiz)) throw new IllegalArgumentException();
            String lang = query.getOrDefault("lang", "en");
            if (!lang.matches("[A-Za-z_-]{2,12}")) lang = "en";
            LinkedHashMap<String, String> auth = new LinkedHashMap<>();
            auth.put("authkey_ver", query.getOrDefault("authkey_ver", "1"));
            auth.put("sign_type", query.getOrDefault("sign_type", "2"));
            auth.put("auth_appid", "webview_gacha");
            auth.put("authkey", key);
            auth.put("lang", lang);
            auth.put("game_biz", "hk4e_global");
            if (!region.isEmpty()) auth.put("region", region);
            if (!auth.get("authkey_ver").matches("[0-9]{1,2}") ||
                    !auth.get("sign_type").matches("[0-9]{1,2}"))
                throw new IllegalArgumentException();
            return new HistoryLink(auth, region, lang);
        } catch (Exception e) {
            throw new IllegalArgumentException("Paste the complete HTTPS wish-history link from the global version of Genshin. A UID, HoYoLAB profile, or login link cannot import wishes.");
        }
    }

    public String requestUrl(String type, int page, String endId) {
        LinkedHashMap<String, String> params = new LinkedHashMap<>(auth);
        params.put("init_type", type);
        params.put("gacha_type", type);
        params.put("page", Integer.toString(page));
        params.put("size", "20");
        params.put("end_id", endId);
        return encode(params);
    }

    /** Contains credentials; may only be passed to the encrypted token vault. */
    public String canonicalSecret() { return encode(auth); }

    private static String encode(Map<String, String> params) {
        StringBuilder output = new StringBuilder(ENDPOINT).append('?');
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (output.charAt(output.length() - 1) != '?') output.append('&');
            output.append(urlEncode(entry.getKey()))
                    .append('=').append(urlEncode(entry.getValue()));
        }
        return output.toString();
    }

    private static String urlEncode(String value) {
        try { return URLEncoder.encode(value, "UTF-8"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }

    public Integer timezone() {
        switch (region) {
            case "os_usa": return -5;
            case "os_euro": return 1;
            case "os_asia": case "os_cht": return 8;
            default: return null;
        }
    }
}
