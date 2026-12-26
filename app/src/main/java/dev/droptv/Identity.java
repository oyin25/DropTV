package dev.droptv;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;

final class Identity {
    private static final String ALIAS = "droptv-adb";

    // Keep a stable identity for the TV's "Always allow" option. Private key material
    // never has to leave Android Keystore or be serialized in preferences.
    static KeyPair load() throws GeneralSecurityException, IOException {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.isKeyEntry(ALIAS)) {
            return new KeyPair(store.getCertificate(ALIAS).getPublicKey(),
                    (PrivateKey) store.getKey(ALIAS, null));
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
        generator.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_NONE)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .build());
        return generator.generateKeyPair();
    }
}
