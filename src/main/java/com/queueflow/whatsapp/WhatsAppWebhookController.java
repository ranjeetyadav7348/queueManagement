package com.queueflow.whatsapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.queueflow.config.QueueflowProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Meta Cloud API webhook. Only receives traffic while queueflow.messaging.provider=meta
 *  is the configured send path, but stays registered regardless - Meta still calls the
 *  verification handshake at config time even if sending has switched to Twilio. */
@RestController
@RequestMapping("/webhook/whatsapp")
@RequiredArgsConstructor
@Slf4j
public class WhatsAppWebhookController {

    private final QueueflowProperties properties;
    private final WhatsAppSignatureVerifier signatureVerifier;
    private final ObjectMapper objectMapper;
    private final InboundMessageRouter router;

    /** Meta's one-time webhook URL verification handshake. */
    @GetMapping
    public ResponseEntity<String> verify(
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge) {

        log.info("Webhook verification handshake received: mode={}", mode);
        if ("subscribe".equals(mode) && properties.whatsapp().verifyToken().equals(verifyToken)) {
            log.info("Webhook verification succeeded");
            return ResponseEntity.ok(challenge);
        }
        log.warn("Webhook verification failed: mode={}, token matched={}", mode, properties.whatsapp().verifyToken().equals(verifyToken));
        return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @PostMapping
    public ResponseEntity<Void> receive(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature) {

        if (!signatureVerifier.isValid(rawBody, signature)) {
            log.warn("Rejected webhook delivery with invalid signature");
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        try {
            WebhookPayload payload = objectMapper.readValue(rawBody, WebhookPayload.class);
            var groups = InboundMessage.groupsFromPayload(payload);
            log.info("Webhook delivery received: {} message group(s)", groups.size());
            for (InboundMessage.ValueGroup group : groups) {
                router.route(group.phoneNumberId(), group.messages());
            }
        } catch (Exception e) {
            log.error("Failed to process inbound WhatsApp webhook payload", e);
        }

        // Meta requires a fast 200 regardless of downstream processing outcome, or it will retry/disable the webhook.
        return ResponseEntity.ok().build();
    }
}
