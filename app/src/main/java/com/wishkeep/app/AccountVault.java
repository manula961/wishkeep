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

/** One atomic encrypted record for the owner's linked session and private account snapshots. */
final class AccountVault {
    private static final String ALIAS = "wishkeep.account.v1";
    private static final byte[] AAD = "Wishkeep HoYoLAB linked account v1".getBytes(StandardCharsets.UTF_8);
    private final SharedPreferences preferences;
    AccountVault(Context context) { preferences = context.getSharedPreferences("wishkeep_account_sealed", Context.MODE_PRIVATE); }
    private SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore"); store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        if (!create) throw new IllegalStateException();
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }
    String read() throws Exception {
        String encoded = preferences.getString("record", null); if (encoded == null) return null;
        if (encoded.length() > 6 * 1024 * 1024) throw new IllegalStateException();
        String[] parts = encoded.split("\\.", -1); if (parts.length != 2) throw new IllegalStateException();
        byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP), sealed = Base64.decode(parts[1], Base64.NO_WRAP);
        if (iv.length != 12 || sealed.length < 16) throw new IllegalStateException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
        cipher.updateAAD(AAD); byte[] plain = cipher.doFinal(sealed);
        try { return new String(plain, StandardCharsets.UTF_8); } finally { Arrays.fill(plain, (byte) 0); }
    }
    void write(String value) throws Exception {
        byte[] plain = value.getBytes(StandardCharsets.UTF_8);
        if (plain.length > 4 * 1024 * 1024) { Arrays.fill(plain, (byte) 0); throw new IllegalStateException(); }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key(true)); cipher.updateAAD(AAD);
        byte[] encrypted; try { encrypted = cipher.doFinal(plain); } finally { Arrays.fill(plain, (byte) 0); }
        String sealed = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + "." + Base64.encodeToString(encrypted, Base64.NO_WRAP);
        if (!PreferenceWrites.commit(preferences, editor -> editor.putString("record", sealed), "record"))
            throw new IllegalStateException();
    }
    void clear() throws Exception {
        if (!PreferenceWrites.commit(preferences, editor -> editor.remove("record"), "record"))
            throw new IllegalStateException();
    }
}
