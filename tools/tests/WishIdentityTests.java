package com.wishkeep.app;

/** Guard account-to-archive binding independently of any Android database. */
public final class WishIdentityTests {
    private static int passed;
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); passed++; }
    private static void reject(String selected, String saved, String returned, boolean records) {
        try { WishIdentity.verify(selected, saved, returned, records); throw new AssertionError("Cross-account response accepted"); }
        catch (IllegalArgumentException expected) { check(!expected.getMessage().contains("800123456"), "Safe fixed error"); }
    }
    private static void manual(String linked, String saved, String returned, boolean allowed) {
        try {
            WishIdentity.verifyManualLink(linked, saved, returned);
            check(allowed, "A pasted link must establish its own identity");
        } catch (IllegalArgumentException expected) {
            check(!allowed && !expected.getMessage().contains("800123456"), "Manual link identity rejection is safe");
        }
    }
    public static void main(String[] args) {
        String a = "800123456", b = "800654321";
        check(a.equals(WishIdentity.verify(a, "", a, true)), "First archive requires authenticated response identity");
        check(a.equals(WishIdentity.verify(a, a, a, true)), "Matching incremental account accepted");
        check(a.equals(WishIdentity.verify(a, "", "", false)), "Authenticated empty account bound without fabricated pulls");
        check(a.equals(WishIdentity.verify(a, a, "", false)), "Empty response retains authenticated selected account");
        reject(a, "", b, true); reject(a, a, b, true); reject(a, b, a, true);
        reject(a, b, "", false); reject(a, "", "", true); reject(a, a, "", true);
        reject(null, "", a, true); reject("", "", a, true); reject("invalid", "", a, true);
        reject(a, null, a, true); reject(a, "", null, true);
        manual("", "", "", true); manual(a, "", a, true); manual("", a, a, true); manual(a, a, a, true);
        manual(a, "", "", false); manual("", a, "", false); manual(a, a, "", false);
        manual(a, "", b, false); manual("", a, b, false); manual(a, b, a, false);
        manual(null, "", a, false); manual("", null, a, false); manual("", "", null, false);
        System.out.println("PASS: " + passed + " wish identity assertions. Synthetic account boundaries only.");
    }
}
