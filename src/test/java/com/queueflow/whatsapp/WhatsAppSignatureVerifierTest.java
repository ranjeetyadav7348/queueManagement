package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WhatsAppSignatureVerifierTest {

    private static final String APP_SECRET = "test-app-secret";

    private WhatsAppSignatureVerifier verifierWithSecret(String secret) {
        QueueflowProperties.WhatsApp whatsApp =
                new QueueflowProperties.WhatsApp("verify", "token", "phoneId", "v21.0", "https://graph.facebook.com", secret);
        QueueflowProperties properties = new QueueflowProperties(null, whatsApp, null, null, null, null);
        return new WhatsAppSignatureVerifier(properties);
    }

    @Test
    void acceptsCorrectlySignedBody() throws Exception {
        String body = "{\"object\":\"whatsapp_business_account\"}";
        String signature = "sha256=" + hmacHex(body, APP_SECRET);

        assertTrue(verifierWithSecret(APP_SECRET).isValid(body, signature));
    }

    @Test
    void rejectsTamperedBody() throws Exception {
        String original = "{\"object\":\"whatsapp_business_account\"}";
        String signature = "sha256=" + hmacHex(original, APP_SECRET);
        String tampered = "{\"object\":\"tampered\"}";

        assertFalse(verifierWithSecret(APP_SECRET).isValid(tampered, signature));
    }

    @Test
    void rejectsMissingSignatureHeaderWhenSecretConfigured() {
        assertFalse(verifierWithSecret(APP_SECRET).isValid("{}", null));
    }

    @Test
    void allowsAnySignatureWhenNoSecretConfiguredYet() {
        assertTrue(verifierWithSecret("").isValid("{}", null));
    }

    private static String hmacHex(String body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
