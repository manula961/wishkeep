package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Atomic, encrypted personal workspace. Separate key and preferences from every account vault. */
public final class CompanionVault {
    private static final Object LOCK = new Object();
    private static final String ALIAS = "wishkeep.companion.v1";
    private static final byte[] AAD = "Wishkeep personal companion workspace v1".getBytes(StandardCharsets.UTF_8);
    private final SharedPreferences preferences;

    public CompanionVault(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences("wishkeep_companion_sealed", Context.MODE_PRIVATE);
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        if (!create) throw new IllegalStateException();
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).setKeySize(256).build());
        return generator.generateKey();
    }
    private JSONObject readLocked() throws Exception {
        String encoded = preferences.getString("record", null);
        if (encoded == null) return CompanionProtocol.empty();
        if (encoded.length() > 2 * CompanionProtocol.MAX_BYTES) throw new IllegalStateException();
        String[] parts = encoded.split("\\.", -1);
        if (parts.length != 2) throw new IllegalStateException();
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP), sealed = Base64.decode(parts[1], Base64.NO_WRAP);
        if (iv.length != 12 || sealed.length < 16 || sealed.length > CompanionProtocol.MAX_BYTES + 16) throw new IllegalStateException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
        cipher.updateAAD(AAD);
        byte[] plain = cipher.doFinal(sealed);
        try { return CompanionProtocol.sanitize(new String(plain, StandardCharsets.UTF_8)); }
        finally { Arrays.fill(plain, (byte) 0); }
    }
    private void writeLocked(JSONObject clean) throws Exception {
        byte[] plain = clean.toString().getBytes(StandardCharsets.UTF_8);
        if (plain.length > CompanionProtocol.MAX_BYTES) { Arrays.fill(plain, (byte) 0); throw new IllegalArgumentException(); }
        Cipher cipher;
        byte[] encrypted;
        try {
            cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(true)); cipher.updateAAD(AAD);
            encrypted = cipher.doFinal(plain);
        } finally { Arrays.fill(plain, (byte) 0); }
        String encoded = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "." + Base64.encodeToString(encrypted, Base64.NO_WRAP);
        String previous = preferences.getString("record", null);
        if (!preferences.edit().putString("record", encoded).commit()) {
            // SharedPreferences changes memory before disk: restore the old value on failed persistence too.
            SharedPreferences.Editor rollback = preferences.edit();
            if (previous == null) rollback.remove("record"); else rollback.putString("record", previous);
            rollback.commit();
            throw new IllegalStateException();
        }
    }
    public String state() {
        synchronized (LOCK) {
            try { return result(readLocked(), ""); }
            catch (Exception failure) { return result(CompanionProtocol.empty(), "Your companion workspace could not be unlocked. Its saved record has not been replaced. Try restarting the app."); }
        }
    }
    public long revision() throws Exception { synchronized (LOCK) { return readLocked().getLong("revision"); } }
    public String save(String input) {
        synchronized (LOCK) {
            JSONObject before = null;
            try {
                before = readLocked();
                JSONObject clean = CompanionProtocol.sanitize(input);
                return commit(clean, clean.getLong("revision"), before);
            } catch (IllegalArgumentException invalid) { return result(before, invalid.getMessage()); }
            catch (Exception failure) { return result(before, "The companion workspace could not be saved securely. Your previous saved record was kept."); }
        }
    }
    public String importBackup(String input, long expectedRevision) {
        synchronized (LOCK) {
            JSONObject before = null;
            try {
                before = readLocked();
                return commit(CompanionProtocol.importBackup(input), expectedRevision, before);
            } catch (IllegalArgumentException invalid) { return result(before, invalid.getMessage()); }
            catch (Exception failure) { return result(before, "The companion backup could not be imported. Your previous saved workspace was kept."); }
        }
    }
    public String exportBackup() throws Exception {
        synchronized (LOCK) {
            try { return CompanionProtocol.exportBackup(readLocked().toString(), System.currentTimeMillis()).toString(2); }
            catch (Exception failure) { throw new Exception("The companion workspace could not be exported. Reopen the app and try again."); }
        }
    }
    private String commit(JSONObject clean, long expectedRevision, JSONObject before) throws Exception {
        long revision = before.getLong("revision");
        clean.put("revision", CompanionProtocol.nextRevision(expectedRevision, revision)).put("updatedAt", System.currentTimeMillis());
        clean = CompanionProtocol.sanitize(clean.toString());
        writeLocked(clean);
        return result(clean, "");
    }
    private static String result(JSONObject state, String error) {
        try {
            JSONObject copy = state == null ? CompanionProtocol.empty() : new JSONObject(state.toString());
            return copy.put("error", error == null ? "The companion action could not be completed." : error).toString();
        } catch (Exception impossible) { return "{\"version\":1,\"revision\":0,\"updatedAt\":0,\"teams\":[],\"checklist\":[],\"bookmarks\":[],\"events\":[],\"error\":\"Companion state is unavailable.\"}"; }
    }
}
