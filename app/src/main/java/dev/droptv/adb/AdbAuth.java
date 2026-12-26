package dev.droptv.adb;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;

/** Wire formats used by Android's classic ADB authorization prompt. */
final class AdbAuth {
    private static final int KEY_BYTES = 256;
    private static final byte[] SHA1_DIGEST_INFO = {
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0, 0x04, 0x14
    };

    private AdbAuth() {}

    static byte[] sign(KeyPair keys, byte[] token) throws GeneralSecurityException {
        // adbd supplies the 20-byte digest itself. SHA1withRSA would hash it a second time.
        Signature signature = Signature.getInstance("NONEwithRSA");
        signature.initSign(keys.getPrivate());
        signature.update(SHA1_DIGEST_INFO);
        signature.update(token);
        return signature.sign();
    }

    static byte[] publicKey(KeyPair keys) throws GeneralSecurityException {
        RSAPublicKey key = (RSAPublicKey) keys.getPublic();
        BigInteger n = key.getModulus();
        if (n.bitLength() != KEY_BYTES * 8) {
            throw new GeneralSecurityException("ADB requires a 2048-bit RSA key.");
        }

        // android_pubkey_encode stores two Montgomery constants alongside the public key.
        ByteBuffer encoded = ByteBuffer.allocate(12 + 2 * KEY_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        encoded.putInt(KEY_BYTES / 4);
        encoded.putInt(n.modInverse(BigInteger.ONE.shiftLeft(32)).negate().intValue());
        putLittleEndian(encoded, n);
        putLittleEndian(encoded, BigInteger.ONE.shiftLeft(16 * KEY_BYTES).mod(n));
        encoded.putInt(key.getPublicExponent().intValue());

        String base64 = Base64.getEncoder().encodeToString(encoded.array());
        return (base64 + " DropTV@android\0").getBytes(StandardCharsets.US_ASCII);
    }

    private static void putLittleEndian(ByteBuffer target, BigInteger number) {
        byte[] bytes = number.toByteArray();
        for (int i = 0; i < KEY_BYTES; i++) {
            target.put(i < bytes.length ? bytes[bytes.length - 1 - i] : 0);
        }
    }
}
