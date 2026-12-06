package com.wishkeep.app;

import org.json.JSONObject;

public final class JourneyVaultTests {
    private static int passed;
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); passed++; }
    private static String wallet(Object primogems, Object intertwined, Object acquaint, Object banner) throws Exception {
        return new JSONObject().put("primogems", primogems).put("intertwined", intertwined).put("acquaint", acquaint).put("banner", banner).toString();
    }
    private static void reject(String json, String name) throws Exception {
        try { JourneyVault.validate(json); throw new AssertionError("Accepted " + name); }
        catch (IllegalArgumentException expected) { passed++; }
    }
    public static void main(String[] args) throws Exception {
        JSONObject clean = JourneyVault.validate(wallet(159, 2, 7, "301"));
        check(clean.getLong("primogems") == 159, "Primogems preserved");
        check(clean.getLong("intertwined") == 2, "Intertwined Fates preserved");
        check(clean.getLong("acquaint") == 7, "Acquaint Fates preserved separately");
        for (String pool : new String[]{"301", "302", "200", "500"}) check(pool.equals(JourneyVault.validate(wallet(0,0,0,pool)).getString("banner")), "Allowed pool");
        check(JourneyVault.validate(wallet(999999999,999999,999999,"200")).getLong("primogems") == 999999999, "Inclusive maxima");
        check(JourneyVault.validate(new JSONObject(wallet(10,1,2,"301")).put("uid","secret").put("authkey","private").put("updatedAt",999).toString()).length() == 4, "Unknown fields are discarded");
        reject(wallet(-1,0,0,"301"), "negative balance");
        reject(wallet(1.5,0,0,"301"), "fractional balance");
        reject(wallet("160",0,0,"301"), "string balance");
        reject(wallet(true,0,0,"301"), "boolean balance");
        reject(wallet(1000000000,0,0,"301"), "Primogem overflow");
        reject(wallet(0,1000000,0,"301"), "Intertwined overflow");
        reject(wallet(0,0,1000000,"301"), "Acquaint overflow");
        reject(wallet(0,0,0,"100"), "discounted Beginners pool");
        reject(wallet(0,0,0,"400"), "unmerged character pool");
        reject(wallet(0,0,0,301), "numeric pool");
        reject("{}", "missing fields");
        reject("not json", "invalid JSON");
        reject(null, "missing request");
        reject(new String(new char[2049]).replace('\0','x'), "oversize request");
        reject("{\"primogems\":1e999,\"intertwined\":0,\"acquaint\":0,\"banner\":\"301\"}", "nonfinite balance");
        System.out.println("PASS: " + passed + " manual-wallet boundary assertions.");
    }
}
