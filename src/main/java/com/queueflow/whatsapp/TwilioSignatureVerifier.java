package com.queueflow.whatsapp;

import com.queueflow.config.QueueflowProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;

/**
 * Verifies Twilio's {@code X-Twilio-Signature} header: per Twilio's spec, HMAC-SHA1 (keyed
 * by the auth token) of the webhook URL with every POST param's key+value appended directly
 * after it, params sorted alphabetically by key. Unlike Meta's scheme this signs the exact
 * URL Twilio believes it called, not the raw body - so it needs the real public URL
 * (queueflow.twilio.webhook-url), not whatever Caddy's reverse proxy makes the request look
 * like internally.
 */
@Component
@RequiredArgsConstructor
public class TwilioSignatureVerifier {

    private static final String ALGORITHM = "HmacSHA1";

    private final QueueflowProperties properties;

    public boolean isValid(MultiValueMap<String, String> formParams, String signatureHeader) {
        String authToken = properties.twilio().authToken();
        if (authToken == null || authToken.isBlank()) {
            // Not configured yet (e.g. local dev before Twilio credentials exist) - don't block.
            return true;
        }
        if (signatureHeader == null) {
            return false;
        }
        String expected = computeSignature(authToken, properties.twilio().webhookUrl(), formParams);
        return MessageDigest.isEqual(
                signatureHeader.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }

    private String computeSignature(String authToken, String url, MultiValueMap<String, String> formParams) {
        StringBuilder data = new StringBuilder(url == null ? "" : url);
        Map<String, String> sorted = new TreeMap<>();
        formParams.forEach((key, values) -> sorted.put(key, values.isEmpty() ? "" : values.get(0)));
        sorted.forEach((key, value) -> data.append(key).append(value));
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(authToken.getBytes(StandardCharsets.UTF_8), ALGORITHM));
            byte[] digest = mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute Twilio webhook signature", e);
        }
    }
}
