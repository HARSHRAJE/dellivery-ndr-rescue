package com.dellivery.ndrrescue.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class NotificationPayloadCipherTest {

    @Test
    void encryptsAndDecryptsNotificationPayloadWithoutStoringPlaintext() {
        byte[] key = new byte[32];
        java.util.Arrays.fill(key, (byte) 7);
        var jwtKey = new SecretKeySpec(key, "HmacSHA256");
        NotificationPayloadCipher cipher = new NotificationPayloadCipher(jwtKey, "");
        String chatUrl = "https://frontend.example/chat/secret-token";

        String encrypted = cipher.encrypt(chatUrl);

        assertNotEquals(chatUrl, encrypted);
        assertEquals(chatUrl, cipher.decrypt(encrypted));
        String[] parts = encrypted.split("\\.", 2);
        byte[] ciphertext = Base64.getUrlDecoder().decode(parts[1]);
        ciphertext[0] ^= 1;
        String tampered = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(ciphertext);
        assertThrows(
                IllegalStateException.class,
                () -> cipher.decrypt(tampered)
        );
    }

    @Test
    void acceptsAnExplicitThirtyTwoByteKey() {
        String key = Base64.getEncoder().encodeToString(new byte[32]);
        NotificationPayloadCipher cipher = new NotificationPayloadCipher(
                new SecretKeySpec(new byte[32], "HmacSHA256"),
                key
        );

        String encrypted = cipher.encrypt("https://frontend.example/chat/token");

        assertEquals(
                "https://frontend.example/chat/token",
                cipher.decrypt(encrypted)
        );
    }
}
