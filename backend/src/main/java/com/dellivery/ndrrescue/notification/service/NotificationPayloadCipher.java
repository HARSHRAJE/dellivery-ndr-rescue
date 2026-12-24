package com.dellivery.ndrrescue.notification.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class NotificationPayloadCipher {

    private static final int NONCE_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final byte[] KEY_DERIVATION_CONTEXT =
            "ndr-rescue/customer-chat-notification/v1".getBytes(StandardCharsets.UTF_8);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SecretKeySpec encryptionKey;

    public NotificationPayloadCipher(
            javax.crypto.SecretKey jwtSigningKey,
            @Value("${customer-chat.notification-encryption-key-base64:}")
            String configuredKey
    ) {
        byte[] keyBytes = configuredKey == null || configuredKey.isBlank()
                ? deriveKey(jwtSigningKey.getEncoded())
                : decodeKey(configuredKey);
        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "Customer chat notification encryption key must be 32 bytes"
            );
        }
        encryptionKey = new SecretKeySpec(keyBytes, "AES");
    }

    public String encrypt(String plaintext) {
        byte[] nonce = new byte[NONCE_LENGTH];
        SECURE_RANDOM.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    encryptionKey,
                    new GCMParameterSpec(TAG_LENGTH_BITS, nonce)
            );
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
            return encoder.encodeToString(nonce) + "." + encoder.encodeToString(encrypted);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not encrypt notification payload", exception);
        }
    }

    public String decrypt(String encryptedPayload) {
        String[] parts = encryptedPayload == null ? new String[0] : encryptedPayload.split("\\.", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid encrypted notification payload");
        }
        try {
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] nonce = decoder.decode(parts[0]);
            if (nonce.length != NONCE_LENGTH) {
                throw new IllegalArgumentException("Invalid notification payload nonce");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    encryptionKey,
                    new GCMParameterSpec(TAG_LENGTH_BITS, nonce)
            );
            return new String(
                    cipher.doFinal(decoder.decode(parts[1])),
                    StandardCharsets.UTF_8
            );
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new IllegalStateException("Could not decrypt notification payload", exception);
        }
    }

    private byte[] deriveKey(byte[] masterKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(masterKey, "HmacSHA256"));
            return mac.doFinal(KEY_DERIVATION_CONTEXT);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(
                    "Could not derive customer chat notification encryption key",
                    exception
            );
        }
    }

    private byte[] decodeKey(String configuredKey) {
        try {
            return Base64.getDecoder().decode(configuredKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Customer chat notification encryption key must be valid Base64",
                    exception
            );
        }
    }
}
