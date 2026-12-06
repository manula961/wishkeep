package com.wishkeep.app;

/** Identity gate before a linked-account history response can change the local archive. */
public final class WishIdentity {
    private WishIdentity() { }
    /** A pasted link is not authenticated by a separate HoYoLAB sign-in. */
    public static void verifyManualLink(String linkedUid, String storedUid, String returnedUid) {
        if (linkedUid == null || storedUid == null || returnedUid == null)
            throw new IllegalArgumentException("The history link’s account identity could not be verified.");
        if (returnedUid.isEmpty() && (!linkedUid.isEmpty() || !storedUid.isEmpty()))
            throw new IllegalArgumentException("This link returned no account identity, so it could not be matched to your linked account or saved archive. Your current connection is unchanged.");
        if ((!linkedUid.isEmpty() && !linkedUid.equals(returnedUid))
            || (!storedUid.isEmpty() && !storedUid.equals(returnedUid)))
            throw new IllegalArgumentException("This history link belongs to a different game account. Your archive and connection were not changed.");
    }
    public static String verify(String authenticatedUid, String storedUid, String returnedUid, boolean hasRecords) {
        if (authenticatedUid == null || !authenticatedUid.matches("[0-9]{6,20}"))
            throw new IllegalArgumentException("A verified game account is required before importing its wishes.");
        if (storedUid == null || returnedUid == null)
            throw new IllegalArgumentException("The account identity could not be verified.");
        if (!storedUid.isEmpty() && !storedUid.equals(authenticatedUid))
            throw new IllegalArgumentException("This game account differs from the saved wish archive. Export your archive before switching accounts.");
        if (!returnedUid.isEmpty() && !returnedUid.equals(authenticatedUid))
            throw new IllegalArgumentException("The returned wishes belong to a different game account. Your archive was not changed.");
        if (returnedUid.isEmpty() && hasRecords)
            throw new IllegalArgumentException("The returned wishes have no verified account identity. Your archive was not changed.");
        // An authenticated role can bind an empty archive without fabricating wish records.
        return authenticatedUid;
    }
}
