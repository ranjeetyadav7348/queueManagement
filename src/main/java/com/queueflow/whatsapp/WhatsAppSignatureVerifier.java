package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Verifies Meta's {@code X-Hub-Signature-256} header: HMAC-SHA256 of the raw request
 * body, keyed by the app secret. Without this, anyone who finds the webhook URL could
 * inject fake patient messages.
 */
@Component
@RequiredArgsConstructor
public class WhatsAppSignatureVerifier {

    private static final String ALGORITHM = "HmacSHA256";

    private final QueueflowProperties properties;

    public boolean isValid(String rawBody, String signatureHeader) {
        String appSecret = properties.whatsapp().appSecret();
        if (appSecret == null || appSecret.isBlank()) {
            // Signing isn't configured yet (e.g. local dev before an app secret exists) - don't block.
            return true;
        }
        if (signatureHeader == null || !signatureHeader.startsWith("sha256=")) {
            return false;
        }
        String expected = signatureHeader.substring("sha256=".length());
        String computed = computeHmac(rawBody, appSecret);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                computed.getBytes(StandardCharsets.UTF_8));
    }

    private String computeHmac(String body, String appSecret) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            byte[] digest = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute webhook signature", e);
        }
    }
}
