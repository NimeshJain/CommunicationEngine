package com.nbfc.comm.router.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption utility for reading channel configuration secrets
 * stored in the shared {@code channel_configs} DB table (written by the orchestrator).
 *
 * <p>The master key is sourced from {@code channel.config.encryption-key}
 * (env var {@code CHANNEL_CONFIG_ENCRYPTION_KEY}).  Must be a Base64-encoded
 * 32-byte key — identical to the one configured in the orchestrator.
 *
 * <p>If the key is absent (local dev without DB-backed config), encryption is
 * disabled and plaintext is stored/returned as-is.
 *
 * <p>Output format: {@code Base64(IV[12 bytes] + Ciphertext + GCM-Tag[16 bytes])}
 */
@Component
public class AesEncryptionService {

    private static final String ALGORITHM       = "AES/GCM/NoPadding";
    private static final int    IV_LENGTH_BYTES  = 12;
    private static final int    TAG_LENGTH_BITS  = 128;

    private final SecretKeySpec secretKey;
    private final boolean       enabled;

    public AesEncryptionService(
            @Value("${channel.config.encryption-key:}") String base64Key) {

        if (base64Key == null || base64Key.isBlank()) {
            this.secretKey = null;
            this.enabled   = false;
            return;
        }
        byte[] keyBytes = Base64.getDecoder().decode(base64Key);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException(
                "channel.config.encryption-key must decode to exactly 32 bytes (AES-256). " +
                "Got: " + keyBytes.length + " bytes.");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
        this.enabled   = true;
    }

    /** Returns {@code true} when a valid 256-bit key is configured. */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Encrypts {@code plainText} with AES-256-GCM and returns a Base64 string
     * containing the random IV prepended to the ciphertext+tag.
     * Returns plaintext unchanged when encryption is disabled.
     */
    public String encrypt(String plainText) {
        if (!enabled) return plainText;
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));

            byte[] cipherText = cipher.doFinal(
                plainText.getBytes(java.nio.charset.StandardCharsets.UTF_8));

            byte[] combined = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherText, 0, combined, iv.length, cipherText.length);

            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new RuntimeException("AES-GCM encryption failed", e);
        }
    }

    /**
     * Decrypts a Base64 string produced by {@link #encrypt(String)}.
     * Returns the input unchanged when encryption is disabled.
     */
    public String decrypt(String encryptedBase64) {
        if (!enabled) return encryptedBase64;
        try {
            byte[] combined   = Base64.getDecoder().decode(encryptedBase64);
            byte[] iv         = new byte[IV_LENGTH_BYTES];
            byte[] cipherText = new byte[combined.length - IV_LENGTH_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(combined, IV_LENGTH_BYTES, cipherText, 0, cipherText.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));

            byte[] plainText = cipher.doFinal(cipherText);
            return new String(plainText, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("AES-GCM decryption failed", e);
        }
    }
}
