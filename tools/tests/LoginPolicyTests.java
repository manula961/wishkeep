package com.wishkeep.app;

/** Synthetic login boundary checks. No browser session or account is used. */
public final class LoginPolicyTests {
    private static int passed;
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); passed++; }
    private static void reject(String lab, String account) {
        try { LoginPolicy.mergeCookies(lab, account); throw new AssertionError("Conflicting session accepted"); }
        catch (IllegalArgumentException expected) { check(!expected.getMessage().contains("SECRET"), "Errors do not echo credentials"); }
    }
    public static void main(String[] args) {
        for (String address : new String[]{"https://www.hoyolab.com/home", "https://hoyolab.com/", "https://account.hoyoverse.com/", "https://account.hoyoverse.com/beta/login-platform", "https://act.hoyolab.com/ys/event/calculator-sea/", "https://www.hoyolab.com:443/"})
            check(LoginPolicy.allowedMainFrame(address), "Official sign-in route allowed");
        for (String address : new String[]{null, "", "http://www.hoyolab.com/", "https://www.hoyolab.com.evil.example/", "https://evil.example/?next=https://www.hoyolab.com", "https://www.hoyolab.com@evil.example/", "https://user@www.hoyolab.com/", "https://www.hoyolab.com:8443/", "file:///data/local/private", "javascript:alert(1)", "intent://login", "data:text/html,private", "https://evil.example/", "https://www.hoyolab.com/\nprivate"})
            check(!LoginPolicy.allowedMainFrame(address), "Untrusted main frame rejected");
        check(LoginPolicy.mergeCookies(null, null).isEmpty(), "No session remains unavailable");
        check(LoginPolicy.mergeCookies("_ga=tracking; login_ticket=DO_NOT_STORE", null).isEmpty(), "Unrelated cookie fields omitted");
        String basic = LoginPolicy.mergeCookies("ltuid_v2=111; ltoken_v2=TEST_SECRET; ltmid_v2=mid; _ga=tracking", null);
        check(basic.contains("ltoken_v2=TEST_SECRET") && !basic.contains("_ga"), "Only necessary account cookies survive");
        String trio = "account_id_v2=111; account_mid_v2=mid; cookie_token_v2=TEST_COOKIE";
        check(LoginPolicy.mergeCookies(trio, null).contains("cookie_token_v2=TEST_COOKIE"), "HoYoLAB wish-only trio retained");
        check(LoginPolicy.mergeCookies(null, trio).contains("cookie_token_v2=TEST_COOKIE"), "Explicit account-page trio retained");
        check(LoginPolicy.mergeCookies(basic, trio).contains("cookie_token_v2=TEST_COOKIE"), "Same-account session can add wish capability");
        String alternateBasic = "account_id_v2=111; ltoken_v2=TEST_SECRET; ltmid_v2=mid";
        check(LoginPolicy.mergeCookies(alternateBasic, null).contains("ltoken_v2=TEST_SECRET"), "Protocol-supported account_id_v2 basic session is not discarded");
        check(LoginPolicy.mergeCookies(alternateBasic, trio).contains("cookie_token_v2=TEST_COOKIE"), "Alternate basic identity can add same-account wish capability");
        check(!LoginPolicy.mergeCookies(alternateBasic, trio.replace("=111", "=222")).contains("cookie_token_v2"), "Alternate basic identity cannot merge another account's wish session");
        check(!LoginPolicy.mergeCookies(basic, trio.replace("=111", "=222")).contains("cookie_token_v2"), "Other account's stronger session never merged");
        check(LoginPolicy.mergeCookies("ltuid=111; ltoken=OLD_TEST", null).contains("ltoken=OLD_TEST"), "Coherent legacy basic session retained");
        reject("ltuid=111; ltoken=TEST_SECRET; " + trio.replace("=111", "=222"), null);
        reject("ltuid_v2=111; ltoken_v2=TEST_SECRET; account_id_v2=222", null);
        reject("ltuid_v2=111; ltoken_v2=TEST_SECRET\r\nX-Injected: value", null);
        reject("ltuid_v2=111; ltoken_v2=TEST_SECRET; ltoken_v2=OTHER_SECRET", null);
        reject("ltuid_v2=not-a-number; ltoken_v2=TEST_SECRET", null);
        reject("ltuid_v2=111; ltoken_v2=TEST SECRET", null);
        reject("ltuid_v2=111; ltoken_v2=\"TEST_SECRET\"", null);
        reject(basic, trio.replace("account_mid_v2=mid", "account_mid_v2=OTHER_MID"));
        reject("ltuid_v2=111; ltoken_v2=TEST,SECRET", null);
        reject("ltuid_v2=111; ltoken_v2=" + "A".repeat(8193), null);
        try {
            check(AccountProtocol.cookies(LoginPolicy.mergeCookies(basic, trio)).equals(LoginPolicy.mergeCookies(basic, trio)),
                "Visible sign-in returns a canonical session accepted by the account handoff");
        } catch (Exception invalid) { throw new AssertionError("Coherent session rejected by the account handoff", invalid); }
        check(LoginPolicy.allowedMainFrame("https://genshin.hoyoverse.com/en/gift"), "Exact official Genshin sign-in origin allowed");
        check(!LoginPolicy.allowedMainFrame("https://genshin.hoyoverse.com.evil.example/en/gift"), "Lookalike Genshin origin rejected");
        check(!LoginPolicy.allowedMainFrame("https://user@genshin.hoyoverse.com/en/gift"), "Genshin user-info origin rejected");
        check(LoginPolicy.mergeCookies(null, null, trio).contains("cookie_token_v2=TEST_COOKIE"), "Genshin-only coherent wish session retained");
        check(LoginPolicy.mergeCookies(null, null, basic + "; " + trio).contains("ltoken_v2=TEST_SECRET"), "Genshin-only session retains its basic companion access alongside wish access");
        check(LoginPolicy.mergeCookies(basic, null, trio).contains("ltoken_v2=TEST_SECRET"), "Adding Genshin wish access keeps basic same-account access");
        check(LoginPolicy.mergeCookies(basic, null, trio).contains("cookie_token_v2=TEST_COOKIE"), "Genshin same-account wish access is collected without a history URL");
        check(LoginPolicy.mergeCookies(basic, trio, trio.replace("TEST_COOKIE", "NEW_TEST_COOKIE")).contains("cookie_token_v2=NEW_TEST_COOKIE"), "Latest matching visible Genshin credential replaces older same-account wish token");
        check(LoginPolicy.mergeCookies(null, null, "_ga=tracking; login_ticket=IGNORE").isEmpty(), "Third-origin unrelated cookies are not stored");
        for (String bad : new String[]{trio.replace("=111", "=222"), trio.replace("=mid", "=OTHER"), trio + "; ltuid_v2=222", trio + "; cookie_token_v2=OTHER_SECRET"}) {
            try { LoginPolicy.mergeCookies(basic, null, bad); throw new AssertionError("Mixed third-origin session accepted"); }
            catch (IllegalArgumentException expected) { check(!expected.getMessage().contains("TEST_COOKIE") && !expected.getMessage().contains("TEST_SECRET"), "Third-origin conflict uses safe error"); }
        }
        System.out.println("PASS: " + passed + " login policy assertions. Synthetic origins and session values only.");
    }
}
