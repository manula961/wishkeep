package com.wishkeep.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Separate Keystore identity for AI settings and conversation; never reuses the game credential. */
final class AiVault {
    private static final String ALIAS = "wishkeep.assistant.v1";
    private final SharedPreferences prefs;
    AiVault(Context context) { prefs = context.getSharedPreferences("wishkeep_ai_sealed", Context.MODE_PRIVATE); }
    private SecretKey key(boolean create) throws Exception {
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore"); keys.load(null);
        if (keys.containsAlias(ALIAS)) return (SecretKey) keys.getKey(ALIAS, null);
        if (!create) throw new IllegalStateException();
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).setKeySize(256).build());
        return generator.generateKey();
    }
    String read(String slot) throws Exception {
        String saved = prefs.getString(slot, null);
        if (saved == null) return null;
        try {
            String[] parts = saved.split("\\.", -1);
            if (parts.length != 2) throw new IllegalStateException();
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] sealed = Base64.decode(parts[1], Base64.NO_WRAP);
            if (iv.length != 12 || sealed.length < 16) throw new IllegalStateException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
            cipher.updateAAD((ALIAS + ":" + slot).getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(sealed);
            String result = new String(plain, StandardCharsets.UTF_8);
            Arrays.fill(plain, (byte)0);
            return result;
        } catch (Exception failure) { throw new Exception("Saved assistant data could not be unlocked. Clear the chat or reconnect the assistant."); }
    }
    void write(String slot, String value) throws Exception {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            cipher.updateAAD((ALIAS + ":" + slot).getBytes(StandardCharsets.UTF_8));
            byte[] plain = value.getBytes(StandardCharsets.UTF_8);
            byte[] encrypted;
            try { encrypted = cipher.doFinal(plain); } finally { Arrays.fill(plain, (byte)0); }
            String sealed = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "." + Base64.encodeToString(encrypted, Base64.NO_WRAP);
            if (!PreferenceWrites.commit(prefs, editor -> editor.putString(slot, sealed), slot)) throw new IllegalStateException();
        } catch (Exception failure) { throw new Exception("Android could not securely save assistant data. Please try again."); }
    }
    void clear(String slot) throws Exception {
        if (!PreferenceWrites.commit(prefs, editor -> editor.remove(slot), slot)) throw new Exception("Android could not clear the assistant data. Please restart and try again.");
    }
}
