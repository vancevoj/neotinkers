package neotinkers.bridge.translator.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Hex digests. */
public final class Hashing {
    private Hashing() {
    }

    public static String sha1(byte[] data) {
        return digest("SHA-1", data);
    }

    public static String sha256(byte[] data) {
        return digest("SHA-256", data);
    }

    private static String digest(String algo, byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algo).digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algo + " unavailable", e);
        }
    }
}
