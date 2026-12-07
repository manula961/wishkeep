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

/** Only encrypted bytes leave memory; key material stays in Android Keystore. */
final class TokenVault {
    private static final String ALIAS = "wishkeep.history.v1";
    private static final byte[] AAD = "Wishkeep history credential v1".getBytes(StandardCharsets.UTF_8);
    private final SharedPreferences preferences;

    TokenVault(Context context) {
        preferences = context.getSharedPreferences("wishkeep_private_credential", Context.MODE_PRIVATE);
    }

    boolean hasValue() { return preferences.contains("sealed"); }

    private SecretKey key(boolean create) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        if (!create) throw new IllegalStateException("Credential key is unavailable.");
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }

    void save(String secret) throws Exception {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(true));
            cipher.updateAAD(AAD);
            byte[] ciphertext = cipher.doFinal(secret.getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            String sealed = Base64.encodeToString(iv, Base64.NO_WRAP) + "." +
                    Base64.encodeToString(ciphertext, Base64.NO_WRAP);
            if (!PreferenceWrites.commit(preferences, editor -> editor.putString("sealed", sealed), "sealed"))
                throw new IllegalStateException();
        } catch (Exception e) {
            throw new Exception("Android could not securely save the history link. Your existing history is unchanged.");
        }
    }

    String read() throws Exception {
        String sealed = preferences.getString("sealed", null);
        if (sealed == null) return null;
        try {
            String[] parts = sealed.split("\\.", -1);
            if (parts.length != 2) throw new IllegalStateException();
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] ciphertext = Base64.decode(parts[1], Base64.NO_WRAP);
            if (iv.length != 12 || ciphertext.length < 16) throw new IllegalStateException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, iv));
            cipher.updateAAD(AAD);
            byte[] plain = cipher.doFinal(ciphertext);
            String result = new String(plain, StandardCharsets.UTF_8);
            Arrays.fill(plain, (byte) 0);
            return result;
        } catch (Exception e) {
            throw new Exception("The saved history link cannot be unlocked on this device. Connect a fresh link; your wish history is safe.");
        }
    }

    void clear() {
        if (!PreferenceWrites.commit(preferences, editor -> editor.remove("sealed"), "sealed"))
            throw new IllegalStateException("Android could not remove the saved connection. Restart the app and try again.");
    }
}
