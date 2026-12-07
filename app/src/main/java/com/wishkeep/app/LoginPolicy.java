package com.wishkeep.app;

import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pure boundaries for the visible, first-party login page. No password or token logging. */
public final class LoginPolicy {
    private static final List<String> HOSTS = Arrays.asList("www.hoyolab.com", "hoyolab.com", "account.hoyolab.com",
            "account.hoyoverse.com", "act.hoyolab.com", "sdk.hoyoverse.com", "genshin.hoyoverse.com");
    private static final List<String> KEYS = Arrays.asList("ltuid", "ltoken", "ltuid_v2", "ltoken_v2", "ltmid_v2",
            "account_id", "cookie_token", "account_id_v2", "account_mid_v2", "cookie_token_v2");
    private LoginPolicy() { }

    public static boolean allowedMainFrame(String address) {
        if (address == null || address.length() > 8192) return false;
        try {
            URI uri = new URI(address);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443) && uri.getHost() != null
                    && HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT));
        } catch (Exception invalid) { return false; }
    }

    private static Map<String, String> read(String header) {
        Map<String, String> result = new LinkedHashMap<>();
        if (header == null || header.isEmpty()) return result;
        if (header.length() > 32768 || header.indexOf('\r') >= 0 || header.indexOf('\n') >= 0)
            throw new IllegalArgumentException("The sign-in session is not valid. Sign in again.");
        for (String pair : header.split(";")) {
            int split = pair.indexOf('=');
            if (split < 1) continue;
            String name = pair.substring(0, split).trim();
            if (!KEYS.contains(name)) continue;
            String value = pair.substring(split + 1).trim();
            if (value.isEmpty() || value.length() > 16384) continue;
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c < 0x21 || c > 0x7e || c == '"' || c == '\\')
                    throw new IllegalArgumentException("The sign-in session is not valid. Sign in again.");
            }
            if (result.containsKey(name) && !result.get(name).equals(value))
                throw new IllegalArgumentException("More than one sign-in session was found. Close this page and try again.");
            result.put(name, value);
        }
        return result;
    }

    public static String mergeCookies(String hoyolabHeader, String accountHeader) {
        Map<String, String> lab = read(hoyolabHeader), account = read(accountHeader);
        Map<String, String> chosen = new LinkedHashMap<>(hasBasic(lab) || hasTrio(lab) ? lab : account);
        // Never combine a stronger token trio with a different account's basic session.
        String basicId = chosen.get("ltuid_v2");
        if (basicId == null) basicId = chosen.get("account_id_v2");
        if (basicId == null) basicId = chosen.get("ltuid");
        if (!hasTrio(chosen) && hasTrio(account) && basicId != null && basicId.equals(account.get("account_id_v2"))) {
            for (String key : Arrays.asList("account_id_v2", "account_mid_v2", "cookie_token_v2"))
                chosen.put(key, account.get(key));
        }
        if (!hasBasic(chosen) && !hasTrio(chosen)) return "";
        String identity = null;
        for (String key : Arrays.asList("ltuid", "ltuid_v2", "account_id", "account_id_v2")) if (chosen.containsKey(key)) {
            String value = chosen.get(key);
            if (!value.matches("[0-9]{1,20}") || identity != null && !identity.equals(value))
                throw new IllegalArgumentException("The pages contain different account sessions. Close this page and sign in to the same account again.");
            identity = value;
        }
        StringBuilder header = new StringBuilder();
        for (String key : KEYS) if (chosen.containsKey(key)) {
            if (header.length() > 0) header.append("; ");
            header.append(key).append('=').append(chosen.get(key));
        }
        if (header.length() > 32768) throw new IllegalArgumentException("The sign-in session is too large. Sign in again.");
        try {
            // Apply the same identity, size and token rules as the account handoff before
            // allowing its visible page to close. A rejected session stays available to fix.
            return AccountProtocol.cookies(header.toString());
        } catch (Exception invalid) {
            throw new IllegalArgumentException("The official sign-in session is not valid or contains conflicting accounts. Sign in to the same account again.");
        }
    }

    /** Three visible official origins may contribute only a coherent, same-account session. */
    public static String mergeCookies(String hoyolabHeader, String accountHeader, String genshinHeader) {
        String merged = mergeCookies(hoyolabHeader, accountHeader);
        Map<String, String> existing = read(merged), genshin = read(genshinHeader);
        if (existing.isEmpty()) return mergeCookies(genshinHeader, null);
        if (hasBasic(existing) || hasTrio(existing)) {
            String first = identity(existing), second = identity(genshin);
            if (second != null && first != null && !first.equals(second))
                throw new IllegalArgumentException("The official pages are signed in to different accounts. Sign in to the same account before connecting wishes.");
            String firstMid = existing.containsKey("ltmid_v2") ? existing.get("ltmid_v2") : existing.get("account_mid_v2");
            String secondMid = genshin.containsKey("account_mid_v2") ? genshin.get("account_mid_v2") : genshin.get("ltmid_v2");
            if (firstMid != null && secondMid != null && !firstMid.equals(secondMid))
                throw new IllegalArgumentException("The official sign-in sessions do not match. Close this page and sign in to the same account again.");
        }
        // Retain a valid basic session while preferring the newest matching Genshin wish credential.
        if (hasTrio(genshin) && identity(genshin).equals(identity(existing))) {
            for (String key : Arrays.asList("account_id_v2", "account_mid_v2", "cookie_token_v2")) existing.put(key, genshin.get(key));
            StringBuilder result = new StringBuilder();
            for (String key : KEYS) if (existing.containsKey(key)) { if (result.length() > 0) result.append("; "); result.append(key).append('=').append(existing.get(key)); }
            return mergeCookies(result.toString(), null);
        }
        return mergeCookies(merged, genshinHeader);
    }

    private static String identity(Map<String, String> cookies) {
        String identity = null;
        for (String key : Arrays.asList("ltuid", "ltuid_v2", "account_id", "account_id_v2")) if (cookies.containsKey(key)) {
            String value = cookies.get(key);
            if (!value.matches("[0-9]{1,20}") || identity != null && !identity.equals(value))
                throw new IllegalArgumentException("The official pages contain conflicting account identities. Sign in again.");
            identity = value;
        }
        return identity;
    }

    private static boolean hasBasic(Map<String, String> cookies) {
        return cookies.containsKey("ltoken_v2") && (cookies.containsKey("ltuid_v2") || cookies.containsKey("account_id_v2"))
                || cookies.containsKey("ltoken") && cookies.containsKey("ltuid");
    }
    private static boolean hasTrio(Map<String, String> cookies) {
        return cookies.containsKey("cookie_token_v2") && cookies.containsKey("account_mid_v2")
                && cookies.containsKey("account_id_v2");
    }
}
