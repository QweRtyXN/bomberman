package com.bomberman.server.storage;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Криптографические утилиты сервера: хэширование паролей PBKDF2-HMAC-SHA256 (100 000 итераций + соль 16 Б)
 * и шифрование персональных полей в БД алгоритмом AES-256-GCM с уникальным 96-битным IV на запись.
 */
public final class CryptoUtil {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int SALT_LEN = 16;
    private static final int PBKDF2_ITERATIONS = 100_000;
    private static final int PBKDF2_KEY_BITS = 256;
    private static final int GCM_IV_LEN = 12;
    private static final int GCM_TAG_BITS = 128;

    private CryptoUtil() {}

    public static byte[] generateSalt() {
        byte[] salt = new byte[SALT_LEN];
        SECURE_RANDOM.nextBytes(salt);
        return salt;
    }

    public static byte[] hashPassword(String password, byte[] salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return hash;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 hashing failed", e);
        }
    }

    public static boolean verifyPassword(String password, byte[] salt, byte[] expectedHash) {
        byte[] actual = hashPassword(password, salt);
        return MessageDigest.isEqual(actual, expectedHash);
    }

    public static SecretKey loadOrCreateAesKey(Path keyFile) {
        String envKey = System.getenv("BOMBERMAN_DB_KEY");
        if (envKey != null && !envKey.isBlank()) {
            byte[] raw = Base64.getDecoder().decode(envKey.trim());
            if (raw.length == 32) {
                return new SecretKeySpec(raw, "AES");
            }
        }
        try {
            if (Files.exists(keyFile)) {
                byte[] raw = Base64.getDecoder().decode(Files.readString(keyFile, StandardCharsets.UTF_8).trim());
                if (raw.length == 32) {
                    return new SecretKeySpec(raw, "AES");
                }
            }
            KeyGenerator gen = KeyGenerator.getInstance("AES");
            gen.init(256, SECURE_RANDOM);
            SecretKey key = gen.generateKey();
            if (keyFile.getParent() != null) {
                Files.createDirectories(keyFile.getParent());
            }
            Files.writeString(keyFile, Base64.getEncoder().encodeToString(key.getEncoded()), StandardCharsets.UTF_8);
            return key;
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Failed to initialize AES-256 key at " + keyFile, e);
        }
    }

    public record EncryptedData(byte[] ciphertext, byte[] iv) {}

    public static EncryptedData encryptAesGcm(String plaintext, SecretKey key) {
        try {
            byte[] iv = new byte[GCM_IV_LEN];
            SECURE_RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = (plaintext == null ? "" : plaintext).getBytes(StandardCharsets.UTF_8);
            byte[] cipherBytes = cipher.doFinal(plainBytes);
            return new EncryptedData(cipherBytes, iv);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-256-GCM encryption failed", e);
        }
    }

    public static String decryptAesGcm(byte[] ciphertext, byte[] iv, SecretKey key) {
        if (ciphertext == null || iv == null) {
            return "";
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ciphertext);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("AES-256-GCM decryption failed", e);
        }
    }
}
