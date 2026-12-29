package com.basa.bashgram;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** PIN se ne cuva kao broj, nego kao posoljen PBKDF2 otisak. */
final class Pin {
    static final int LENGTH = 4;
    private static final int ROUNDS = 12_000;

    private Pin() {}

    static String create(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return hex(salt) + ":" + hex(hash(pin, salt));
    }

    static boolean matches(String pin, String stored) {
        int split = stored.indexOf(':');
        if (split < 0) return false;
        return MessageDigest.isEqual(hash(pin, bytes(stored.substring(0, split))), bytes(stored.substring(split + 1)));
    }

    /** Poslije pete greske se ceka: 30 s, 1 min, 2 min... najvise 15 min. */
    static long delay(int fails) {
        if (fails < 5) return 0;
        return Math.min(30_000L << Math.min(fails - 5, 10), 900_000L);
    }

    /** Sat uptime-a krece od nule kad se sat ugasi, pa se preveliko cekanje svodi na propisano. */
    static long until(long until, long now, int fails) {
        return Math.min(until, now + delay(fails));
    }

    private static byte[] hash(String pin, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, ROUNDS, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] data) {
        StringBuilder out = new StringBuilder();
        for (byte b : data) out.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return out.toString();
    }

    private static byte[] bytes(String hex) {
        byte[] out = new byte[hex.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        return out;
    }
}
